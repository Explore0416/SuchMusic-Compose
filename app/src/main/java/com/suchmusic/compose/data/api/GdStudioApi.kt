package com.suchmusic.compose.data.api

import android.util.Log
import com.suchmusic.compose.data.model.Song
import java.net.URLEncoder
import kotlin.coroutines.cancellation.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * 取链 / 歌词 / 搜索的镜像兜底（music-api.gdstudio.xyz）。
 *
 * 本机沙箱 IP 会被网易云 -462 风控，这条兜底是取链链路能跑通的关键。
 */
class GdStudioApi(private val http: HttpFetcher) {

    suspend fun url(id: String): String? {
        val json = http.get("$BASE?types=url&id=$id&source=netease")
        val url = JSONObject(json).optString("url")
        return NeteaseJson.normalizeUrl(url)
    }

    suspend fun lyric(id: String): String? {
        val json = http.get("$BASE?types=lyric&id=$id&source=netease")
        val lyric = JSONObject(json).optString("lyric")
        return lyric.takeIf { it.isNotBlank() }
    }

    suspend fun search(keyword: String): List<Song> {
        val key = keyword.trim()
        if (key.isEmpty()) return emptyList()
        val json = http.get("$BASE?types=search&source=netease&name=${encode(key)}&count=20&pages=1")
        val array = JSONArray(json)
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id")
                if (id.isEmpty()) continue
                add(
                    Song(
                        id = id,
                        name = item.optString("name"),
                        artist = joinArtists(item.optJSONArray("artist")),
                        album = item.optString("album"),
                        coverUrl = null,
                        durationMs = parseDuration(item),
                        fee = null,
                    ),
                )
            }
        }
    }

    private fun joinArtists(artists: JSONArray?): String {
        if (artists == null || artists.length() == 0) return "未知歌手"
        val names = buildList {
            for (index in 0 until artists.length()) {
                val name = artists.optString(index)
                if (name.isNotEmpty()) add(name)
            }
        }
        return names.joinToString(" / ").ifEmpty { "未知歌手" }
    }

    /** 镜像返回的 duration 可能是秒或毫秒，统一到毫秒。 */
    private fun parseDuration(item: JSONObject): Long {
        val raw = item.optLong("duration", 0L)
        return when {
            raw <= 0L -> 0L
            raw < 10_000L -> raw * 1000L   // 秒
            else -> raw
        }
    }

    private fun encode(value: String): String = try {
        URLEncoder.encode(value, "UTF-8")
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Log.w(TAG, "encode failed", e)
        value
    }

    private companion object {
        const val TAG = "SuchMusic"
        const val BASE = "https://music-api.gdstudio.xyz/api.php"
    }
}
