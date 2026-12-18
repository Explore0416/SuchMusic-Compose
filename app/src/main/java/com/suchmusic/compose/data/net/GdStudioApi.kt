package com.suchmusic.compose.data.net

import com.suchmusic.compose.model.Song
import java.net.URLEncoder
import org.json.JSONObject

/**
 * [HttpFetcher] 之外的镜像兜底（music-api.gdstudio.xyz）。
 *
 * 仅在主接口取链 / 搜索失败时兜底，结果同样收敛为 null / 空列表，不抛异常。
 */
class GdStudioApi(private val http: HttpFetcher) {

    suspend fun url(id: String): String? = runCatching {
        val json = http.get("$BASE?types=url&id=$id&source=netease")
        NeteaseParser.normalizeUrl(JSONObject(json).optString("url"))?.takeIf { NeteaseParser.isPlayableUrl(it) }
    }.getOrNull()

    suspend fun lyric(id: String): String? = runCatching {
        val json = http.get("$BASE?types=lyric&id=$id&source=netease")
        JSONObject(json).optString("lyric").takeIf { it.isNotBlank() }
    }.getOrNull()

    suspend fun search(keyword: String): List<Song> = runCatching {
        val key = keyword.trim()
        if (key.isEmpty()) return@runCatching emptyList()
        val json = http.get("$BASE?types=search&source=netease&name=${URLEncoder.encode(key, "UTF-8")}&count=20&pages=1")
        NeteaseParser.parseMirrorSearch(json)
    }.getOrDefault(emptyList())

    private companion object {
        const val BASE = "https://music-api.gdstudio.xyz/api.php"
    }
}
