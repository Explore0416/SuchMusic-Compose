package com.suchmusic.compose.recommend

import com.suchmusic.compose.data.repo.RecommendationSource
import com.suchmusic.compose.data.store.LibraryStore
import com.suchmusic.compose.data.store.PlayHistoryStore
import com.suchmusic.compose.data.store.RecommendationStore
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.Recommendation
import com.suchmusic.compose.model.RecommendedSong
import com.suchmusic.compose.model.Song
import java.io.File
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

enum class RecommendStage { Reading, WakingModel, Understanding, Exploring, Picking, Assembling, Done }

data class RecommendProgress(
    val stage: RecommendStage,
    val message: String,
    /** 0..5，用于进度点。 */
    val step: Int,
)

class RecommendException(message: String) : Exception(message)

private data class Candidate(
    val song: Song,
    val identity: String,
    val primaryArtist: String,
    val origins: LinkedHashSet<String> = LinkedHashSet(),
    var score: Double = 0.0,
    var fromFavorite: Boolean = false,
    var favoriteArtist: String? = null,
    var albumName: String = "",
    var playlistName: String? = null,
    var playlistTag: String? = null,
    var heard: Boolean = false,
) {
    val groupKey: String
        get() = when {
            fromFavorite -> "fav:${favoriteArtist.orEmpty()}"
            playlistTag != null -> "tag:$playlistTag"
            else -> "chart"
        }
}

/**
 * 「猜你想听」推荐引擎。
 *
 * 完整链路（全部在本机跑）：
 * 1. 本机播放画像 → 画像文本（次数、完成率、最近、喜欢、跳过、时段）
 * 2. Qwen3-0.6B 用条件对数似然在 27 个官方歌单标签里选出最贴合此刻的标签（封闭集合，输出不会漂）
 * 3. 用模型标签去真实曲库找候选：常听歌手的专辑冷门曲 + 高赞分类歌单曲目
 * 4. 0.6B 对候选短名单再做一次偏好打分（与确定性分数融合，只做微调不做主排序）
 * 5. 去重、过滤伴奏 / 翻唱 / 现场 / 过短过长，按歌手与来源做多样性约束，生成逐首推荐理由
 *
 * 任意一步模型失败都自动降级为确定性的时段策略，不会让页面空着。
 */
