package com.suchmusic.compose.data.net

import com.suchmusic.compose.model.AlbumSummary
import com.suchmusic.compose.model.ArtistSummary
import com.suchmusic.compose.model.PlaylistDetail
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.SearchPage
import com.suchmusic.compose.model.Song
import kotlin.coroutines.cancellation.CancellationException
import org.json.JSONObject

/**
 * 网易云公开接口（免登录）。
 *
 * 所有请求统一带 [NeteaseHeaders.default]；接口失败抛异常，由仓储层收敛为 Result。
 */
class NeteaseApi(private val http: HttpFetcher) {

    suspend fun search(keyword: String, offset: Int, limit: Int = 20): SearchPage {
        val key = keyword.trim()
        if (key.isEmpty()) return SearchPage(emptyList(), 0, offset, limit)
        return try {
            val json = http.postForm(
                url = CLOUD_SEARCH,
                form = mapOf(
                    "s" to key,
                    "type" to "1",
                    "limit" to limit.toString(),
                    "offset" to offset.toString(),
                ),
                headers = NeteaseHeaders.default,
            )
            NeteaseParser.parseCloudSearch(json, offset, limit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 429 / -462 时退到旧搜索端点（无封面，仓储层再回填）
            val json = http.get("$SEARCH_WEB?s=${urlEncode(key)}&type=1&limit=$limit&offset=$offset", NeteaseHeaders.default)
            NeteaseParser.parseSearchWeb(json, offset, limit)
        }
    }

    suspend fun hotSearches(): List<String> =
        NeteaseParser.parseHotSearch(http.get("$HOT_SEARCH?type=1111", NeteaseHeaders.default))

    suspend fun charts(): List<PlaylistSummary> =
        NeteaseParser.parseCharts(http.get(CHART_LIST, NeteaseHeaders.default))

    suspend fun recommendPlaylists(limit: Int): List<PlaylistSummary> =
        NeteaseParser.parseRecommendPlaylists(http.get("$RECOMMEND_PLAYLIST?limit=$limit", NeteaseHeaders.default))

    suspend fun newSongs(): List<Song> =
        NeteaseParser.parseNewSongs(http.get(NEW_SONGS, NeteaseHeaders.default))

    suspend fun playlistDetail(id: String): PlaylistDetail {
        val json = http.get("$PLAYLIST_DETAIL?id=$id&n=200", NeteaseHeaders.default)
        return NeteaseParser.parsePlaylistDetail(json, fallbackId = id)
    }

    suspend fun songDetails(ids: List<String>): List<Song> {
        if (ids.isEmpty()) return emptyList()
        val form = mapOf(
            "ids" to ids.joinToString(",", "[", "]"),
            "c" to ids.joinToString(",", "[", "]") { """{"id":$it}""" },
        )
        val json = http.postForm(SONG_DETAIL, form, NeteaseHeaders.default)
        return NeteaseParser.parseSongDetails(json)
    }

    suspend fun searchArtists(keyword: String, limit: Int = 3): List<ArtistSummary> {
        val key = keyword.trim()
        if (key.isEmpty()) return emptyList()
        val json = http.get("$SEARCH_WEB?s=${urlEncode(key)}&type=100&limit=$limit&offset=0", NeteaseHeaders.default)
        return NeteaseParser.parseArtists(json)
    }

    suspend fun artistAlbums(artistId: String, limit: Int = 10): List<AlbumSummary> {
        val json = http.get("https://music.163.com/api/artist/albums/$artistId?limit=$limit&offset=0", NeteaseHeaders.default)
        return NeteaseParser.parseArtistAlbums(json)
    }

    suspend fun albumSongs(albumId: String): List<Song> {
        val json = http.get("https://music.163.com/api/v1/album/$albumId", NeteaseHeaders.default)
        return NeteaseParser.parseAlbumSongs(json)
    }

    suspend fun playlistList(cat: String, limit: Int = 4): List<PlaylistSummary> {
        val json = http.get("https://music.163.com/api/playlist/list?cat=${urlEncode(cat)}&order=hot&limit=$limit&offset=0", NeteaseHeaders.default)
        return NeteaseParser.parsePlaylistList(json)
    }

    suspend fun lyrics(id: String): Pair<String, String?> {
        val json = http.get("$LYRIC_API?id=$id&lv=1&kv=1&tv=-1", NeteaseHeaders.default)
        return NeteaseParser.parseLyrics(json)
    }

    /** 外链直链：可播放返回音频地址，不可播返回 null（302 到 /404）。 */
    suspend fun outerUrl(id: String): String? {
        val location = http.resolveRedirect("$OUTER_URL?id=$id.mp3", NeteaseHeaders.default)
        return NeteaseParser.normalizeUrl(location)?.takeIf { NeteaseParser.isPlayableUrl(it) }
    }

    /** 备用取链：`enhance/player/url`（可能受登录/风控限制）。 */
    suspend fun enhanceUrl(id: String): String? {
        val json = http.postForm(
            url = "$ENHANCE_URL?ids=%5B$id%5D&level=standard&encodeType=mp3",
            form = emptyMap(),
            headers = NeteaseHeaders.default,
        )
        val root = JSONObject(json)
        val code = root.optInt("code", 200)
        if (code != 200) throw HttpException(code, root.optString("message").ifEmpty { "取播放地址被拒绝（$code）" })
        val url = root.optJSONArray("data")?.optJSONObject(0)?.optString("url")
        return NeteaseParser.normalizeUrl(url)?.takeIf { NeteaseParser.isPlayableUrl(it) }
    }

    private fun urlEncode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")

    private companion object {
        const val CLOUD_SEARCH = "https://music.163.com/api/cloudsearch/pc"
        const val SEARCH_WEB = "https://music.163.com/api/search/get/web"
        const val HOT_SEARCH = "https://music.163.com/api/search/hot"
        const val CHART_LIST = "https://music.163.com/api/toplist"
        const val RECOMMEND_PLAYLIST = "https://music.163.com/api/personalized/playlist"
        const val NEW_SONGS = "https://music.163.com/api/personalized/newsong"
        const val PLAYLIST_DETAIL = "https://music.163.com/api/v6/playlist/detail"
        const val SONG_DETAIL = "https://music.163.com/api/song/detail/"
        const val LYRIC_API = "https://music.163.com/api/song/lyric"
        const val OUTER_URL = "https://music.163.com/song/media/outer/url"
        const val ENHANCE_URL = "https://music.163.com/api/song/enhance/player/url/v1"
    }
}
