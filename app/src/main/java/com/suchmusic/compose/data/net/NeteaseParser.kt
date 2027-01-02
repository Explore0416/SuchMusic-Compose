package com.suchmusic.compose.data.net

import com.suchmusic.compose.model.AlbumSummary
import com.suchmusic.compose.model.ArtistSummary
import com.suchmusic.compose.model.PlaylistDetail
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.SearchPage
import com.suchmusic.compose.model.Song
import org.json.JSONArray
import org.json.JSONObject

/**
 * 网易云 JSON → 领域模型的纯函数集合（不碰网络，是单测主战场）。
 */
object NeteaseParser {

    fun parseCloudSearch(json: String, offset: Int, limit: Int): SearchPage {
        val result = requireOk(json).optJSONObject("result") ?: return SearchPage(emptyList(), 0, offset, limit)
        val array = result.optJSONArray("songs") ?: JSONArray()
        val items = (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { parseSongObject(it, fallbackCover = null) }
        }
        return SearchPage(items, result.optInt("songCount", items.size), offset, limit)
    }

    fun parseSearchWeb(json: String, offset: Int, limit: Int): SearchPage {
        val result = requireOk(json).optJSONObject("result") ?: return SearchPage(emptyList(), 0, offset, limit)
        val array = result.optJSONArray("songs") ?: JSONArray()
        val items = (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { parseSongObject(it, fallbackCover = null) }
        }
        return SearchPage(items, result.optInt("songCount", items.size), offset, limit)
    }

    fun parseHotSearch(json: String): List<String> {
        val hots = requireOk(json).optJSONObject("result")?.optJSONArray("hots") ?: return emptyList()
        return (0 until hots.length()).mapNotNull { index ->
            hots.optJSONObject(index)?.optString("first")?.trim()?.takeIf { it.isNotEmpty() }
        }.distinct()
    }

