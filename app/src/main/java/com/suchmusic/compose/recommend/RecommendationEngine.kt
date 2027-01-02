package com.suchmusic.compose.recommend

import com.suchmusic.compose.data.repo.RecommendationSource
import com.suchmusic.compose.data.store.LibraryStore
import com.suchmusic.compose.data.store.PlayHistoryStore
import com.suchmusic.compose.data.store.RecommendationStore
import com.suchmusic.compose.data.store.TasteFeedbackStore
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.Recommendation
import com.suchmusic.compose.model.RecommendedSong
import com.suchmusic.compose.model.Song
import java.io.File
import java.util.Calendar
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

enum class RecommendStage { Reading, WakingModel, Understanding, Exploring, Picking, Assembling, Done }

data class RecommendProgress(
    val stage: RecommendStage,
    val message: String,
    /** 0..6，用于进度点。 */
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
    var similarToName: String? = null,
    var albumName: String = "",
    var playlistName: String? = null,
    var playlistTag: String? = null,
    var heard: Boolean = false,
) {
    val groupKey: String
        get() = when {
            similarToName != null -> "simi:$similarToName"
            fromFavorite -> "fav:${favoriteArtist.orEmpty()}"
            playlistTag != null -> "tag:$playlistTag"
            else -> "chart"
        }
}

/**
 * 「猜你想听」混合智能推荐引擎（低占用 + 多路召回 + 本机在线学习 + 可选本机 Qwen3-0.6B 语义增强）。
 *
 * 完整链路（全部本机运算，画像不出设备）：
 * 1. 读取本机听歌画像（24h 个人时段分布 + 完成率 + 跳过 + 喜欢 + 此刻正在播放 + 在线正负反馈权重）
 * 2. 并行预召回协同过滤相似歌曲（`similarSongs`）与常听歌手金曲（`artistTopSongs`），同时按需唤醒本机 0.6B（`nCtx=512` 省一半 KV 显存）
 * 3. 标签理解（小模型语义 × 本地先验 × 在线反馈 × 个人时段），抓取高赞氛围歌单
 * 4. 过滤已拉黑曲目、冷却近期已推曲目（保证「换一批」次次新鲜）、叠加在线正负反馈权重
 * 5. 可选 0.6B 候选复排 + 多样性终选 8 首 + 拟人化推荐理由
 * 6. 推理结束 45 秒空闲自动释放原生模型句柄，避免 ~450MB 原生内存常驻
 */
