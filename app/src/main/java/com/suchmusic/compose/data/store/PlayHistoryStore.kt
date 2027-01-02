package com.suchmusic.compose.data.store

import com.suchmusic.compose.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** 单首歌的累计播放统计（只存本机）。 */
data class PlayStat(
    val song: Song,
    val count: Int = 0,
    val lastPlayedAt: Long = 0L,
    val hourCounts: List<Int> = List(24) { 0 },
    val completionSum: Double = 0.0,
    val completionCount: Int = 0,
    val skipCount: Int = 0,
) {
    val averageCompletion: Double
        get() = if (completionCount == 0) 0.5 else completionSum / completionCount.coerceAtLeast(1)

    /** 相对播放次数的完成率（0..1），用于衡量「真的爱听」而不是点开就切。 */
    val completionRate: Double
        get() = if (count == 0) 0.0 else (completionSum / count.toDouble()).coerceIn(0.0, 1.0)
}

data class PlayHistorySnapshot(
    val entries: List<PlayStat> = emptyList(),
)

/**
 * 播放历史画像：播放次数 / 时段分布 / 完成度 / 跳过。
 *
 * 这是「猜你想听」的本地特征来源，不上传；最多保留 300 首。
 */
class PlayHistoryStore(
    private val store: KeyValueStore,
    private val ioScope: kotlinx.coroutines.CoroutineScope? = null,
) {

    private val _state = MutableStateFlow(load())
    val state: StateFlow<PlayHistorySnapshot> = _state.asStateFlow()

    val snapshot: PlayHistorySnapshot get() = _state.value

    private val persistLock = Any()
    private var writeJob: kotlinx.coroutines.Job? = null

    fun recordStart(song: Song, hour: Int, now: Long = System.currentTimeMillis()) {
        val safeHour = hour.coerceIn(0, 23)
        val snapshot = _state.value
        val existing = snapshot.entries.firstOrNull { it.song.key == song.key }
        val updated = if (existing != null) {
            val hours = existing.hourCounts.toMutableList()
            hours[safeHour] = hours[safeHour] + 1
            existing.copy(
                song = song,
                count = existing.count + 1,
                lastPlayedAt = now,
                hourCounts = hours,
            )
        } else {
            PlayStat(
                song = song,
                count = 1,
                lastPlayedAt = now,
                hourCounts = List(24) { if (it == safeHour) 1 else 0 },
            )
        }
        val next = (listOf(updated) + snapshot.entries.filterNot { it.song.key == song.key })
            .sortedByDescending { it.lastPlayedAt }
            .take(MAX_ENTRIES)
        update(snapshot.copy(entries = next))
    }

    fun recordFinish(songKey: String, completion: Double) {
        val ratio = completion.coerceIn(0.0, 1.0)
        val snapshot = _state.value
        var changed = false
        val next = snapshot.entries.map { entry ->
            if (entry.song.key == songKey) {
                changed = true
                entry.copy(
                    completionSum = entry.completionSum + ratio,
                    completionCount = entry.completionCount + 1,
                    skipCount = entry.skipCount + if (ratio < SKIP_THRESHOLD) 1 else 0,
                )
            } else {
                entry
            }
        }
        if (changed) update(snapshot.copy(entries = next))
    }

    fun clear() = update(PlayHistorySnapshot())

    fun flush() {
        synchronized(persistLock) { writeJob?.cancel() }
        store.putString(KEY_HISTORY, encode(_state.value))
    }

    private fun update(snapshot: PlayHistorySnapshot) {
        _state.value = snapshot
        val scope = ioScope
        if (scope == null) {
            store.putString(KEY_HISTORY, encode(snapshot))
        } else {
            synchronized(persistLock) {
                writeJob?.cancel()
                writeJob = scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    kotlinx.coroutines.delay(300L)
                    store.putString(KEY_HISTORY, encode(_state.value))
                }
            }
        }
    }

    private fun load(): PlayHistorySnapshot {
        val raw = store.getString(KEY_HISTORY) ?: return PlayHistorySnapshot()
        return decode(raw)
    }

    companion object {
        const val SKIP_THRESHOLD = 0.35
        private const val KEY_HISTORY = "play_history.v1"
        private const val MAX_ENTRIES = 300

        fun encode(snapshot: PlayHistorySnapshot): String {
            val root = JSONObject()
            root.put("entries", JSONArray().apply {
                snapshot.entries.forEach { entry ->
                    put(
                        JSONObject().apply {
                            put("song", LibraryCodec.songsToJson(listOf(entry.song)).optJSONObject(0) ?: JSONObject())
                            put("count", entry.count)
                            put("lastPlayedAt", entry.lastPlayedAt)
                            put("hourCounts", JSONArray(entry.hourCounts))
                            put("completionSum", entry.completionSum)
                            put("completionCount", entry.completionCount)
                            put("skipCount", entry.skipCount)
                        },
                    )
                }
            })
            return root.toString()
        }

        fun decode(json: String): PlayHistorySnapshot {
            return try {
                val root = JSONObject(json)
                val entries = root.optJSONArray("entries")?.let { array ->
                    (0 until array.length()).mapNotNull { index ->
                        val obj = array.optJSONObject(index) ?: return@mapNotNull null
                        val song = obj.optJSONObject("song")?.let { LibraryCodec.songsFromJson(JSONArray().put(it)).firstOrNull() }
                            ?: return@mapNotNull null
                        val hoursArray = obj.optJSONArray("hourCounts")
                        val hours = List(24) { h -> hoursArray?.optInt(h, 0) ?: 0 }
                        PlayStat(
                            song = song,
                            count = obj.optInt("count", 0).coerceAtLeast(0),
                            lastPlayedAt = obj.optLong("lastPlayedAt", 0L),
                            hourCounts = hours,
                            completionSum = obj.optDouble("completionSum", 0.0).takeIf { it.isFinite() } ?: 0.0,
                            completionCount = obj.optInt("completionCount", 0).coerceAtLeast(0),
                            skipCount = obj.optInt("skipCount", 0).coerceAtLeast(0),
                        )
                    }
                }.orEmpty()
                PlayHistorySnapshot(entries.take(MAX_ENTRIES))
            } catch (e: Exception) {
                PlayHistorySnapshot()
            }
        }
    }
}
