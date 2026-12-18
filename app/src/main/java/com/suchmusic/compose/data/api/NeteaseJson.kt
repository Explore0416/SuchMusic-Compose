package com.suchmusic.compose.data.api

import com.suchmusic.compose.data.model.PlaylistDetail
import com.suchmusic.compose.data.model.PlaylistSummary
import com.suchmusic.compose.data.model.SearchPage
import com.suchmusic.compose.data.model.Song
import org.json.JSONArray
import org.json.JSONObject

/**
 * 网易云 JSON 解析（纯函数，不碰网络，单测主战场）。
 */
object NeteaseJson {

    /** `POST /api/cloudsearch/pc`：带封面（`al.picUrl`）。 */
    fun parseCloudSearch(json: String, offset: Int, limit: Int): SearchPage {
        val root = requireOk(json)
        val result = root.optJSONObject("result") ?: return SearchPage(emptyList(), 0, offset, limit)
        val songs = result.optJSONArray("songs") ?: JSONArray()
        val items = buildList {
            for (index in 0 until songs.length()) {
                val item = songs.optJSONObject(index) ?: continue
                add(parseSearchSong(item, cloud = true) ?: continue)
            }
        }
        return SearchPage(
            items = items,
            total = result.optInt("songCount", items.size),
            offset = offset,
            limit = limit,
        )
    }

    /** `GET /api/search/get/web`：无封面（字段是 `artists` / `album`）。 */
    fun parseSearchWeb(json: String, offset: Int, limit: Int): SearchPage {
        val root = requireOk(json)
        val result = root.optJSONObject("result") ?: return SearchPage(emptyList(), 0, offset, limit)
        val songs = result.optJSONArray("songs") ?: JSONArray()
        val items = buildList {
            for (index in 0 until songs.length()) {
                val item = songs.optJSONObject(index) ?: continue
                add(parseSearchSong(item, cloud = false) ?: continue)
            }
        }
        return SearchPage(
            items = items,
            total = result.optInt("songCount", items.size),
            offset = offset,
            limit = limit,
        )
    }

    /** `GET /api/search/hot?type=1111` → `result.hots[].first`。 */
    fun parseHotSearch(json: String): List<String> {
        val root = requireOk(json)
        val hots = root.optJSONObject("result")?.optJSONArray("hots") ?: return emptyList()
        return buildList {
            for (index in 0 until hots.length()) {
                val item = hots.optJSONObject(index) ?: continue
                val keyword = item.optString("first").trim()
                if (keyword.isNotEmpty()) add(keyword)
            }
        }
    }

    /** `GET /api/toplist` → `list[]`（也可能是 `result.list[]`）。 */
    fun parseTopLists(json: String): List<PlaylistSummary> {
        val root = requireOk(json)
        val list = root.optJSONArray("list")
            ?: root.optJSONObject("result")?.optJSONArray("list")
            ?: return emptyList()
        return buildList {
            for (index in 0 until list.length()) {
                val item = list.optJSONObject(index) ?: continue
                val id = item.optString("id")
                if (id.isEmpty()) continue
                add(
                    PlaylistSummary(
                        id = id,
                        name = item.optString("name"),
                        coverUrl = normalizeUrl(item.optString("coverImgUrl")),
                        trackCount = item.optInt("trackCount", 0),
                        updateFrequency = item.optString("updateFrequency").takeIf { it.isNotBlank() },
                    ),
                )
            }
        }
    }

    /** `GET /api/playlist/detail?id=` → `result`（含 `tracks[]`）。 */
    fun parsePlaylistDetail(json: String): PlaylistDetail {
        val root = requireOk(json)
        val result = root.optJSONObject("result") ?: JSONObject()
        val tracks = result.optJSONArray("tracks") ?: JSONArray()
        val songs = buildList {
            for (index in 0 until tracks.length()) {
                val item = tracks.optJSONObject(index) ?: continue
                add(parseLegacySong(item) ?: continue)
            }
        }
        return PlaylistDetail(
            id = result.optString("id").ifEmpty { result.optString("playlistId") },
            name = result.optString("name"),
            coverUrl = normalizeUrl(result.optString("coverImgUrl")),
            tracks = songs,
        )
    }