class RecommendationEngine(
    private val source: RecommendationSource,
    private val history: PlayHistoryStore,
    private val library: LibraryStore,
    private val models: ModelManager,
    private val cache: RecommendationStore,
    private val uiDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) {
    private val mutex = Mutex()
    private val netSemaphore = Semaphore(3)
    @Volatile
    private var handle: Long = 0L
    private var handlePath: String? = null

    private val _cached = MutableStateFlow(cache.load())
    val cached: StateFlow<Recommendation?> = _cached.asStateFlow()

    val modelReady: Boolean get() = LocalLlm.isAvailable && models.isReady

    fun unloadModel() {
        if (handle != 0L) {
            LocalLlm.destroy(handle)
            handle = 0L
            handlePath = null
        }
    }

    /** 等待当前推理结束（取消标记会让它尽快返回）后再释放模型，避免与生成并发释放。 */
    suspend fun releaseModel() {
        cancelCurrent()
        mutex.withLock { unloadModel() }
    }

    fun cancelCurrent() {
        if (handle != 0L) LocalLlm.cancel(handle)
    }

    fun clearCache() {
        cache.clear()
        _cached.value = null
    }

    suspend fun generate(onProgress: (RecommendProgress) -> Unit): Result<Recommendation> {
        return try {
            val result = mutex.withLock {
                withContext(Dispatchers.IO) {
                    val emit: suspend (RecommendProgress) -> Unit = { progress ->
                        withContext(uiDispatcher) { onProgress(progress) }
                    }
                    generateInternal(emit)
                }
            }
            cache.save(result)
            _cached.value = result
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun generateInternal(emit: suspend (RecommendProgress) -> Unit): Recommendation {
        emit(RecommendProgress(RecommendStage.Reading, "正在读取你的本机听歌画像…", 0))
        val profile = TasteProfileBuilder.build(history.snapshot, library.snapshot, Calendar.getInstance())
        val startedAt = System.currentTimeMillis()

        emit(RecommendProgress(RecommendStage.WakingModel, "正在唤醒本机小模型…", 1))
        val engine = ensureEngine()

        // ── 1. 模型标签分类 × 本地风格先验 × 时段（失败自动降级） ──
        val hintTags = TasteHints.hintTags(profile)
        var usedModel = false
        val rankedTags: List<Pair<String, Float>>
        if (engine != 0L) {
            emit(RecommendProgress(RecommendStage.Understanding, "小模型正在判断你此刻的心境…", 2))
            val prompt = RecommendPrompts.tagPrompt(profile, hintTags)
            val raw = LocalLlm.classify(engine, prompt, RecommendPrompts.TAGS)
            if (raw.size == RecommendPrompts.TAGS.size) {
                rankedTags = RecommendPrompts.combineTagScores(profile, raw)
                usedModel = true
            } else {
                rankedTags = RecommendPrompts.combineTagScores(profile, null)
            }
        } else {
            rankedTags = RecommendPrompts.combineTagScores(profile, null)
        }
        val safeRanked = rankedTags.ifEmpty {
            RecommendPrompts.fallbackTags(profile).map { it to 0.2f }
        }
        val tags = safeRanked.map { it.first }
        val maxTagScore = safeRanked.maxOf { it.second }.coerceAtLeast(1e-4f)
        val tagWeights = safeRanked.associate { it.first to it.second / maxTagScore }

        // ── 2. 真实曲库找候选 ──
        emit(RecommendProgress(RecommendStage.Exploring, "正在「${tags.take(2).joinToString(" · ")}」的歌单与常听歌手的专辑里找歌…", 3))
        val pool = collectCandidates(profile, tags, tagWeights)

        emit(RecommendProgress(RecommendStage.Picking, "正在整理候选并去重…", 4))
        var sorted = buildSortedPool(pool, profile, tags, tagWeights)
        if (sorted.count { !it.heard } < 5) {
            // 候选不够时用热歌补位
            fillWithHotSongs(pool, profile)
            sorted = buildSortedPool(pool, profile, tags, tagWeights)
        }
        if (sorted.isEmpty()) {
            throw RecommendException("没有找到合适的候选歌曲，请检查网络后重试")
        }

        val shortlist = pickDiverse(sorted, limit = 12, perArtist = 2)
        var usedRerank = false
        val finalOrder: List<Candidate> = if (engine != 0L && shortlist.size >= 3) {
            emit(RecommendProgress(RecommendStage.Picking, "小模型正在从 ${shortlist.size} 首候选中替你挑选…", 5))
            val labels = shortlist.map { candidate ->
                "《${candidate.song.name.trim()}》- ${candidate.primaryArtist}"
            }
            val raw = LocalLlm.classify(engine, RecommendPrompts.rerankPrompt(profile, tags), labels)
            if (raw.size == shortlist.size) {
                val llmZ = RecommendPrompts.zScores(raw)
                val detZ = RecommendPrompts.zScores(shortlist.map { it.score })
                usedRerank = true
                val blended = shortlist.indices
                    .sortedByDescending { i -> 0.76 * detZ[i] + 0.24 * llmZ[i] }
                    .map { shortlist[it] }
                pickDiverse(blended, limit = 8, perArtist = 2)
            } else {
                pickDiverse(shortlist, limit = 8, perArtist = 2)
            }
        } else {
            pickDiverse(shortlist, limit = 8, perArtist = 2)
        }

        emit(RecommendProgress(RecommendStage.Assembling, "正在写下推荐理由…", 6))
        val recommended = finalOrder.map { candidate ->
            RecommendedSong(
                song = candidate.song,
                reason = reasonFor(candidate, tags),
                origin = originLabel(candidate),
            )
        }
        if (recommended.isEmpty()) throw RecommendException("这次没有挑出合适的歌，再试一次吧")

        return Recommendation(
            mood = RecommendPrompts.moodLabel(tags, profile.timeSlot),
            summary = RecommendPrompts.summary(profile, tags, usedModel || usedRerank),
            tags = tags,
            songs = recommended,
            createdAt = startedAt,
            model = if (usedModel || usedRerank) ModelManager.MODEL_DISPLAY_NAME else "本地轻量策略",
            fromModel = usedModel || usedRerank,
            timeLabel = profile.timeLabel,
            coldStart = profile.coldStart,
        )
    }

    // ── 模型加载 ──

    private fun ensureEngine(): Long {
        if (!LocalLlm.isAvailable) return 0L
        if (!models.isReady) return 0L
        val file = File(models.modelPath)
        if (!file.exists()) return 0L
        if (handle != 0L && handlePath == file.absolutePath) return handle
        unloadModel()
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val created = LocalLlm.create(file.absolutePath, 1024, threads)
        if (created != 0L) {
            handle = created
            handlePath = file.absolutePath
        }
        return created
    }

    // ── 候选池 ──

    private suspend fun collectCandidates(
        profile: TasteProfile,
        tags: List<String>,
        tagWeights: Map<String, Float>,
    ): LinkedHashMap<String, Candidate> {
        val candidates = LinkedHashMap<String, Candidate>()

        val heardIdentities = HashSet<String>()
        val heardIds = HashSet<String>()
        history.snapshot.entries.forEach {
            heardIdentities += RecommendPrompts.songIdentity(it.song)
            heardIds += it.song.id
        }
        library.snapshot.recent.forEach {
            heardIdentities += RecommendPrompts.songIdentity(it)
            heardIds += it.id
        }
        library.snapshot.liked.forEach {
            heardIdentities += RecommendPrompts.songIdentity(it)
        }
        val skippedArtists = HashMap<String, Int>()
        history.snapshot.entries.forEach { entry ->
            if (entry.count > 0 && (entry.skipCount > 0 || entry.averageCompletion < 0.35)) {
                val name = TasteProfileBuilder.primaryArtist(entry.song.artist)
                skippedArtists[name] = (skippedArtists[name] ?: 0) + 1
            }
        }

        fun add(song: Song?, origin: String, rawScore: Double, configure: (Candidate) -> Unit = {}) {
            synchronized(candidates) {
                if (song == null || !RecommendPrompts.isValidCandidate(song)) return
                val primary = TasteProfileBuilder.primaryArtist(song.artist)
                val identity = RecommendPrompts.songIdentity(song)
                val heard = identity in heardIdentities || (song.id.isNotBlank() && song.id in heardIds)
                val skipPenalty = (skippedArtists[primary] ?: 0) * 0.9
                val adjusted = rawScore - skipPenalty - if (heard) 8.0 else 0.0

                val existing = candidates[identity]
                if (existing == null) {
                    val candidate = Candidate(
                        song = song,
                        identity = identity,
                        primaryArtist = primary,
                        score = adjusted,
                        heard = heard,
                    )
                    candidate.origins += origin
                    candidate.albumName = song.album
                    configure(candidate)
                    candidates[identity] = candidate
                } else {
                    // 多来源命中同一首歌：保留信息更全的封面，并给一点加成
                    existing.score = maxOf(existing.score, adjusted) + 0.35
                    existing.origins += origin
                    if (existing.song.coverUrl == null && song.coverUrl != null) {
                        // 同身份不同 id：不替换，避免破坏已算好的来源信息
                    }
                    configure(existing)
                }
            }
        }

        val favorites = profile.topArtists.take(3)
        val maxWeight = favorites.maxOfOrNull { it.weight } ?: 1.0

        coroutineScope {
            val jobs = ArrayList<kotlinx.coroutines.Deferred<Unit>>()

            // A. 常听歌手的专辑里找「还没听过」的歌
            favorites.forEach { taste ->
                jobs += async {
                    val artistInfo = net { source.searchArtist(taste.name) } ?: return@async
                    val albums = net { source.artistAlbums(artistInfo.id) }
                        .filter { it.size >= 6 && it.id.isNotBlank() }
                        .take(2)
                    val affinity = ((taste.weight / maxWeight).coerceIn(0.0, 1.0)).toFloat()
                    val completion = taste.completionRate
                    albums.forEachIndexed { albumIndex, album ->
                        val songs = net { source.albumSongs(album.id) }
                        songs.take(14).forEachIndexed { trackIndex, song ->
                            val primary = TasteProfileBuilder.primaryArtist(song.artist)
                            if (!primary.contains(taste.name) && !taste.name.contains(primary)) return@forEachIndexed
                            val score = 3.0 + 1.4 * affinity + 0.5 * completion +
                                (0.35 - albumIndex * 0.12) - trackIndex * 0.015
                            add(song, "artist:${taste.name}", score) { c ->
                                c.fromFavorite = true
                                c.favoriteArtist = taste.name
                                if (c.albumName.isBlank()) c.albumName = album.name
                            }
                        }
                    }
                }
            }

            // B. 模型标签 → 官方高赞分类歌单 → 曲目
            val tagPlaylists = ArrayList<Triple<PlaylistSummary, String, Float>>()
            val playlistLists = tags.take(3).map { tag ->
                async { tag to net { source.categoryPlaylists(tag, 4) } }
            }.awaitAll()
            playlistLists.forEach { (tag, list) ->
                val chosen = list
                    .filter { it.id.isNotBlank() && it.trackCount in 10..200 }
                    .sortedByDescending { it.playCount }
                    .take(if (tag == tags.firstOrNull()) 2 else 1)
                chosen.forEach { tagPlaylists += Triple(it, tag, tagWeights[tag] ?: 0.15f) }
            }
            tagPlaylists.forEach { (summary, tag, weight) ->
                jobs += async {
                    val detail = net { source.playlistDetail(summary.id).getOrNull() } ?: return@async
                    val tracks = detail.tracks.take(30)
                    if (tracks.isEmpty()) return@async
                    val detailTags = detail.tags.ifEmpty { listOf(tag) }
                    val matched = RecommendPrompts.matchedTags(tags, detailTags)
                    val matchedCount = matched.size.coerceAtLeast(if (detailTags.any { it == tag }) 1 else 0)
                    val playlistArtists = tracks.map { TasteProfileBuilder.primaryArtist(it.artist) }.toSet()
                    val favoriteIntersection = favorites.any { taste -> playlistArtists.any { it.equals(taste.name, true) } }
                    tracks.forEachIndexed { index, song ->
                        val primary = TasteProfileBuilder.primaryArtist(song.artist)
                        val favoriteTaste = favorites.firstOrNull { it.name.equals(primary, true) }
                        val base = RecommendPrompts.playlistTrackScore(
                            detail = detail,
                            trackIndex = index,
                            subscribedCount = summary.playCount,
                            matchedTagCount = matchedCount,
                        )
                        var score = base + weight * 1.8
                        if (favoriteTaste != null) score += 1.6
                        if (favoriteIntersection && favoriteTaste == null) score += 0.35
                        add(song, "playlist:$tag", score) { c ->
                            if (c.playlistTag == null) {
                                c.playlistTag = tag
                                c.playlistName = detail.name.ifBlank { summary.name }
                            }
                            if (favoriteTaste != null) {
                                c.fromFavorite = true
                                c.favoriteArtist = favoriteTaste.name
                            }
                            if (c.albumName.isBlank()) c.albumName = song.album
                        }
                    }
                }
            }

            jobs.awaitAll()
        }

        return candidates
    }

    private fun buildSortedPool(
        pool: Map<String, Candidate>,
        profile: TasteProfile,
        tags: List<String>,
        tagWeights: Map<String, Float>,
    ): List<Candidate> {
        val timeSlotTag = RecommendPrompts.TAGS.firstOrNull { it == profile.timeSlot }
        return pool.values.sortedByDescending { c ->
            var score = c.score
            // 模型排第一的标签对应的歌单再抬一点，让主氛围更明确
            if (tags.isNotEmpty() && c.playlistTag == tags.first()) score += 0.25
            // 时段词（如「夜晚」「清晨」）恰好也是模型选中的标签时，给对应歌单一点点共振
            if (timeSlotTag != null && c.playlistTag == timeSlotTag && timeSlotTag in tags) score += 0.15
            score
        }
    }

    private suspend fun fillWithHotSongs(pool: MutableMap<String, Candidate>, profile: TasteProfile) {
        val hot = net { source.hotSongs(24) }
        hot.forEachIndexed { index, song ->
            if (!RecommendPrompts.isValidCandidate(song)) return@forEachIndexed
            val identity = RecommendPrompts.songIdentity(song)
            if (identity in pool) return@forEachIndexed
            val primary = TasteProfileBuilder.primaryArtist(song.artist)
            val candidate = Candidate(
                song = song,
                identity = identity,
                primaryArtist = primary,
                score = 0.5 - index * 0.01,
                heard = false,
            )
            candidate.origins += "chart"
            candidate.albumName = song.album
            pool[identity] = candidate
        }
    }

    /**
     * 按优先级挑歌，同时保证：
     * - 同一歌手最多 [perArtist] 首
     * - 同一来源组（某位常听歌手 / 某个标签歌单 / 热门）最多 3 首
     * - 同一专辑最多 2 首
     * 不够数时第二轮只放宽来源组限制，仍守住同一歌手上限。
     */
    private fun pickDiverse(
        sorted: List<Candidate>,
        limit: Int,
        perArtist: Int = 2,
    ): List<Candidate> {
        val picked = ArrayList<Candidate>()
        val artistCounts = HashMap<String, Int>()
        val groupCounts = HashMap<String, Int>()
        val albumCounts = HashMap<String, Int>()

        fun tryPick(c: Candidate, maxPerGroup: Int): Boolean {
            if (picked.any { it.identity == c.identity }) return false
            val artistKey = c.primaryArtist.lowercase()
            if ((artistCounts[artistKey] ?: 0) >= perArtist) return false
            if ((groupCounts[c.groupKey] ?: 0) >= maxPerGroup) return false
            val albumKey = c.albumName.trim().lowercase()
            if (albumKey.isNotEmpty() && albumKey != "未知专辑" && (albumCounts[albumKey] ?: 0) >= 3) return false
            return true
        }

        fun commit(c: Candidate) {
            picked += c
            val artistKey = c.primaryArtist.lowercase()
            artistCounts[artistKey] = (artistCounts[artistKey] ?: 0) + 1
            groupCounts[c.groupKey] = (groupCounts[c.groupKey] ?: 0) + 1
            val albumKey = c.albumName.trim().lowercase()
            if (albumKey.isNotEmpty() && albumKey != "未知专辑") {
                albumCounts[albumKey] = (albumCounts[albumKey] ?: 0) + 1
            }
        }

        for (c in sorted) {
            if (picked.size >= limit) break
            if (tryPick(c, maxPerGroup = 3)) commit(c)
        }
        if (picked.size < limit) {
            for (c in sorted) {
                if (picked.size >= limit) break
                if (tryPick(c, maxPerGroup = 4)) commit(c)
            }
        }
        return picked
    }

    private fun reasonFor(c: Candidate, tags: List<String>): String {
        val favorite = c.favoriteArtist
        val album = c.albumName.trim()
        return when {
            c.fromFavorite && favorite != null && c.playlistTag == null -> {
                if (album.isNotEmpty() && album != "未知专辑") "你常听${favorite}，这首藏在《$album》里"
                else "你常听${favorite}，这首正合你的口味"
            }

            c.playlistTag != null -> {
                val tag = c.playlistTag
                val playlist = c.playlistName?.takeIf { it.isNotBlank() }
                when {
                    playlist != null -> "「${RecommendPrompts.compactPlaylistName(playlist)}」里的${tag}氛围，适合此刻"
                    tags.contains(tag) -> "应和此刻的${tag}氛围，来自高赞歌单"
                    else -> "来自高赞歌单，适合此刻的${tags.firstOrNull() ?: "心情"}"
                }
            }

            c.fromFavorite && favorite != null -> "你常听${favorite}，这首歌也在${favorite}的专辑里"
            else -> "近期很多人都在听，适合此刻的热门单曲"
        }
    }

    private fun originLabel(c: Candidate): String = when {
        c.fromFavorite && c.playlistTag == null -> "常听歌手"
        c.fromFavorite && c.playlistTag != null -> "常听歌手 · ${c.playlistTag}"
        c.playlistTag != null -> "${c.playlistTag}歌单"
        else -> "热门单曲"
    }

    private suspend fun <T> net(block: suspend () -> T): T = netSemaphore.withPermit { block() }
}
