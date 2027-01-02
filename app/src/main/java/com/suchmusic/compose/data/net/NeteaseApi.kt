package com.suchmusic.compose.data.net

import com.suchmusic.compose.model.AlbumSummary
import com.suchmusic.compose.model.ArtistSummary
import com.suchmusic.compose.model.PlaylistDetail
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.SearchPage
import com.suchmusic.compose.model.Song
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * 网易云公开接口（免登录，支持 EAPI 加密与匿名游客会话）。
 *
 * 协议与端点对齐 GitHub 活跃维护的 NeteaseCloudMusicApiEnhanced / MFC-Creations（2026-12）：
 * - 搜索优先走 EAPI `/eapi/cloudsearch/pc`（附匿名 `MUSIC_A`），自动回退明文 `cloudsearch/pc` 与旧 `search/get/web`
 * - 新增实时搜索建议、默认搜索词、热搜详细榜、相似歌曲（协同过滤）、歌手热门 50 首、新版歌词 `lyric/v1`
 */
class NeteaseApi(private val http: HttpFetcher) {

    private val anonMutex = Mutex()
    private val deviceId: String = NeteaseCrypto.generateDeviceId()
    @Volatile
    private var anonCookieHeader: String? = null
    @Volatile
    private var anonAttempted: Boolean = false

    /** 懒注册匿名游客凭证（`MUSIC_A` + `NMTID`），显著降低 `-462` 风控与相似推荐空返。 */
    private suspend fun ensureAnonCookie(): String {
        anonCookieHeader?.let { return it }
        if (anonAttempted) return BASE_COOKIE
        return anonMutex.withLock {
            anonCookieHeader?.let { return@withLock it }
            if (anonAttempted) return@withLock BASE_COOKIE
            anonAttempted = true
            val resolved = runCatching {
                val payload = JSONObject().apply {
                    put("username", NeteaseCrypto.encodeAnonymousUsername(deviceId))
                    put("header", NeteaseCrypto.buildEapiHeaderJson(deviceId))
                    put("e_r", false)
                }
                val form = NeteaseCrypto.eapiParams("/api/register/anonimous", payload.toString())
                val resp = http.postFormWithCookies(
                    url = "$EAPI_HOST/eapi/register/anonimous",
                    form = form,
                    headers = NeteaseHeaders.default,
                )
                val cookies = NeteaseCrypto.extractSessionCookies(resp.setCookies)
                if (cookies.containsKey("MUSIC_A")) {
                    buildString {
                        cookies.forEach { (k, v) -> append(k).append('=').append(v).append("; ") }
                        append("os=pc; appver=3.1.17.204416")
                    }
                } else {
                    null
                }
            }.getOrNull()
            if (resolved != null) {
                anonCookieHeader = resolved
                resolved
            } else {
                BASE_COOKIE
            }
        }
    }

    private suspend fun eapiHeaders(useAnon: Boolean = true): Map<String, String> {
        val cookie = if (useAnon) ensureAnonCookie() else BASE_COOKIE
        return NeteaseHeaders.default + ("Cookie" to cookie)
    }

    /** 发送 EAPI 加密请求（返回明文 JSON，`e_r = false`）。 */
    private suspend fun postEapi(
        apiPath: String,
        payload: JSONObject,
        useAnon: Boolean = true,
    ): String {
        val wrapped = JSONObject(payload.toString()).apply {
            put("header", NeteaseCrypto.buildEapiHeaderJson(deviceId))
            put("e_r", false)
        }
        val eapiUrl = "$EAPI_HOST${apiPath.replaceFirst("/api/", "/eapi/")}"
        val form = NeteaseCrypto.eapiParams(apiPath, wrapped.toString())
        return http.postForm(eapiUrl, form, eapiHeaders(useAnon))
    }