    /** `POST /api/song/detail/` → 根 `songs[]`。 */
    fun parseSongDetails(json: String): List<Song> {
        val root = requireOk(json)
        val songs = root.optJSONArray("songs") ?: JSONArray()
        return buildList {
            for (index in 0 until songs.length()) {
                val item = songs.optJSONObject(index) ?: continue
                add(parseLegacySong(item) ?: continue)
            }
        }
    }

    /** `GET /api/song/lyric` → (`lrc.lyric`, `tlyric.lyric`)。 */
    fun parseLyrics(json: String): Pair<String, String?> {
        val root = requireOk(json)
        if (root.optBoolean("nolyric", false)) return "" to null
        val lrc = root.optJSONObject("lrc")?.optString("lyric").orEmpty()
        val tlyric = root.optJSONObject("tlyric")?.optString("lyric")?.takeIf { it.isNotBlank() }
        return lrc to tlyric
    }

    /** `http://` → `https://`；空白返回 null。 */
    fun normalizeUrl(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        return when {
            value.startsWith("http://") -> "https://" + value.removePrefix("http://")
            value.startsWith("https://") -> value
            else -> value
        }
    }

    // ── 内部解析 ──

    /** 统一校验 `code`：非 200 一律抛 [HttpException]。 */
    private fun requireOk(json: String): JSONObject {
        val root = JSONObject(json)
        val code = root.optInt("code", 200)
        if (code != 200) {
            throw HttpException(code, root.optString("message").ifEmpty { root.optString("msg") })
        }
        return root
    }

    /** cloudsearch 与 search/web 共用（字段名有 ar/al 与 artists/album 两套）。 */
    private fun parseSearchSong(item: JSONObject, cloud: Boolean): Song? {
        val id = item.optString("id").ifEmpty {
            if (item.has("id")) item.optLong("id").toString() else ""
        }
        if (id.isEmpty() || id == "0") return null
        val artists = item.optJSONArray("ar") ?: item.optJSONArray("artists")
        val album = item.optJSONObject("al") ?: item.optJSONObject("album")
        val duration = when {
            item.has("dt") -> item.optLong("dt", 0L)
            else -> item.optLong("duration", 0L)
        }
        return Song(
            id = id,
            name = item.optString("name"),
            artist = joinArtists(artists),
            album = album?.optString("name").orEmpty(),
            coverUrl = normalizeUrl(album?.optString("picUrl")),
            durationMs = duration,
            fee = if (item.has("fee")) item.optInt("fee") else null,
        )
    }

    /** playlist/detail 与 song/detail 的老字段（`artists` / `album` / `duration`）。 */
    private fun parseLegacySong(item: JSONObject): Song? {
        val id = item.optString("id").ifEmpty {
            if (item.has("id")) item.optLong("id").toString() else ""
        }
        if (id.isEmpty() || id == "0") return null
        val album = item.optJSONObject("album") ?: item.optJSONObject("al")
        val artists = item.optJSONArray("artists") ?: item.optJSONArray("ar")
        return Song(
            id = id,
            name = item.optString("name"),
            artist = joinArtists(artists),
            album = album?.optString("name").orEmpty(),
            coverUrl = normalizeUrl(album?.optString("picUrl")),
            durationMs = if (item.has("duration")) item.optLong("duration", 0L) else item.optLong("dt", 0L),
            fee = if (item.has("fee")) item.optInt("fee") else null,
        )
    }

    private fun joinArtists(artists: JSONArray?): String {
        if (artists == null || artists.length() == 0) return "未知歌手"
        val names = buildList {
            for (index in 0 until artists.length()) {
                val artist = artists.optJSONObject(index) ?: continue
                val name = artist.optString("name")
                if (name.isNotEmpty()) add(name)
            }
        }
        return names.joinToString(" / ").ifEmpty { "未知歌手" }
    }
}
