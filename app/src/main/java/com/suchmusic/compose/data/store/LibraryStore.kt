package com.suchmusic.compose.data.store

import com.suchmusic.compose.model.PlayMode
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.model.Source
import com.suchmusic.compose.model.UserPlaylist
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
 * 全部状态在一个 StateFlow 里，任何修改同步写回 JSON（数据量很小，整体覆盖写最简单）。
 */
class LibraryStore(private val store: KeyValueStore) {

    private val _state = MutableStateFlow(load())
    val state: StateFlow<LibrarySnapshot> = _state.asStateFlow()

    val snapshot: LibrarySnapshot get() = _state.value

    fun isLiked(songKey: String): Boolean = _state.value.liked.any { it.key == songKey }

    /** @return 操作后是否处于「已喜欢」 */
    fun toggleLike(song: Song): Boolean {
        val liked = _state.value.liked
        val exists = liked.any { it.key == song.key }
        val next = if (exists) liked.filterNot { it.key == song.key } else listOf(song) + liked
        update { it.copy(liked = next) }
        return !exists
    }

    fun addRecent(song: Song) {
        val next = (listOf(song) + _state.value.recent.filterNot { it.key == song.key }).take(MAX_RECENT)
        if (next.map { it.key } == _state.value.recent.map { it.key }) return
        update { it.copy(recent = next) }
    }

    fun clearRecent() = update { it.copy(recent = emptyList()) }

    fun addSearchHistory(keyword: String) {
        val key = keyword.trim()
        if (key.isEmpty()) return
        val next = (listOf(key) + _state.value.searchHistory.filterNot { it == key }).take(MAX_SEARCH_HISTORY)
        update { it.copy(searchHistory = next) }
    }

    fun removeSearchHistory(keyword: String) =
        update { it.copy(searchHistory = it.searchHistory.filterNot { k -> k == keyword }) }

    fun clearSearchHistory() = update { it.copy(searchHistory = emptyList()) }

    /** @return 新歌单 id */
    fun createPlaylist(name: String): String {
        val clean = name.trim().ifEmpty { "新建歌单" }
        val playlist = UserPlaylist(
            id = "pl-${java.util.UUID.randomUUID()}",
            name = clean,
            createdAt = System.currentTimeMillis(),
        )
        update { it.copy(playlists = it.playlists + playlist) }
        return playlist.id
    }

    fun renamePlaylist(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        update { snapshot ->
            snapshot.copy(playlists = snapshot.playlists.map { if (it.id == id) it.copy(name = clean) else it })
        }
    }

    fun deletePlaylist(id: String) =
        update { snapshot -> snapshot.copy(playlists = snapshot.playlists.filterNot { it.id == id }) }

    /** @return true 表示新增成功；false 表示歌单不存在或歌曲已在其中 */
    fun addToPlaylist(playlistId: String, song: Song): Boolean {
        var added = false
        update { snapshot ->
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
        update { snapshot ->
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
        update { it.copy(savedQueue = saved) }
    }

    private fun update(transform: (LibrarySnapshot) -> LibrarySnapshot) {
        val next = transform(_state.value)
        _state.value = next
        store.putString(KEY_LIBRARY, LibraryCodec.encode(next))
    }

    private fun load(): LibrarySnapshot =
        store.getString(KEY_LIBRARY)?.let { LibraryCodec.decode(it) } ?: LibrarySnapshot()

    private companion object {
        const val KEY_LIBRARY = "library.v1"
        const val MAX_RECENT = 100
        const val MAX_SEARCH_HISTORY = 12
    }
}

/** 音乐库 JSON 编解码（纯函数，坏数据一律降级为空字段）。 */
object LibraryCodec {

    fun encode(snapshot: LibrarySnapshot): String {
        val root = JSONObject()
        root.put("liked", songsToJson(snapshot.liked))
        root.put("recent", songsToJson(snapshot.recent))
        root.put("searchHistory", JSONArray(snapshot.searchHistory))
        root.put("playlists", JSONArray().apply {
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
        snapshot.savedQueue?.let { queue ->
            root.put(
                "queue",
                JSONObject().apply {
                    put("songs", songsToJson(queue.songs))
                    put("index", queue.index)
                    put("positionMs", queue.positionMs)
                    put("mode", queue.mode.name)
                },
            )
        }
        return root.toString()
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

            val savedQueue = root.optJSONObject("queue")?.let { obj ->
                val songs = songsFromJson(obj.optJSONArray("songs"))
                if (songs.isEmpty()) {
                    null
                } else {
                    SavedQueue(
                        songs = songs,
                        index = obj.optInt("index", 0).coerceIn(0, songs.lastIndex),
                        positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                        mode = runCatching { PlayMode.valueOf(obj.optString("mode")) }.getOrDefault(PlayMode.RepeatAll),
                    )
                }
            }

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