class RecommendationEngine(
    private val source: RecommendationSource,
    private val history: PlayHistoryStore,
    private val library: LibraryStore,
    private val models: ModelManager,
    private val cache: RecommendationStore,
    private val uiDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val feedback: TasteFeedbackStore? = null,
    private val nowPlayingProvider: () -> Song? = { null },
    private val ioScope: CoroutineScope? = null,
) {
    private val mutex = Mutex()
    private val netSemaphore = Semaphore(4)
    @Volatile
    private var handle: Long = 0L
    private var handlePath: String? = null
    private var idleUnloadJob: Job? = null

    private val _cached = MutableStateFlow(cache.load())
    val cached: StateFlow<Recommendation?> = _cached.asStateFlow()

    val modelReady: Boolean get() = LocalLlm.isAvailable && models.isReady

    fun unloadModel() {
        idleUnloadJob?.cancel()
        idleUnloadJob = null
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

    /**
     * 用户点击「不感兴趣」：
     * 1. 立即写入本机负反馈权重并 30 天内屏蔽该曲目；
     * 2. 立即从当前展示列表里平滑移除，无需重新等待加载。
     */
    fun dislike(song: Song, tags: List<String> = emptyList()) {
        val current = _cached.value
        val activeTags = tags.ifEmpty { current?.tags.orEmpty() }
        feedback?.recordDislike(song, activeTags)
        if (current != null) {
            val targetId = RecommendPrompts.songIdentity(song)
            val remaining = current.songs.filterNot {
                it.song.key == song.key || RecommendPrompts.songIdentity(it.song) == targetId
            }
            if (remaining.size != current.songs.size) {
                val updated = current.copy(songs = remaining)
                cache.save(updated)
                _cached.value = updated
            }
        }
    }

    /** 用户点赞收藏时同步给本机口味权重。 */
    fun recordLike(song: Song, tags: List<String> = emptyList()) {
        val activeTags = tags.ifEmpty { _cached.value?.tags.orEmpty() }
        feedback?.recordLike(song, activeTags)
    }

    /** 播放器曲目结束 / 切歌时自动喂入完成度信号。 */
    fun recordPlaybackOutcome(song: Song, completion: Double) {
        feedback?.recordPlaybackOutcome(song, completion)
    }

    fun resetFeedback() {
        feedback?.clear()
    }

    suspend fun generate(
        preferredTag: String? = null,
        onProgress: (RecommendProgress) -> Unit,
    ): Result<Recommendation> {
        idleUnloadJob?.cancel()
        return try {
            val result = mutex.withLock {
                withContext(Dispatchers.IO) {
                    val emit: suspend (RecommendProgress) -> Unit = { progress ->
                        withContext(uiDispatcher) { onProgress(progress) }
                    }
                    generateInternal(preferredTag?.trim()?.takeIf { it.isNotEmpty() }, emit)
                }
            }
            cache.save(result)
            _cached.value = result
            feedback?.recordRecommended(result.songs.map { it.song })
            scheduleIdleUnload()
            Result.success(result)
        } catch (e: CancellationException) {
            scheduleIdleUnload()
            throw e
        } catch (e: Exception) {
            scheduleIdleUnload()
            Result.failure(e)
        }
    }

    /** 兼容旧的单参调用签名。 */
    suspend fun generate(onProgress: (RecommendProgress) -> Unit): Result<Recommendation> =
        generate(preferredTag = null, onProgress = onProgress)

    private fun scheduleIdleUnload() {
        val scope = ioScope ?: return
        if (handle == 0L) return
        idleUnloadJob?.cancel()
        idleUnloadJob = scope.launch(Dispatchers.IO) {
            delay(IDLE_UNLOAD_MS)
            if (mutex.tryLock()) {
                try {
                    unloadModel()
                } finally {
                    mutex.unlock()
                }
            }
        }
    }

    private suspend fun generateInternal(
        preferredTag: String?,
        emit: suspend (RecommendProgress) -> Unit,
    ): Recommendation {
        emit(RecommendProgress(RecommendStage.Reading, "正在分析你的听歌口味与时段偏好…", 0))
        val profile = TasteProfileBuilder.build(
            history = history.snapshot,
            library = library.snapshot,
            calendar = Calendar.getInstance(),
            nowPlaying = nowPlayingProvider(),
        )
        val startedAt = System.currentTimeMillis()
        val learnedTagWeights = feedback?.tagWeightsSnapshot().orEmpty()

        // 并行：一边按需唤醒本机小模型，一边提前通过协同过滤 & 常听歌手召回高相关性种子候选
        val engine: Long
        val seedCandidates: LinkedHashMap<String, Candidate>
        coroutineScope {
            val preloadDef = async { prefetchPersonalCandidates(profile) }
            val modelDef = async {
                if (modelReady) {
                    emit(RecommendProgress(RecommendStage.WakingModel, "正在唤醒本机小模型…", 1))
                    ensureEngine()
                } else {
                    0L
                }
            }
            engine = modelDef.await()
            seedCandidates = preloadDef.await()
        }

        // ── 1. 标签理解（小模型语义 × 本地先验 × 在线反馈 × 个人时段） ──
        val hintTags = TasteHints.hintTags(profile)
        var usedModel = false
        val rankedTags: List<Pair<String, Float>>
        if (preferredTag != null && preferredTag in RecommendPrompts.TAGS) {
            val base = RecommendPrompts.combineTagScores(profile, null, learnedTagWeights)
                .filterNot { it.first == preferredTag }
            rankedTags = (listOf(preferredTag to 1.0f) + base.take(3))
        } else if (engine != 0L) {
            emit(RecommendProgress(RecommendStage.Understanding, "小模型正在感知你此刻的心境…", 2))
            val prompt = RecommendPrompts.tagPrompt(profile, hintTags)
            val raw = LocalLlm.classify(engine, prompt, RecommendPrompts.TAGS)
            if (raw.size == RecommendPrompts.TAGS.size) {
                rankedTags = RecommendPrompts.combineTagScores(profile, raw, learnedTagWeights)
                usedModel = true
            } else {
                rankedTags = RecommendPrompts.combineTagScores(profile, null, learnedTagWeights)
            }
        } else {
            rankedTags = RecommendPrompts.combineTagScores(profile, null, learnedTagWeights)
        }
        val safeRanked = rankedTags.ifEmpty {
            RecommendPrompts.fallbackTags(profile).map { it to 0.2f }
        }
        val tags = safeRanked.map { it.first }
        val maxTagScore = safeRanked.maxOf { it.second }.coerceAtLeast(1e-4f)
        val tagWeights = safeRanked.associate { it.first to it.second / maxTagScore }

        // ── 2. 氛围歌单召回并合并个性化候选池 ──
        emit(RecommendProgress(RecommendStage.Exploring, "正在「${tags.take(2).joinToString(" · ")}」氛围里挑歌…", 3))
        val pool = collectTagPlaylistCandidates(seedCandidates, profile, tags, tagWeights, learnedTagWeights)

        emit(RecommendProgress(RecommendStage.Picking, "正在去重、过滤并匹配你的口味…", 4))
        var sorted = buildSortedPool(pool, profile, tags, learnedTagWeights)
        if (sorted.count { !it.heard } < 5) {
            fillWithHotSongs(pool)
            sorted = buildSortedPool(pool, profile, tags, learnedTagWeights)
        }
        if (sorted.isEmpty()) {
            throw RecommendException("没有找到合适的候选歌曲，请检查网络后重试")
        }

        val shortlist = pickDiverse(sorted, limit = 12, perArtist = 2)
        var usedRerank = false
        val finalOrder: List<Candidate> = if (engine != 0L && shortlist.size >= 3) {
            emit(RecommendProgress(RecommendStage.Picking, "小模型正在从 ${shortlist.size} 首候选中精选…", 5))
            val labels = shortlist.map { candidate ->
                "《${candidate.song.name.trim()}》- ${candidate.primaryArtist}"
            }
            val raw = LocalLlm.classify(engine, RecommendPrompts.rerankPrompt(profile, tags), labels)
            if (raw.size == shortlist.size) {
                val llmZ = RecommendPrompts.zScores(raw)
                val detZ = RecommendPrompts.zScores(shortlist.map { it.score })
                usedRerank = true
                val blended = shortlist.indices
                    .sortedByDescending { i -> 0.74 * detZ[i] + 0.26 * llmZ[i] }
                    .map { shortlist[it] }
                pickDiverse(blended, limit = 8, perArtist = 2)
            } else {
                pickDiverse(shortlist, limit = 8, perArtist = 2)
            }
        } else {
            pickDiverse(shortlist, limit = 8, perArtist = 2)
        }

        emit(RecommendProgress(RecommendStage.Assembling, "正在生成推荐理由…", 6))
        val recommended = finalOrder.map { candidate ->
            RecommendedSong(
                song = candidate.song,
                reason = reasonFor(candidate, tags),
                origin = originLabel(candidate),
            )
        }
        if (recommended.isEmpty()) throw RecommendException("这次没有挑出合适的歌，再试一次吧")

        val usedLlm = usedModel || usedRerank
        return Recommendation(
            mood = RecommendPrompts.moodLabel(tags, profile.timeSlot),
            summary = RecommendPrompts.summary(profile, tags, usedLlm),
            tags = tags,
            songs = recommended,
            createdAt = startedAt,
            model = if (usedLlm) ModelManager.MODEL_DISPLAY_NAME else "智能口味引擎",
            fromModel = usedLlm,
            timeLabel = profile.timeLabel,
            coldStart = profile.coldStart,
        )
    }

    // ── 模型加载（低内存配置：nCtx = 512） ──

    private fun ensureEngine(): Long {
        if (!LocalLlm.isAvailable) return 0L
        if (!models.isReady) return 0L
        val file = File(models.modelPath)
        if (!file.exists()) return 0L
        if (handle != 0L && handlePath == file.absolutePath) return handle
        unloadModel()
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        // 标签分类与候选复排 prompt 均 < 300 tokens，512 上下文即可减半 KV Cache 内存
        val created = LocalLlm.create(file.absolutePath, 512, threads)
        if (created != 0L) {
            handle = created
            handlePath = file.absolutePath
        }
        return created
    }

    // ── 候选池（协同过滤 + 常听歌手金曲/专辑 + 氛围歌单） ──

    private fun buildHistoryLookups(): Triple<HashSet<String>, HashSet<String>, HashMap<String, Int>> {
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
        return Triple(heardIdentities, heardIds, skippedArtists)
    }

    private fun offerCandidate(
        candidates: LinkedHashMap<String, Candidate>,
        heardIdentities: Set<String>,
        heardIds: Set<String>,
        skippedArtists: Map<String, Int>,
        song: Song?,
        origin: String,
        rawScore: Double,
        configure: (Candidate) -> Unit = {},
    ) {
        synchronized(candidates) {
            if (song == null || !RecommendPrompts.isValidCandidate(song)) return
            val identity = RecommendPrompts.songIdentity(song)
            // 用户明确点过「不感兴趣」的曲目直接剔除
            if (feedback?.isDisliked(identity) == true) return
            val primary = TasteProfileBuilder.primaryArtist(song.artist)
            val heard = identity in heardIdentities || (song.id.isNotBlank() && song.id in heardIds)
            val skipPenalty = (skippedArtists[primary] ?: 0) * 0.9
            val artistFb = feedback?.artistDelta(primary) ?: 0.0
            val recentCooldown = if (feedback?.isRecentlyRecommended(identity) == true) 3.4 else 0.0
            // 轻量探索扰动（±0.18）保证每次「换一批」同分候选能自然轮换
            val exploration = Random.nextDouble(-0.18, 0.18)
            val adjusted = rawScore + artistFb * 0.85 - skipPenalty - recentCooldown + exploration - if (heard) 8.0 else 0.0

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
                // 多路命中同一首歌（比如既是相似歌曲又在氛围歌单里）：强交叉验证加分
                existing.score = maxOf(existing.score, adjusted) + 0.55
                existing.origins += origin
                configure(existing)
            }
        }
    }

    /** 路径 A（协同过滤相似曲）+ 路径 B（常听歌手热门曲 + 专辑深挖）：可与小模型加载并行跑。 */
    private suspend fun prefetchPersonalCandidates(profile: TasteProfile): LinkedHashMap<String, Candidate> {
        val candidates = LinkedHashMap<String, Candidate>()
        val (heardIdentities, heardIds, skippedArtists) = buildHistoryLookups()
        val favorites = profile.topArtists.take(3)
        val maxWeight = favorites.maxOfOrNull { it.weight } ?: 1.0

        coroutineScope {
            val jobs = ArrayList<kotlinx.coroutines.Deferred<Unit>>()

            // A. 协同过滤相似歌曲：根据正在听 / 最近高完播 / 喜欢的种子歌找真正同频的新歌
            profile.seedSongs.take(3).forEachIndexed { seedIdx, seed ->
                jobs += async {
                    val similar = net { source.similarSongs(seed.id, 10) }
                    similar.forEachIndexed { idx, song ->
                        val score = 5.65 - seedIdx * 0.25 - idx * 0.12
                        offerCandidate(candidates, heardIdentities, heardIds, skippedArtists, song, "simi:${seed.id}", score) { c ->
                            if (c.similarToName == null) c.similarToName = seed.name
                            if (c.albumName.isBlank()) c.albumName = song.album
                        }
                    }
                }
            }

            // B. 常听歌手热门曲（单请求快召回）+ 精选专辑深挖
            favorites.forEach { taste ->
                jobs += async {
                    val artistInfo = net { source.searchArtist(taste.name) } ?: return@async
                    val affinity = ((taste.weight / maxWeight).coerceIn(0.0, 1.0)).toFloat()
                    val completion = taste.completionRate
                    val hourMatchBonus = if (profile.hourArtists.any { it.equals(taste.name, ignoreCase = true) }) 0.45 else 0.0

                    // 优先拉歌手热门 50 首（1 次请求，速度快且质量高）
                    val topSongs = net { source.artistTopSongs(artistInfo.id) }
                    topSongs.take(24).forEachIndexed { idx, song ->
                        val primary = TasteProfileBuilder.primaryArtist(song.artist)
                        if (!primary.contains(taste.name, true) && !taste.name.contains(primary, true)) return@forEachIndexed
                        val score = 3.25 + 1.35 * affinity + 0.55 * completion + hourMatchBonus - idx * 0.025
                        offerCandidate(candidates, heardIdentities, heardIds, skippedArtists, song, "artist-top:${taste.name}", score) { c ->
                            c.fromFavorite = true
                            c.favoriteArtist = taste.name
                            if (c.albumName.isBlank()) c.albumName = song.album
                        }
                    }

                    // 补充 1 张专辑挖掘非热单宝藏（若热门接口为空则兜底拉 2 张专辑）
                    val albumLimit = if (topSongs.isEmpty()) 2 else 1
                    val albums = net { source.artistAlbums(artistInfo.id) }
                        .filter { it.size >= 6 && it.id.isNotBlank() }
                        .take(albumLimit)
                    albums.forEachIndexed { albumIndex, album ->
                        val songs = net { source.albumSongs(album.id) }
                        songs.take(14).forEachIndexed { trackIndex, song ->
                            val primary = TasteProfileBuilder.primaryArtist(song.artist)
                            if (!primary.contains(taste.name, true) && !taste.name.contains(primary, true)) return@forEachIndexed
                            val score = 3.0 + 1.3 * affinity + 0.5 * completion + hourMatchBonus +
                                (0.30 - albumIndex * 0.12) - trackIndex * 0.015
                            offerCandidate(candidates, heardIdentities, heardIds, skippedArtists, song, "artist:${taste.name}", score) { c ->
                                c.fromFavorite = true
                                c.favoriteArtist = taste.name
                                if (c.albumName.isBlank()) c.albumName = album.name
                            }
                        }
                    }
                }
            }

            jobs.awaitAll()
        }
        return candidates
    }

    /** 路径 C：按理解出的氛围标签拉取高赞分类歌单并融合到候选池。 */
    private suspend fun collectTagPlaylistCandidates(
        candidates: LinkedHashMap<String, Candidate>,
        profile: TasteProfile,
        tags: List<String>,
        tagWeights: Map<String, Float>,
        learnedTagWeights: Map<String, Double>,
    ): LinkedHashMap<String, Candidate> {
        val (heardIdentities, heardIds, skippedArtists) = buildHistoryLookups()
        val favorites = profile.topArtists.take(3)

        val fetchedDetails = coroutineScope {
            val tagPlaylists = ArrayList<Triple<PlaylistSummary, String, Float>>()
            val playlistLists = tags.take(3).map { tag ->
                async { tag to net { source.categoryPlaylists(tag, 5) } }
            }.awaitAll()
            playlistLists.forEach { (tag, list) ->
                val chosen = list
                    .filter { it.id.isNotBlank() && it.trackCount in 10..200 }
                    .sortedByDescending { it.playCount }
                    .take(if (tag == tags.firstOrNull()) 2 else 1)
                chosen.forEach { tagPlaylists += Triple(it, tag, tagWeights[tag] ?: 0.15f) }
            }
            tagPlaylists.map { entry ->
                async { entry to net { source.playlistDetail(entry.first.id).getOrNull() } }
            }.awaitAll()
        }

        fetchedDetails.forEach { (entry, detail) ->
            if (detail == null) return@forEach
            val (summary, tag, weight) = entry
            val tracks = detail.tracks.take(30)
            if (tracks.isEmpty()) return@forEach
            val detailTags = detail.tags.ifEmpty { listOf(tag) }
            val matched = RecommendPrompts.matchedTags(tags, detailTags)
            val matchedCount = matched.size.coerceAtLeast(if (detailTags.any { it == tag }) 1 else 0)
            val playlistArtists = tracks.map { TasteProfileBuilder.primaryArtist(it.artist) }.toSet()
            val favoriteIntersection = favorites.any { taste -> playlistArtists.any { it.equals(taste.name, true) } }
            val tagFb = (learnedTagWeights[tag] ?: 0.0) * 0.4
            tracks.forEachIndexed { index, song ->
                val primary = TasteProfileBuilder.primaryArtist(song.artist)
                val favoriteTaste = favorites.firstOrNull { it.name.equals(primary, true) }
                val base = RecommendPrompts.playlistTrackScore(
                    detail = detail,
                    trackIndex = index,
                    subscribedCount = summary.playCount,
                    matchedTagCount = matchedCount,
                )
                var score = base + weight * 1.8 + tagFb
                if (favoriteTaste != null) score += 1.6
                if (favoriteIntersection && favoriteTaste == null) score += 0.35
                offerCandidate(candidates, heardIdentities, heardIds, skippedArtists, song, "playlist:$tag", score) { c ->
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
        return candidates
    }

    private fun buildSortedPool(
        pool: Map<String, Candidate>,
        profile: TasteProfile,
        tags: List<String>,
        learnedTagWeights: Map<String, Double>,
    ): List<Candidate> {
        val timeSlotTag = RecommendPrompts.TAGS.firstOrNull { it == profile.timeSlot }
        return pool.values.sortedByDescending { c ->
            var score = c.score
            if (tags.isNotEmpty() && c.playlistTag == tags.first()) score += 0.25
            if (timeSlotTag != null && c.playlistTag == timeSlotTag && timeSlotTag in tags) score += 0.15
            c.playlistTag?.let { score += (learnedTagWeights[it] ?: 0.0) * 0.25 }
            score
        }
    }

    private suspend fun fillWithHotSongs(pool: MutableMap<String, Candidate>) {
        val hot = net { source.hotSongs(24) }
        hot.forEachIndexed { index, song ->
            if (!RecommendPrompts.isValidCandidate(song)) return@forEachIndexed
            val identity = RecommendPrompts.songIdentity(song)
            if (feedback?.isDisliked(identity) == true) return@forEachIndexed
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
        val similar = c.similarToName?.takeIf { it.isNotBlank() }
        val favorite = c.favoriteArtist
        val album = c.albumName.trim()
        return when {
            similar != null -> "和《$similar》同频，喜欢它的人也常听这首"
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
        c.similarToName != null -> "相似同频"
        c.fromFavorite && c.playlistTag == null -> "常听歌手"
        c.fromFavorite && c.playlistTag != null -> "常听歌手 · ${c.playlistTag}"
        c.playlistTag != null -> "${c.playlistTag}歌单"
        else -> "热门单曲"
    }

    private suspend fun <T> net(block: suspend () -> T): T = netSemaphore.withPermit { block() }

    private companion object {
        const val IDLE_UNLOAD_MS = 45_000L
    }
}