    /** 热搜详细榜 `POST /api/hotsearchlist/get` → `data[].searchWord`。 */
    fun parseHotSearchDetail(json: String): List<String> {
        val data = requireOk(json).optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).mapNotNull { index ->
            data.optJSONObject(index)?.optString("searchWord")?.trim()?.takeIf { it.isNotEmpty() }
        }.distinct()
    }

    /** 移动端搜索建议 `POST /api/search/suggest/keyword` → `result.allMatch[].keyword`。 */
    fun parseSearchSuggest(json: String): List<String> {
        val matches = requireOk(json).optJSONObject("result")?.optJSONArray("allMatch") ?: return emptyList()
        return (0 until matches.length()).mapNotNull { index ->
            matches.optJSONObject(index)?.optString("keyword")?.trim()?.takeIf { it.isNotEmpty() }
        }.distinct()
    }

    /** 网页搜索建议兜底 `POST /api/search/suggest/web` → `result.songs / artists / albums`。 */
    fun parseSearchSuggestWeb(json: String): List<String> {
        val result = requireOk(json).optJSONObject("result") ?: return emptyList()
        val out = LinkedHashSet<String>()
        result.optJSONArray("songs")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                val artist = joinNames(obj.optJSONArray("artists"))
                if (name.isNotEmpty()) {
                    out += if (artist.isNotEmpty()) "$name $artist" else name
                }
            }
        }
        result.optJSONArray("artists")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.optString("name")?.trim()?.takeIf { it.isNotEmpty() }?.let { out += it }
            }
        }
        result.optJSONArray("albums")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.optString("name")?.trim()?.takeIf { it.isNotEmpty() }?.let { out += it }
            }
        }
        return out.take(10)
    }

    /** 默认搜索推荐词 `/eapi/search/defaultkeyword/get` → `data.realkeyword`。 */
    fun parseDefaultSearchKeyword(json: String): String? {
        val data = requireOk(json).optJSONObject("data") ?: return null
        return data.optString("realkeyword").trim().takeIf { it.isNotEmpty() && it != "null" }
            ?: data.optString("showKeyword").trim().takeIf { it.isNotEmpty() && it != "null" }
    }

    /** 相似歌曲 `/eapi/v1/discovery/simiSong` → `songs[]`。 */
    fun parseSimilarSongs(json: String): List<Song> {
        val songs = requireOk(json).optJSONArray("songs") ?: return emptyList()
        return (0 until songs.length()).mapNotNull { index ->
            songs.optJSONObject(index)?.let { parseSongObject(it, fallbackCover = null) }
        }
    }

    /** 歌手热门 50 首 `/api/artist/top/song` → `songs[]`。 */
    fun parseArtistTopSongs(json: String): List<Song> {
        val songs = requireOk(json).optJSONArray("songs") ?: return emptyList()
        return (0 until songs.length()).mapNotNull { index ->
            songs.optJSONObject(index)?.let { parseSongObject(it, fallbackCover = null) }
        }
    }

    fun parseCharts(json: String): List<PlaylistSummary> {
        val root = requireOk(json)
        val list = root.optJSONArray("list") ?: return emptyList()
        return (0 until list.length()).mapNotNull { index ->
            val item = list.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id")
            if (id.isEmpty()) return@mapNotNull null
            PlaylistSummary(
                id = id,
                name = item.optString("name"),
                coverUrl = normalizeUrl(item.optString("coverImgUrl")),
                trackCount = item.optInt("trackCount", 0),
                playCount = item.optLong("playCount", 0L),
                updateFrequency = item.optString("updateFrequency").takeIf { it.isNotBlank() && it != "null" },
                description = item.optString("description").takeIf { it.isNotBlank() },
                isChart = true,
            )
        }
    }

    fun parseRecommendPlaylists(json: String): List<PlaylistSummary> {
        val result = requireOk(json).optJSONArray("result") ?: return emptyList()
        return (0 until result.length()).mapNotNull { index ->
            val item = result.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id")
            if (id.isEmpty()) return@mapNotNull null
            PlaylistSummary(
                id = id,
                name = item.optString("name"),
                coverUrl = normalizeUrl(item.optString("picUrl")),
                trackCount = item.optInt("trackCount", 0),
                playCount = item.optDouble("playCount", 0.0).toLong(),
                description = item.optString("copywriter").takeIf { it.isNotBlank() },
            )
        }
    }

    fun parseNewSongs(json: String): List<Song> {
        val result = requireOk(json).optJSONArray("result") ?: return emptyList()
        return (0 until result.length()).mapNotNull { index ->
            val item = result.optJSONObject(index) ?: return@mapNotNull null
            val song = item.optJSONObject("song") ?: return@mapNotNull null
            parseSongObject(song, fallbackCover = item.optString("picUrl"))
        }
    }

    fun parsePlaylistDetail(json: String, fallbackId: String = ""): PlaylistDetail {
        val playlist = requireOk(json).optJSONObject("playlist") ?: return PlaylistDetail(fallbackId, "", null)
        val tracks = playlist.optJSONArray("tracks") ?: JSONArray()
        val songs = (0 until tracks.length()).mapNotNull { index ->
            tracks.optJSONObject(index)?.let { parseSongObject(it, fallbackCover = null) }
        }
        return PlaylistDetail(
            id = playlist.optString("id").ifEmpty { fallbackId },
            name = playlist.optString("name"),
            coverUrl = normalizeUrl(playlist.optString("coverImgUrl")),
            description = playlist.optString("description").takeIf { it.isNotBlank() && it != "null" },
            playCount = playlist.optLong("playCount", 0L),
            updateFrequency = playlist.optString("updateFrequency").takeIf { it.isNotBlank() && it != "null" },
            tags = playgroundStringList(playlist.optJSONArray("tags")),
            tracks = songs,
        )
    }

    /** 歌手搜索 `GET /api/search/get/web?type=100` → `result.artists[]`。 */
    fun parseArtists(json: String): List<ArtistSummary> {
        val root = requireOk(json)
        val array = root.optJSONObject("result")?.optJSONArray("artists") ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id")
            val name = item.optString("name").trim()
            if (id.isEmpty() || name.isEmpty()) return@mapNotNull null
            ArtistSummary(id = id, name = name, avatarUrl = normalizeUrl(item.optString("picUrl")))
        }
    }

    /** 歌手专辑列表 `GET /api/artist/albums/{id}` → `hotAlbums[]`。 */
    fun parseArtistAlbums(json: String): List<AlbumSummary> {
        val root = requireOk(json)
        val array = root.optJSONArray("hotAlbums") ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id")
            if (id.isEmpty()) return@mapNotNull null
            AlbumSummary(
                id = id,
                name = item.optString("name"),
                size = item.optInt("size", 0),
                coverUrl = normalizeUrl(item.optString("picUrl")),
            )
        }
    }

    /** 专辑曲目 `GET /api/v1/album/{id}` → 根 `songs[]`。 */
    fun parseAlbumSongs(json: String): List<Song> {
        val root = requireOk(json)
        val songs = root.optJSONArray("songs") ?: return emptyList()
        return (0 until songs.length()).mapNotNull { index ->
            songs.optJSONObject(index)?.let { parseSongObject(it, fallbackCover = null) }
        }
    }

    /** 分类歌单列表 `GET /api/playlist/list?cat=` → `playlists[]`。 */
    fun parsePlaylistList(json: String): List<PlaylistSummary> {
        val root = requireOk(json)
        val array = root.optJSONArray("playlists") ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id")
            if (id.isEmpty()) return@mapNotNull null
            PlaylistSummary(
                id = id,
                name = item.optString("name"),
                coverUrl = normalizeUrl(item.optString("coverImgUrl")),
                trackCount = item.optInt("trackCount", 0),
                playCount = item.optLong("subscribedCount", 0L),
                description = item.optString("description").takeIf { it.isNotBlank() && it != "null" },
            )
        }
    }

    private fun playgroundStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            array.optString(index).trim().takeIf { it.isNotEmpty() && it != "null" }
        }
    }

    fun parseSongDetails(json: String): List<Song> {
        val songs = requireOk(json).optJSONArray("songs") ?: return emptyList()
        return (0 until songs.length()).mapNotNull { index ->
            songs.optJSONObject(index)?.let { parseSongObject(it, fallbackCover = null) }
        }
    }

    /** 返回 (原文 LRC, 翻译 LRC?)。 */
    fun parseLyrics(json: String): Pair<String, String?> {
        val root = requireOk(json)
        if (root.optBoolean("nolyric", false)) return "" to null
        val lrc = root.optJSONObject("lrc")?.optString("lyric").orEmpty()
        val tlyric = root.optJSONObject("tlyric")?.optString("lyric")?.takeIf { it.isNotBlank() }
        return lrc to tlyric
    }

    /** 镜像搜索（music-api.gdstudio.xyz）：`[{id,name,artist[],album,duration}]`。 */
    fun parseMirrorSearch(json: String): List<Song> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id")
            if (id.isEmpty()) return@mapNotNull null
            val durationRaw = item.optLong("duration", 0L)
            Song(
                id = id,
                name = item.optString("name"),
                artist = joinNames(item.optJSONArray("artist")).ifEmpty { "未知歌手" },
                album = item.optString("album"),
                durationMs = if (durationRaw in 1..9999) durationRaw * 1000L else durationRaw,
            )
        }
    }

    fun normalizeUrl(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value == "null") return null
        return when {
            value.startsWith("http://") -> "https://" + value.removePrefix("http://")
            value.startsWith("https://") || value.startsWith("content://") -> value
            else -> value
        }
    }

    /** 外链取不到时会 302 到 `/404`，这类地址不能交给播放器。 */
    fun isPlayableUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (!url.startsWith("https://") && !url.startsWith("http://")) return false
        return !url.contains("/404")
    }

    // ── 内部解析 ──

    private fun requireOk(json: String): JSONObject {
        val root = JSONObject(json)
        val code = root.optInt("code", 200)
        if (code != 200) {
            throw HttpException(code, root.optString("message").ifEmpty { root.optString("msg") }.ifEmpty { "接口返回异常（$code）" })
        }
        return root
    }

    /** cloudsearch / search-web / playlist-v6 / new-song / song-detail 的歌曲对象字段兼容。 */
    private fun parseSongObject(item: JSONObject, fallbackCover: String?): Song? {
        val id = item.optString("id")
        if (id.isEmpty() || id == "0") return null
        val name = item.optString("name")
        if (name.isEmpty()) return null
        val artists = item.optJSONArray("ar") ?: item.optJSONArray("artists")
        val album = item.optJSONObject("al") ?: item.optJSONObject("album")
        val duration = when {
            item.has("dt") && !item.isNull("dt") -> item.optLong("dt", 0L)
            else -> item.optLong("duration", 0L)
        }
        val cover = album?.optString("picUrl")?.takeIf { it.isNotBlank() } ?: fallbackCover
        return Song(
            id = id,
            name = name,
            artist = joinNames(artists).ifEmpty { "未知歌手" },
            album = album?.optString("name").orEmpty(),
            coverUrl = normalizeUrl(cover),
            durationMs = duration,
            fee = if (item.has("fee") && !item.isNull("fee")) item.optInt("fee") else null,
        )
    }

    /** 兼容两种形态：`[{"name":"周杰伦"}]` 与镜像返回的 `["周杰伦"]`。 */
    private fun joinNames(array: JSONArray?): String {
        if (array == null || array.length() == 0) return ""
        val names = (0 until array.length()).mapNotNull { index ->
            when (val item = array.opt(index)) {
                is String -> item.takeIf { it.isNotBlank() }
                is JSONObject -> item.optString("name").takeIf { it.isNotBlank() }
                else -> null
            }
        }
        return names.joinToString(" / ")
    }
}
