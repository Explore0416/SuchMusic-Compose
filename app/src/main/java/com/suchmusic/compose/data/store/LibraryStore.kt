package com.suchmusic.compose.data.store

import com.suchmusic.compose.model.PlayMode
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.model.Source
import com.suchmusic.compose.model.UserPlaylist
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

/** 退出前保存的播放现场：下次启动恢复队列但不自动播放。 */
data class SavedQueue(
    val songs: List<Song>,
    val index: Int,
    val positionMs: Long,
    val mode: PlayMode,
)

data class LibrarySnapshot(
    val liked: List<Song> = emptyList(),
    val recent: List<Song> = emptyList(),
    val playlists: List<UserPlaylist> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val savedQueue: SavedQueue? = null,
)

/**
 * 本地音乐库：我喜欢 / 最近播放 / 自建歌单 / 搜索历史 / 上次播放现场。
 *
 * 性能优化：
 * - `savedQueue` 拆到独立 key（`queue.v1`），每 5 秒同步进度时不再重编全部收藏与歌单
 * - 注入 [ioScope] 时合并防抖并在 IO 线程异步落盘，主线程零 JSON 序列化卡顿；单测不传时保持同步落盘
 */
class LibraryStore(
    private val store: KeyValueStore,
    private val ioScope: CoroutineScope? = null,
) {

    private val _state = MutableStateFlow(load())
    val state: StateFlow<LibrarySnapshot> = _state.asStateFlow()

    val snapshot: LibrarySnapshot get() = _state.value

    private val persistLock = Any()
    private var libraryWriteJob: Job? = null
    private var queueWriteJob: Job? = null

    fun isLiked(songKey: String): Boolean = _state.value.liked.any { it.key == songKey }

    /** @return 操作后是否处于「已喜欢」 */
    fun toggleLike(song: Song): Boolean {
        val liked = _state.value.liked
        val exists = liked.any { it.key == song.key }
        val next = if (exists) liked.filterNot { it.key == song.key } else listOf(song) + liked
        updateLibrary { it.copy(liked = next) }
        return !exists
    }

    fun addRecent(song: Song) {
        val next = (listOf(song) + _state.value.recent.filterNot { it.key == song.key }).take(MAX_RECENT)
        if (next.map { it.key } == _state.value.recent.map { it.key }) return
        updateLibrary { it.copy(recent = next) }
    }

    fun clearRecent() = updateLibrary { it.copy(recent = emptyList()) }

    fun addSearchHistory(keyword: String) {
        val key = keyword.trim()
        if (key.isEmpty()) return
        val next = (listOf(key) + _state.value.searchHistory.filterNot { it == key }).take(MAX_SEARCH_HISTORY)
        updateLibrary { it.copy(searchHistory = next) }
    }

    fun removeSearchHistory(keyword: String) =
        updateLibrary { it.copy(searchHistory = it.searchHistory.filterNot { k -> k == keyword }) }

    fun clearSearchHistory() = updateLibrary { it.copy(searchHistory = emptyList()) }

    /** @return 新歌单 id */
    fun createPlaylist(name: String): String {
        val clean = name.trim().ifEmpty { "新建歌单" }
        val playlist = UserPlaylist(
            id = "pl-${java.util.UUID.randomUUID()}",
            name = clean,
            createdAt = System.currentTimeMillis(),
        )
        updateLibrary { it.copy(playlists = it.playlists + playlist) }
        return playlist.id
    }

    fun renamePlaylist(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        updateLibrary { snapshot ->
            snapshot.copy(playlists = snapshot.playlists.map { if (it.id == id) it.copy(name = clean) else it })
        }
    }

    fun deletePlaylist(id: String) =
        updateLibrary { snapshot -> snapshot.copy(playlists = snapshot.playlists.filterNot { it.id == id }) }

    /** @return true 表示新增成功；false 表示歌单不存在或歌曲已在其中 */
    fun addToPlaylist(playlistId: String, song: Song): Boolean {
        var added = false
        updateLibrary { snapshot ->
            val next = snapshot.playlists.map { playlist ->
                if (playlist.id == playlistId && playlist.songs.none { it.key == song.key }) {
                    added = true
                    playlist.copy(songs = playlist.songs + song)
                } else {
                    playlist
                }
            }
            if (added) snapshot.copy(playlists = next) else snapshot
        }
        return added
    }

    fun removeFromPlaylist(playlistId: String, songKey: String) {
        updateLibrary { snapshot ->
            snapshot.copy(
                playlists = snapshot.playlists.map { playlist ->
                    if (playlist.id == playlistId) {
                        playlist.copy(songs = playlist.songs.filterNot { it.key == songKey })
                    } else {
                        playlist
                    }
                },
            )
        }
    }

    fun saveQueue(songs: List<Song>, index: Int, positionMs: Long, mode: PlayMode) {
        val saved = if (songs.isEmpty()) null else SavedQueue(songs, index, positionMs, mode)
        if (saved == _state.value.savedQueue) return
        val next = _state.value.copy(savedQueue = saved)
        _state.value = next
        scheduleQueueWrite(saved)
    }

    /** 立即同步落盘（退到后台 / 进程回收时调用）。 */
    fun flush() {
        val snap = _state.value
        synchronized(persistLock) {
            libraryWriteJob?.cancel()
            queueWriteJob?.cancel()
        }
        store.putString(KEY_LIBRARY, LibraryCodec.encodeLibraryOnly(snap))
        writeQueueNow(snap.savedQueue)
    }

    private fun updateLibrary(transform: (LibrarySnapshot) -> LibrarySnapshot) {
        val next = transform(_state.value)
        if (next == _state.value) return
        _state.value = next
        val scope = ioScope
        if (scope == null) {
            store.putString(KEY_LIBRARY, LibraryCodec.encodeLibraryOnly(next))
        } else {
            synchronized(persistLock) {
                libraryWriteJob?.cancel()
                libraryWriteJob = scope.launch(Dispatchers.IO) {
                    delay(WRITE_DEBOUNCE_MS)
                    store.putString(KEY_LIBRARY, LibraryCodec.encodeLibraryOnly(_state.value))
                }
            }
        }
    }

    private fun scheduleQueueWrite(saved: SavedQueue?) {
        val scope = ioScope
        if (scope == null) {
            writeQueueNow(saved)
        } else {
            synchronized(persistLock) {
                queueWriteJob?.cancel()
                queueWriteJob = scope.launch(Dispatchers.IO) {
                    delay(QUEUE_DEBOUNCE_MS)
                    writeQueueNow(_state.value.savedQueue)
                }
            }
        }
    }

    private fun writeQueueNow(saved: SavedQueue?) {
        if (saved == null) {
            store.remove(KEY_QUEUE)
        } else {
            store.putString(KEY_QUEUE, LibraryCodec.encodeQueue(saved))
        }
    }

    private fun load(): LibrarySnapshot {
        val base = store.getString(KEY_LIBRARY)?.let { LibraryCodec.decode(it) } ?: LibrarySnapshot()
        val splitQueue = store.getString(KEY_QUEUE)?.let { LibraryCodec.decodeQueue(it) }
        return if (splitQueue != null) base.copy(savedQueue = splitQueue) else base
    }

    private companion object {
        const val KEY_LIBRARY = "library.v1"
        const val KEY_QUEUE = "queue.v1"
        const val MAX_RECENT = 100
        const val MAX_SEARCH_HISTORY = 12
        const val WRITE_DEBOUNCE_MS = 180L
        const val QUEUE_DEBOUNCE_MS = 350L
    }
}

