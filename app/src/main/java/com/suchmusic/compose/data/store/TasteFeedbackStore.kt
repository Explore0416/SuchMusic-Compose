package com.suchmusic.compose.data.store

import com.suchmusic.compose.model.Song
import com.suchmusic.compose.recommend.RecommendPrompts
import com.suchmusic.compose.recommend.TasteProfileBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * 本机在线偏好学习存储（只存本机，不上传）。
 *
 * 记录：
 * - 用户明确点「不感兴趣」的歌曲（30 天屏蔽）及歌手/标签负权重
 * - 高完播 / 喜欢 / 跳过对歌手与标签的增量权重（指数衰减，越用越懂你）
 * - 近期已推荐歌曲冷却池（24 小时内降权，保证「换一批」次次新鲜）
 */
class TasteFeedbackStore(
    private val store: KeyValueStore,
    private val ioScope: CoroutineScope? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()
    private val disliked = LinkedHashMap<String, Long>()
    private val artistWeights = LinkedHashMap<String, Double>()
    private val tagWeights = LinkedHashMap<String, Double>()
    private val recentShown = LinkedHashMap<String, Long>()
    private var writeJob: Job? = null

    init {
        load()
    }

    fun isDisliked(identity: String): Boolean = synchronized(lock) {
        val ts = disliked[identity] ?: return false
        if (clock() - ts > DISLIKE_TTL_MS) {
            disliked.remove(identity)
            return false
        }
        true
    }

    fun isRecentlyRecommended(identity: String): Boolean = synchronized(lock) {
        val ts = recentShown[identity] ?: return false
        if (clock() - ts > RECENT_SHOWN_TTL_MS) {
            recentShown.remove(identity)
            return false
        }
        true
    }

    fun artistDelta(artist: String): Double = synchronized(lock) {
        artistWeights[artist.trim().lowercase()] ?: 0.0
    }

    fun tagWeightsSnapshot(): Map<String, Double> = synchronized(lock) {
        LinkedHashMap(tagWeights)
    }

    fun dislikedCount(): Int = synchronized(lock) { disliked.size }

    /** 用户明确点击「不感兴趣」：立刻拉黑该曲目并下调对应歌手与标签权重。 */
    fun recordDislike(song: Song, tags: List<String> = emptyList()) {
        val now = clock()
        val identity = RecommendPrompts.songIdentity(song)
        val artistKey = TasteProfileBuilder.primaryArtist(song.artist).lowercase()
        synchronized(lock) {
            disliked[identity] = now
            trimOldest(disliked, MAX_DISLIKED)
            adjust(artistWeights, artistKey, -0.75, -3.0, 3.0, MAX_ARTISTS)
            tags.forEach { tag -> adjust(tagWeights, tag, -0.30, -2.0, 2.0, MAX_TAGS) }
        }
        schedulePersist()
    }

    /** 用户明确点赞喜欢，或从推荐列表点击并完整播放。 */
    fun recordLike(song: Song, tags: List<String> = emptyList()) {
        val identity = RecommendPrompts.songIdentity(song)
        val artistKey = TasteProfileBuilder.primaryArtist(song.artist).lowercase()
        synchronized(lock) {
            disliked.remove(identity)
            adjust(artistWeights, artistKey, +0.55, -3.0, 3.0, MAX_ARTISTS)
            tags.forEach { tag -> adjust(tagWeights, tag, +0.25, -2.0, 2.0, MAX_TAGS) }
        }
        schedulePersist()
    }

    /** 播放结算反馈：高完播率（≥80%）加分，秒切（<25%）轻微降权。 */
    fun recordPlaybackOutcome(song: Song, completion: Double) {
        val artistKey = TasteProfileBuilder.primaryArtist(song.artist).lowercase()
        if (artistKey.isEmpty() || artistKey == "未知歌手") return
        val delta = when {
            completion >= 0.80 -> +0.22
            completion < 0.25 -> -0.18
            else -> return
        }
        synchronized(lock) {
            adjust(artistWeights, artistKey, delta, -3.0, 3.0, MAX_ARTISTS)
        }
        schedulePersist()
    }

    /** 记录本轮已展示给用户的推荐曲，下次「换一批」主动避开。 */
    fun recordRecommended(songs: List<Song>) {
        if (songs.isEmpty()) return
        val now = clock()
        synchronized(lock) {
            songs.forEach { song ->
                recentShown[RecommendPrompts.songIdentity(song)] = now
            }
            trimOldest(recentShown, MAX_RECENT_SHOWN)
        }
        schedulePersist()
    }

    fun clear() {
        synchronized(lock) {
            disliked.clear()
            artistWeights.clear()
            tagWeights.clear()
            recentShown.clear()
        }
        flush()
    }

    fun flush() {
        val encoded = synchronized(lock) {
            writeJob?.cancel()
            encodeLocked()
        }
        store.putString(KEY_FEEDBACK, encoded)
    }

    private fun adjust(
        map: LinkedHashMap<String, Double>,
        key: String,
        delta: Double,
        minVal: Double,
        maxVal: Double,
        limit: Int,
    ) {
        if (key.isBlank()) return
        // 轻微衰减旧权重再累加，让近期口味反应更快
        val current = (map[key] ?: 0.0) * 0.94 + delta
        val clamped = current.coerceIn(minVal, maxVal)
        map.remove(key)
        map[key] = clamped
        while (map.size > limit) {
            val eldest = map.keys.firstOrNull() ?: break
            map.remove(eldest)
        }
    }

    private fun trimOldest(map: LinkedHashMap<String, Long>, maxSize: Int) {
        while (map.size > maxSize) {
            val eldest = map.entries.minByOrNull { it.value }?.key ?: break
            map.remove(eldest)
        }
    }

    private fun schedulePersist() {
        val scope = ioScope
        if (scope == null) {
            store.putString(KEY_FEEDBACK, synchronized(lock) { encodeLocked() })
        } else {
            synchronized(lock) {
                writeJob?.cancel()
                writeJob = scope.launch(Dispatchers.IO) {
                    delay(250L)
                    val json = synchronized(lock) { encodeLocked() }
                    store.putString(KEY_FEEDBACK, json)
                }
            }
        }
    }

    private fun encodeLocked(): String = JSONObject().apply {
        put("disliked", JSONObject().apply { disliked.forEach { (k, v) -> put(k, v) } })
        put("artists", JSONObject().apply { artistWeights.forEach { (k, v) -> put(k, v) } })
        put("tags", JSONObject().apply { tagWeights.forEach { (k, v) -> put(k, v) } })
        put("recentShown", JSONObject().apply { recentShown.forEach { (k, v) -> put(k, v) } })
    }.toString()

    private fun load() {
        val raw = store.getString(KEY_FEEDBACK) ?: return
        try {
            val root = JSONObject(raw)
            val now = clock()
            root.optJSONObject("disliked")?.let { obj ->
                obj.keys().forEach { k ->
                    val ts = obj.optLong(k, 0L)
                    if (ts > 0L && now - ts <= DISLIKE_TTL_MS) disliked[k] = ts
                }
            }
            root.optJSONObject("artists")?.let { obj ->
                obj.keys().forEach { k ->
                    val v = obj.optDouble(k, 0.0)
                    if (v.isFinite()) artistWeights[k] = v.coerceIn(-3.0, 3.0)
                }
            }
            root.optJSONObject("tags")?.let { obj ->
                obj.keys().forEach { k ->
                    val v = obj.optDouble(k, 0.0)
                    if (v.isFinite()) tagWeights[k] = v.coerceIn(-2.0, 2.0)
                }
            }
            root.optJSONObject("recentShown")?.let { obj ->
                obj.keys().forEach { k ->
                    val ts = obj.optLong(k, 0L)
                    if (ts > 0L && now - ts <= RECENT_SHOWN_TTL_MS) recentShown[k] = ts
                }
            }
        } catch (_: Throwable) {
        }
    }

    private companion object {
        const val KEY_FEEDBACK = "taste_feedback.v1"
        const val DISLIKE_TTL_MS = 30L * 24 * 60 * 60 * 1000L
        const val RECENT_SHOWN_TTL_MS = 24L * 60 * 60 * 1000L
        const val MAX_DISLIKED = 200
        const val MAX_ARTISTS = 160
        const val MAX_TAGS = 48
        const val MAX_RECENT_SHOWN = 80
    }
}