    suspend fun search(keyword: String, offset: Int, limit: Int = 20): SearchPage {
        val key = keyword.trim()
        if (key.isEmpty()) return SearchPage(emptyList(), 0, offset, limit)

        // 1. 首选：EAPI 加密 cloudsearch/pc（抗风控最稳、自带完整封面与音质信息）
        val eapiResult = try {
            val payload = JSONObject().apply {
                put("s", key)
                put("type", "1")
                put("limit", limit.toString())
                put("offset", offset.toString())
                put("total", true)
            }
            val json = postEapi("/api/cloudsearch/pc", payload)
            NeteaseParser.parseCloudSearch(json, offset, limit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (eapiResult != null && (eapiResult.items.isNotEmpty() || eapiResult.total == 0)) {
            return eapiResult
        }

        // 2. 回退：明文 cloudsearch/pc → 旧版 search/get/web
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
        } catch (_: Exception) {
            val json = http.get(
                "$SEARCH_WEB?s=${urlEncode(key)}&type=1&limit=$limit&offset=$offset",
                NeteaseHeaders.default,
            )
            NeteaseParser.parseSearchWeb(json, offset, limit)
        }
    }

    /** 实时搜索联想词（优先 keyword 移动端接口，失败退 web 建议）。 */
    suspend fun searchSuggest(keyword: String): List<String> {
        val key = keyword.trim()
        if (key.isEmpty()) return emptyList()
        val primary = try {
            val json = http.postForm(
                url = SEARCH_SUGGEST_KEYWORD,
                form = mapOf("s" to key),
                headers = NeteaseHeaders.default,
            )
            NeteaseParser.parseSearchSuggest(json)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (primary.isNotEmpty()) return primary
        return try {
            val json = http.postForm(
                url = SEARCH_SUGGEST_WEB,
                form = mapOf("s" to key),
                headers = NeteaseHeaders.default,
            )
            NeteaseParser.parseSearchSuggestWeb(json)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** 默认搜索框推荐词（首页搜索入口提示）。 */
    suspend fun defaultSearchKeyword(): String? = try {
        val json = postEapi("/api/search/defaultkeyword/get", JSONObject())
        NeteaseParser.parseDefaultSearchKeyword(json)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    suspend fun hotSearches(): List<String> {
        val detail = try {
            val json = http.postForm(HOT_SEARCH_DETAIL, emptyMap(), NeteaseHeaders.default)
            NeteaseParser.parseHotSearchDetail(json)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (detail.isNotEmpty()) return detail
        return NeteaseParser.parseHotSearch(http.get("$HOT_SEARCH?type=1111", NeteaseHeaders.default))
    }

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

    /** 歌手热门 50 首（一次请求直达，大幅减少「猜你想听」网络往返）。 */
    suspend fun artistTopSongs(artistId: String): List<Song> {
        if (artistId.isBlank()) return emptyList()
        val json = http.postForm(ARTIST_TOP_SONG, mapOf("id" to artistId), NeteaseHeaders.default)
        return NeteaseParser.parseArtistTopSongs(json)
    }

    /** 协同过滤相似歌曲（听这首歌的人也爱听）。 */
    suspend fun similarSongs(songId: String, limit: Int = 10): List<Song> {
        val numericId = songId.toLongOrNull() ?: return emptyList()
        val payload = JSONObject().apply {
            put("songid", numericId)
            put("limit", limit)
            put("offset", 0)
        }
        val json = postEapi("/api/v1/discovery/simiSong", payload)
        return NeteaseParser.parseSimilarSongs(json)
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
        val json = http.get(
            "https://music.163.com/api/playlist/list?cat=${urlEncode(cat)}&order=hot&limit=$limit&offset=0",
            NeteaseHeaders.default,
        )
        return NeteaseParser.parsePlaylistList(json)
    }

    suspend fun lyrics(id: String): Pair<String, String?> {
        val v1 = try {
            val json = http.get("$LYRIC_V1_API?id=$id&lv=1&kv=1&tv=-1&yv=1", NeteaseHeaders.default)
            NeteaseParser.parseLyrics(json)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (v1 != null && v1.first.isNotBlank()) return v1
        val json = http.get("$LYRIC_API?id=$id&lv=1&kv=1&tv=-1", NeteaseHeaders.default)
        return NeteaseParser.parseLyrics(json)
    }

    /** 外链直链：可播放返回音频地址，不可播返回 null（302 到 /404）。 */
    suspend fun outerUrl(id: String): String? {
        val location = http.resolveRedirect("$OUTER_URL?id=$id.mp3", NeteaseHeaders.default)
        return NeteaseParser.normalizeUrl(location)?.takeIf { NeteaseParser.isPlayableUrl(it) }
    }

    /** 备用取链：优先 EAPI `song/enhance/player/url/v1`（带匿名会话），失败回退明文接口。 */
    suspend fun enhanceUrl(id: String): String? {
        val eapiUrl = try {
            val payload = JSONObject().apply {
                put("ids", "[$id]")
                put("level", "exhigh")
                put("encodeType", "mp3")
            }
            val json = postEapi("/api/song/enhance/player/url/v1", payload)
            extractPlayableEnhanceUrl(json)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (eapiUrl != null) return eapiUrl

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

    private fun extractPlayableEnhanceUrl(json: String): String? {
        val root = JSONObject(json)
        if (root.optInt("code", 200) != 200) return null
        val item = root.optJSONArray("data")?.optJSONObject(0) ?: return null
        // freeTrialInfo 非空表示试听片段，不当作完整直链
        if (!item.isNull("freeTrialInfo") && item.optJSONObject("freeTrialInfo") != null) return null
        val url = item.optString("url")
        return NeteaseParser.normalizeUrl(url)?.takeIf { NeteaseParser.isPlayableUrl(it) }
    }

    private fun urlEncode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")

    private companion object {
        const val EAPI_HOST = "https://interface.music.163.com"
        const val BASE_COOKIE = "os=pc; NMTID=1; appver=3.1.17.204416"
        const val CLOUD_SEARCH = "https://music.163.com/api/cloudsearch/pc"
        const val SEARCH_WEB = "https://music.163.com/api/search/get/web"
        const val SEARCH_SUGGEST_KEYWORD = "https://music.163.com/api/search/suggest/keyword"
        const val SEARCH_SUGGEST_WEB = "https://music.163.com/api/search/suggest/web"
        const val HOT_SEARCH_DETAIL = "https://music.163.com/api/hotsearchlist/get"
        const val HOT_SEARCH = "https://music.163.com/api/search/hot"
        const val CHART_LIST = "https://music.163.com/api/toplist"
        const val RECOMMEND_PLAYLIST = "https://music.163.com/api/personalized/playlist"
        const val NEW_SONGS = "https://music.163.com/api/personalized/newsong"
        const val PLAYLIST_DETAIL = "https://music.163.com/api/v6/playlist/detail"
        const val SONG_DETAIL = "https://music.163.com/api/song/detail/"
        const val ARTIST_TOP_SONG = "https://music.163.com/api/artist/top/song"
        const val LYRIC_V1_API = "https://interface3.music.163.com/api/song/lyric/v1"
        const val LYRIC_API = "https://music.163.com/api/song/lyric"
        const val OUTER_URL = "https://music.163.com/song/media/outer/url"
        const val ENHANCE_URL = "https://music.163.com/api/song/enhance/player/url/v1"
    }
}