/** 音乐库 JSON 编解码（纯函数，坏数据一律降级为空字段）。 */
object LibraryCodec {

    fun encode(snapshot: LibrarySnapshot): String {
        val root = buildLibraryJson(snapshot)
        snapshot.savedQueue?.let { queue ->
            root.put("queue", queueToJson(queue))
        }
        return root.toString()
    }

    /** 仅编码收藏 / 历史 / 歌单（不含独立存储的播放队列）。 */
    fun encodeLibraryOnly(snapshot: LibrarySnapshot): String = buildLibraryJson(snapshot).toString()

    fun encodeQueue(queue: SavedQueue): String = queueToJson(queue).toString()

    fun decodeQueue(json: String): SavedQueue? = runCatching {
        parseQueueObject(JSONObject(json))
    }.getOrNull()

    private fun buildLibraryJson(snapshot: LibrarySnapshot): JSONObject = JSONObject().apply {
        put("liked", songsToJson(snapshot.liked))
        put("recent", songsToJson(snapshot.recent))
        put("searchHistory", JSONArray(snapshot.searchHistory))
        put("playlists", JSONArray().apply {
            snapshot.playlists.forEach { playlist ->
                put(
                    JSONObject().apply {
                        put("id", playlist.id)
                        put("name", playlist.name)
                        put("createdAt", playlist.createdAt)
                        put("songs", songsToJson(playlist.songs))
                    },
                )
            }
        })
    }

