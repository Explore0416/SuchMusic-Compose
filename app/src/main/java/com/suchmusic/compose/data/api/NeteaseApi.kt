package com.suchmusic.compose.data.api

import android.util.Log
import com.suchmusic.compose.data.model.PlaylistDetail
import com.suchmusic.compose.data.model.PlaylistSummary
import com.suchmusic.compose.data.model.SearchPage
import com.suchmusic.compose.data.model.Song
import java.net.URLEncoder
import kotlin.coroutines.cancellation.CancellationException
import org.json.JSONObject

/**
 * 网易云"免加密"网关端点封装。
 *
 * 全部请求都带 [NeteaseHeaders.default]（Referer + 桌面 UA + `Cookie: os=pc; NMTID=1`）。
 * 内部抛异常，由 Repository 统一转成 `Result`。
 */
class NeteaseApi(private val http: HttpFetcher) {

    /**
     * 搜索。首选 `/api/cloudsearch/pc`（带封面）；失败（含 -462 风控）回落
     * `/api/search/get/web`（无封面，由 Repository 回填）。
     */
    suspend fun search(keyword: String, offset: Int, limit: Int = 20): SearchPage {
        val key = keyword.trim()
        if (key.isEmpty()) return SearchPage(emptyList(), 0, offset, limit)
        try {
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
            return NeteaseJson.parseCloudSearch(json, offset, limit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "cloudsearch failed, fallback to search/get/web", e)
            val url = "$SEARCH_WEB?s=${encode(key)}&type=1&limit=$limit&offset=$offset"
            val json = http.get(url, NeteaseHeaders.default)
            return NeteaseJson.parseSearchWeb(json, offset, limit)
        }
    }

    suspend fun hotSearches(): List<String> {
        val json = http.get("$HOT_SEARCH?type=1111", NeteaseHeaders.default)
        return NeteaseJson.parseHotSearch(json)
    }

    suspend fun topLists(): List<PlaylistSummary> {
        val json = http.get(TOP_LIST, NeteaseHeaders.default)
        return NeteaseJson.parseTopLists(json)
    }

    suspend fun playlistDetail(id: String): PlaylistDetail {
        val json = http.get("$PLAYLIST_DETAIL?id=$id", NeteaseHeaders.default)
        return NeteaseJson.parsePlaylistDetail(json)
    }

    suspend fun songDetails(ids: List<String>): List<Song> {
        if (ids.isEmpty()) return emptyList()
        val idList = ids.joinToString(",")
        val c = ids.joinToString(",", prefix = "[", postfix = "]") { """{"id":$it}""" }
        val json = http.postForm(
            url = SONG_DETAIL,
            form = mapOf("ids" to "[$idList]", "c" to c),
            headers = NeteaseHeaders.default,
        )
        return NeteaseJson.parseSongDetails(json)
    }

    /** @return (lrc, tlyric?) */
    suspend fun lyricText(id: String): Pair<String, String?> {
        val json = http.get("$LYRIC?id=$id&lv=1&kv=1&tv=-1", NeteaseHeaders.default)
        return NeteaseJson.parseLyrics(json)
    }

    /** 取直链 A（首选）：`/song/media/outer/url` 的 302 Location。 */
    suspend fun outerUrl(id: String): String? {
        val location = http.resolveRedirect("$OUTER_URL?id=$id.mp3", NeteaseHeaders.default)
        return NeteaseJson.normalizeUrl(location)
    }

    /** 取直链 B：`/api/song/enhance/player/url/v1`（可能需要登录态）。 */
    suspend fun enhanceUrl(id: String): String? {
        val json = http.postForm(
            url = "$ENHANCE_URL?ids=[$id]&level=standard&encodeType=mp3",
            form = emptyMap(),
            headers = NeteaseHeaders.default,
        )
        val root = JSONObject(json)
        val code = root.optInt("code", 200)
        if (code != 200) throw HttpException(code, root.optString("message").ifEmpty { "enhance url failed" })
        val data = root.optJSONArray("data") ?: return null
        val first = data.optJSONObject(0) ?: return null
        val url = first.optString("url")
        return NeteaseJson.normalizeUrl(url)
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private companion object {
        const val TAG = "SuchMusic"
        const val CLOUD_SEARCH = "https://music.163.com/api/cloudsearch/pc"
        const val SEARCH_WEB = "https://music.163.com/api/search/get/web"
        const val HOT_SEARCH = "https://music.163.com/api/search/hot"
        const val TOP_LIST = "https://music.163.com/api/toplist"
        const val PLAYLIST_DETAIL = "https://music.163.com/api/playlist/detail"
        const val SONG_DETAIL = "https://music.163.com/api/song/detail/"
        const val LYRIC = "https://music.163.com/api/song/lyric"
        const val OUTER_URL = "https://music.163.com/song/media/outer/url"
        const val ENHANCE_URL = "https://music.163.com/api/song/enhance/player/url/v1"
    }
}