    private fun queueToJson(queue: SavedQueue): JSONObject = JSONObject().apply {
        put("songs", songsToJson(queue.songs))
        put("index", queue.index)
        put("positionMs", queue.positionMs)
        put("mode", queue.mode.name)
    }

    private fun parseQueueObject(obj: JSONObject): SavedQueue? {
        val songs = songsFromJson(obj.optJSONArray("songs"))
        if (songs.isEmpty()) return null
        return SavedQueue(
            songs = songs,
            index = obj.optInt("index", 0).coerceIn(0, songs.lastIndex),
            positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
            mode = runCatching { PlayMode.valueOf(obj.optString("mode")) }.getOrDefault(PlayMode.RepeatAll),
        )
    }

    fun decode(json: String): LibrarySnapshot {
        return try {
            val root = JSONObject(json)
            val playlists = root.optJSONArray("playlists")?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    val obj = array.optJSONObject(index) ?: return@mapNotNull null
                    UserPlaylist(
                        id = obj.optString("id"),
                        name = obj.optString("name"),
                        songs = songsFromJson(obj.optJSONArray("songs")),
                        createdAt = obj.optLong("createdAt", 0L),
                    )
                }.filter { it.id.isNotEmpty() }
            }.orEmpty()

            val savedQueue = root.optJSONObject("queue")?.let(::parseQueueObject)

            LibrarySnapshot(
                liked = songsFromJson(root.optJSONArray("liked")),
                recent = songsFromJson(root.optJSONArray("recent")),
                playlists = playlists,
                searchHistory = root.optJSONArray("searchHistory")?.let { array ->
                    (0 until array.length()).mapNotNull { array.optString(it).takeIf { s -> s.isNotBlank() } }
                }.orEmpty(),
                savedQueue = savedQueue,
            )
        } catch (e: Exception) {
            LibrarySnapshot()
        }
    }

    fun songsToJson(songs: List<Song>): JSONArray = JSONArray().apply {
        songs.forEach { song ->
            put(
                JSONObject().apply {
                    put("id", song.id)
                    put("name", song.name)
                    put("artist", song.artist)
                    put("album", song.album)
                    song.coverUrl?.let { put("coverUrl", it) }
                    put("durationMs", song.durationMs)
                    song.fee?.let { put("fee", it) }
                    put("source", song.source.id)
                    song.localUri?.let { put("localUri", it) }
                    song.hash?.let { put("hash", it) }
                    song.albumId?.let { put("albumId", it) }
                    song.albumAudioId?.let { put("albumAudioId", it) }
                },
            )
        }
    }

    fun songsFromJson(array: JSONArray?): List<Song> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val id = obj.optString("id")
            val name = obj.optString("name")
            if (id.isEmpty() || name.isEmpty()) return@mapNotNull null
            Song(
                id = id,
                name = name,
                artist = obj.optString("artist").ifEmpty { "未知歌手" },
                album = obj.optString("album"),
                coverUrl = obj.optString("coverUrl").takeIf { it.isNotBlank() && it != "null" },
                durationMs = obj.optLong("durationMs", 0L),
                fee = if (obj.has("fee")) obj.optInt("fee") else null,
                source = Source.fromId(obj.optString("source")),
                localUri = obj.optString("localUri").takeIf { it.isNotBlank() && it != "null" },
                hash = obj.optString("hash").takeIf { it.isNotBlank() && it != "null" },
                albumId = obj.optString("albumId").takeIf { it.isNotBlank() && it != "null" },
                albumAudioId = obj.optString("albumAudioId").takeIf { it.isNotBlank() && it != "null" },
            )
        }
    }
}
