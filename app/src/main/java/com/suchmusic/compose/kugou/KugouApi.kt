package com.suchmusic.compose.kugou

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.Song
import org.json.JSONArray
import org.json.JSONObject

data class KugouQrSession(
    val key: String,
    val imageDataUri: String,
    val expiresAtMs: Long,
)

data class KugouQrPoll(
    val status: Int,
    val token: String? = null,
    val userId: String? = null,
)

data class KugouUrlResult(
    val url: String?,
    val isPreview: Boolean,
)

/**
 * 单个酷狗平台（概念版 / 标准版）的接口客户端。
 *
 * 参数与签名对齐 GitHub 上仍在维护的 `MakcRe/KuGouMusicApi`（2026-12 版），
 * 并对实测差异做了修正（设备注册走可用的 v2 接口 + 真实 uuid；识别 60 秒试听片段）。
 */
class KugouApi(
    val platform: KugouPlatform,
    private val device: KugouDeviceManager,
    private val credentials: KugouCredentials,
    private val transport: KugouTransport = UrlKugouTransport(),
) {

    // ── 公共参数与请求辅助 ─────────────────────────────────

    private fun baseParams(
        clienttime: Long = System.currentTimeMillis() / 1000L,
        dfid: String,
    ): MutableMap<String, Any?> {
        val account = credentials.account(platform)
        val map = mutableMapOf<String, Any?>(
            "dfid" to dfid,
            "mid" to device.mid,
            "uuid" to "-",
            "appid" to KugouConfig.appidOf(platform),
            "clientver" to KugouConfig.clientverOf(platform),
            "clienttime" to clienttime,
        )
        if (account.isLoggedIn) {
            account.token?.let { map["token"] = it }
            account.userId?.let { map["userid"] = it }
        }
        return map
    }

    private suspend fun dfidForRequest(): String =
        device.ensureDfid(platform) ?: device.dfidOrNull(platform) ?: "-"

    private fun androidHeaders(
        router: String? = null,
        extra: Map<String, String> = emptyMap(),
    ): Map<String, String> = buildMap {
        put("User-Agent", KugouConfig.ANDROID_UA)
        putAll(KugouConfig.ANDROID_COMMON_HEADERS)
        if (router != null) put("x-router", router)
        putAll(extra)
    }

    private suspend fun getSigned(
        urlBase: String,
        params: MutableMap<String, Any?>,
        saltPlatform: KugouPlatform = platform,
        headers: Map<String, String> = androidHeaders(),
        webSign: Boolean = false,
    ): String {
        params["signature"] = if (webSign) KugouSign.webSignature(params)
        else KugouSign.androidSignature(params, saltPlatform)
        val url = UrlKugouTransport.buildUrl(urlBase, params)
        val resp = transport.execute("GET", url, headers, null, null)
        if (resp.code !in 200..299) throw IllegalStateException("HTTP ${resp.code}")
        return String(resp.body, Charsets.UTF_8)
    }

    private suspend fun postSignedJson(
        urlBase: String,
        params: MutableMap<String, Any?>,
        bodyObj: Any?,
        headers: Map<String, String>,
        router: String? = null,
    ): String {
        val bodyStr = when (bodyObj) {
            null -> ""
            is String -> bodyObj
            is JSONObject -> bodyObj.toString()
            else -> JSONObject(bodyObj as Map<*, *>).toString()
        }
        params["signature"] = KugouSign.androidSignature(params, platform, body = bodyStr)
        val url = UrlKugouTransport.buildUrl(urlBase, params)
        val resp = transport.execute(
            method = "POST",
            url = url,
            headers = headers + ("Content-Type" to "application/json;charset=utf-8"),
            body = bodyStr.toByteArray(Charsets.UTF_8),
            contentType = "application/json;charset=utf-8",
        )
        if (resp.code !in 200..299) throw IllegalStateException("HTTP ${resp.code}")
        return String(resp.body, Charsets.UTF_8)
    }

    // ── 搜索 ───────────────────────────────────────────────

    suspend fun search(keyword: String, limit: Int = 20, page: Int = 1): List<Song> {
        val kw = keyword.trim()
        if (kw.isEmpty()) return emptyList()
        return searchInternal(kw, limit, page)
    }

    private suspend fun searchInternal(kw: String, limit: Int, page: Int): List<Song> {
        val songs = ArrayList<Song>()
        // 1. 主路径：gateway AndroidFilter（对齐 MakcRe search.js）
        runCatching {
            val dfid = dfidForRequest()
            val params = baseParams(dfid = dfid)
            params.putAll(
                mapOf<String, Any?>(
                    "keyword" to kw,
                    "page" to page,
                    "pagesize" to limit,
                    "platform" to "AndroidFilter",
                    "iscorrection" to 1,
                    "privilegefilter" to 0,
                    "area_code" to 1,
                    "dopicfull" to 1,
                ),
            )
            if (platform == KugouPlatform.Lite) params["clientver"] = 201
            val raw = getSigned(
                "${KugouConfig.GATEWAY}/v2/search/song",
                params,
                headers = androidHeaders("complexsearch.kugou.com"),
            )
            songs += KugouParser.parseSearch(raw, platform)
        }

        // 2. 兜底：complexsearch WebFilter + Web 盐（旧版主路径，仍可用）
        if (songs.isEmpty()) {
            runCatching {
                val params = mutableMapOf<String, Any?>(
                    "appid" to KugouConfig.appidOf(platform),
                    "srcappid" to KugouConfig.SRC_APPID,
                    "clientver" to if (platform == KugouPlatform.Lite) "201" else KugouConfig.clientverOf(platform),
                    "clienttime" to System.currentTimeMillis(),
                    "dfid" to dfidForRequest(),
                    "mid" to device.mid,
                    "uuid" to device.mid,
                    "keyword" to kw,
                    "page" to page,
                    "pagesize" to limit,
                    "bitrate" to 0,
                    "isfuzzy" to 0,
                    "inputtype" to 0,
                    "platform" to "WebFilter",
                    "userid" to 0,
                    "iscorrection" to 1,
                    "privilege_filter" to 0,
                    "filter" to 10,
                    "token" to "",
                )
                val raw = getSigned(
                    "https://complexsearch.kugou.com/v2/search/song",
                    params,
                    headers = mapOf("User-Agent" to KugouConfig.WEB_UA, "x-router" to "complexsearch.kugou.com"),
                    webSign = true,
                )
                songs += KugouParser.parseSearch(raw, platform)
            }
        }

        // 3. 免签名 mobilecdn 兜底
        if (songs.isEmpty()) {
            runCatching {
                val url = UrlKugouTransport.buildUrl(
                    "https://mobilecdn.kugou.com/api/v3/search/song",
                    mapOf("format" to "json", "keyword" to kw, "page" to page, "pagesize" to limit, "showtype" to 1),
                )
                val resp = transport.execute("GET", url, mapOf("User-Agent" to KugouConfig.WEB_UA), null, null)
                if (resp.code in 200..299) {
                    songs += KugouParser.parseSearch(String(resp.body, Charsets.UTF_8), platform)
                }
            }
        }
        return songs.distinctBy { it.key }
    }

    suspend fun searchSuggest(keyword: String): List<String> {
        val kw = keyword.trim()
        if (kw.isEmpty()) return emptyList()
        return runCatching {
            val url = UrlKugouTransport.buildUrl(
                "https://searchtip.kugou.com/getSearchTip",
                mapOf("MusicTipCount" to 10, "keyword" to kw, "KugouTipCount" to 3, "fmt" to "json"),
            )
            val resp = transport.execute("GET", url, mapOf("User-Agent" to KugouConfig.WEB_UA), null, null)
            if (resp.code !in 200..299) emptyList() else KugouParser.parseSuggest(String(resp.body, Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    /** 酷狗热门搜索词（`mobilecdn.kugou.com/api/v3/search/hot`，失败返回空由上层兜底）。 */
    suspend fun hotSearches(count: Int = 15): List<String> = runCatching {
        val url = UrlKugouTransport.buildUrl(
            "https://mobilecdn.kugou.com/api/v3/search/hot",
            mapOf("format" to "json", "plat" to 0, "count" to count),
        )
        val resp = transport.execute("GET", url, mapOf("User-Agent" to KugouConfig.WEB_UA), null, null)
        if (resp.code !in 200..299) emptyList() else KugouParser.parseHotSearches(String(resp.body, Charsets.UTF_8), count)
    }.getOrDefault(emptyList())

    // ── 播放地址 ───────────────────────────────────────────

    /**
     * 取播放直链：
     * 1. `IsFreePart=0` 取完整版（非 VIP 歌曲直接命中 `/yp/full/`）；
     * 2. 拿不到再试 `IsFreePart=1`（部分免费歌同样给完整版）；
     * 3. 只拿到 `/p_` 片段则标记为试听，交给上层决定回退网易云。
     */
    suspend fun songUrl(song: Song): KugouUrlResult {
        val rawHash = song.hash ?: song.id.takeIf { it.length == 32 }
        if (rawHash.isNullOrBlank()) return KugouUrlResult(null, false)
        val hash = rawHash.lowercase()
        val dfid = device.ensureDfid(platform) ?: return KugouUrlResult(null, false)

        val full = requestSongUrl(song, hash, dfid, isFreePart = false)
        if (full?.url != null && !full.isPreview) return full

        val freePart = runCatching { requestSongUrl(song, hash, dfid, isFreePart = true) }.getOrNull()
        if (freePart?.url != null && !freePart.isPreview) return freePart

        return freePart ?: full ?: KugouUrlResult(null, false)
    }

    private suspend fun requestSongUrl(
        song: Song,
        hash: String,
        dfid: String,
        isFreePart: Boolean,
    ): KugouUrlResult? {
        val account = credentials.account(platform)
        val userId = account.userId ?: "0"
        val clienttime = System.currentTimeMillis() / 1000L
        val albumId = song.albumId?.toLongOrNull() ?: 0L
        val albumAudioId = song.albumAudioId?.toLongOrNull() ?: 0L

        val params = linkedMapOf<String, Any?>(
            "album_id" to albumId,
            "area_code" to 1,
            "hash" to hash,
            "ssa_flag" to "is_fromtrack",
            "version" to 11430,
            "page_id" to KugouConfig.playPageIdOf(platform),
            "quality" to 128,
            "album_audio_id" to albumAudioId,
            "behavior" to "play",
            "pid" to KugouConfig.playPidOf(platform),
            "cmd" to 26,
            "pidversion" to 3001,
            "IsFreePart" to if (isFreePart) 1 else 0,
            "ppage_id" to KugouConfig.playPpageIdOf(platform),
            "cdnBackup" to 1,
            "module" to "",
            "clientver" to 11430,
            "dfid" to dfid,
            "mid" to device.mid,
            "uuid" to "-",
            "appid" to KugouConfig.appidOf(platform),
            "clienttime" to clienttime,
        )
        if (account.isLoggedIn) {
            params["token"] = account.token
            params["userid"] = userId
        }
        params["key"] = KugouSign.playKey(hash, device.mid, userId, platform)
        params["signature"] = KugouSign.androidSignature(params, platform)

        val url = UrlKugouTransport.buildUrl("${KugouConfig.GATEWAY}/v5/url", params)
        val headers = androidHeaders(router = "trackercdn.kugou.com")
        val resp = transport.execute("GET", url, headers, null, null)
        if (resp.code !in 200..299) return null
        val parsed = KugouParser.extractPlayUrl(String(resp.body, Charsets.UTF_8))
        return KugouUrlResult(parsed.url, parsed.isPreview)
    }

    // ── 歌词 ───────────────────────────────────────────────

    suspend fun lyricText(song: Song): String? {
        val hash = song.hash?.lowercase() ?: return null
        return runCatching { lyricViaLyricsHost(song, hash) }.getOrNull()
            ?: runCatching { lyricViaKrcs(hash) }.getOrNull()
    }

    private suspend fun lyricViaLyricsHost(song: Song, hash: String): String? {
        val params = mutableMapOf<String, Any?>(
            "album_audio_id" to (song.albumAudioId?.toLongOrNull() ?: 0L),
            "appid" to KugouConfig.appidOf(platform),
            "clientver" to KugouConfig.clientverOf(platform),
            "duration" to song.durationMs,
            "hash" to hash,
            "keyword" to song.name,
            "lrctxt" to 1,
            "man" to "no",
        )
        val raw = getSigned(
            "https://lyrics.kugou.com/v1/search",
            params,
            headers = mapOf("User-Agent" to KugouConfig.ANDROID_UA),
        )
        val root = KugouParser.toJsonObject(raw) ?: return null
        val candidates = root.optJSONArray("candidates") ?: root.optJSONObject("data")?.optJSONArray("candidates")
        val first = candidates?.optJSONObject(0) ?: return null
        val id = first.optString("id")
        val accessKey = first.optString("accesskey")
        if (id.isEmpty() || accessKey.isEmpty()) return null
        return downloadLrc(id, accessKey, sign = true)
    }

    private suspend fun lyricViaKrcs(hash: String): String? {
        val url = UrlKugouTransport.buildUrl(
            "https://krcs.kugou.com/search",
            mapOf("ver" to 1, "man" to "yes", "client" to "mobi", "hash" to hash),
        )
        val resp = transport.execute("GET", url, mapOf("User-Agent" to KugouConfig.WEB_UA), null, null)
        if (resp.code !in 200..299) return null
        val root = KugouParser.toJsonObject(String(resp.body, Charsets.UTF_8)) ?: return null
        val first = root.optJSONArray("candidates")?.optJSONObject(0) ?: return null
        val id = first.optString("id")
        val accessKey = first.optString("accesskey")
        if (id.isEmpty() || accessKey.isEmpty()) return null
        return downloadLrc(id, accessKey, sign = false)
    }

    private suspend fun downloadLrc(id: String, accessKey: String, sign: Boolean): String? {
        val params = mutableMapOf<String, Any?>(
            "ver" to 1,
            "client" to "pc",
            "id" to id,
            "accesskey" to accessKey,
            "fmt" to "lrc",
            "charset" to "utf8",
        )
        val raw = if (sign) {
            getSigned("https://lyrics.kugou.com/download", params, headers = mapOf("User-Agent" to KugouConfig.WEB_UA))
        } else {
            val u = UrlKugouTransport.buildUrl("https://lyrics.kugou.com/download", params)
            val r = transport.execute("GET", u, mapOf("User-Agent" to KugouConfig.WEB_UA), null, null)
            String(r.body, Charsets.UTF_8)
        }
        val root = KugouParser.toJsonObject(raw) ?: return null
        val status = root.optInt("status", 200)
        if (status != 200 && status != 1) return null
        val content = root.optString("content")
        if (content.isNullOrEmpty()) return null
        return runCatching { String(java.util.Base64.getDecoder().decode(content), Charsets.UTF_8) }.getOrNull()
    }

    // ── 榜单 / 推荐 / 歌单 ─────────────────────────────────

    suspend fun topRanks(): List<PlaylistSummary> {
        val dfid = dfidForRequest()
        val params = baseParams(dfid = dfid).apply {
            put("plat", 2)
            put("withsong", 1)
            put("parentid", 0)
        }
        val raw = getSigned("${KugouConfig.GATEWAY}/ocean/v6/rank/list", params)
        return KugouParser.parseRanks(raw, platform)
    }

    suspend fun rankSongs(rankId: String, limit: Int = 50): List<Song> {
        if (rankId.startsWith("collection_")) {
            return playlistSongs(rankId, limit)
        }
        val rid = rankId.toIntOrNull() ?: return emptyList()
        val dfid = dfidForRequest()
        val params = baseParams(dfid = dfid)
        val body = JSONObject()
            .put("show_portrait_mv", 1)
            .put("show_type_total", 1)
            .put("filter_original_remarks", 1)
            .put("area_code", 1)
            .put("pagesize", limit)
            .put("rank_cid", 0)
            .put("type", 1)
            .put("page", 1)
            .put("rank_id", rid)
            .toString()
        val raw = postSignedJson(
            "${KugouConfig.GATEWAY}/openapi/kmr/v2/rank/audio",
            params,
            body,
            headers = androidHeaders(extra = mapOf("kg-tid" to "369")),
        )
        return KugouParser.parseRankSongs(raw, platform)
    }

    suspend fun topPlaylists(limit: Int = 30): List<PlaylistSummary> {
        val dfid = dfidForRequest()
        val clienttimeMs = System.currentTimeMillis()
        val clienttimeSec = clienttimeMs / 1000L
        val params = baseParams(clienttime = clienttimeSec, dfid = dfid)
        val special = JSONObject()
            .put("withtag", 1)
            .put("withsong", 1)
            .put("sort", 1)
            .put("ugc", 1)
            .put("is_selected", 0)
            .put("withrecommend", 1)
            .put("area_code", 1)
            .put("categoryid", 0)
        val body = JSONObject()
            .put("appid", KugouConfig.appidOf(platform))
            .put("mid", device.mid)
            .put("clientver", KugouConfig.clientverOf(platform))
            .put("platform", "android")
            .put("clienttime", clienttimeSec.toString())
            .put("userid", credentials.account(platform).userId ?: 0)
            .put("module_id", 1)
            .put("page", 1)
            .put("pagesize", limit)
            .put("key", KugouSign.paramsKey(clienttimeSec, platform))
            .put("special_recommend", special)
            .put("req_multi", 1)
            .put("retrun_min", 5)
            .put("return_special_falg", 1)
            .toString()
        val raw = postSignedJson(
            "${KugouConfig.GATEWAY}/v2/special_recommend",
            params,
            body,
            headers = androidHeaders("specialrec.service.kugou.com"),
        )
        return KugouParser.parseTopPlaylists(raw, platform).take(limit)
    }

    suspend fun playlistSongs(gcid: String, limit: Int = 100): List<Song> {
        if (!gcid.startsWith("collection_")) return emptyList()
        val dfid = dfidForRequest()
        val params = baseParams(dfid = dfid).apply {
            put("area_code", 1)
            put("begin_idx", 0)
            put("plat", 1)
            put("type", 1)
            put("mode", 1)
            put("personal_switch", 1)
            put("extend_fields", "abtags,hot_cmt,popularization")
            put("pagesize", limit)
            put("global_collection_id", gcid)
        }
        val raw = getSigned("${KugouConfig.GATEWAY}/pubsongs/v2/get_other_list_file_nofilt", params)
        return KugouParser.parsePlaylistSongs(raw, platform)
    }

    suspend fun playlistInfo(gcid: String): PlaylistSummary? {
        if (!gcid.startsWith("collection_")) return null
        val dfid = dfidForRequest()
        val params = baseParams(dfid = dfid)
        val dataArr = JSONArray().put(JSONObject().put("global_collection_id", gcid))
        val body = JSONObject()
            .put("data", dataArr)
            .put("userid", credentials.account(platform).userId ?: "0")
            .put("token", credentials.account(platform).token ?: "")
            .toString()
        val raw = postSignedJson(
            "${KugouConfig.GATEWAY}/v3/get_list_info",
            params,
            body,
            headers = androidHeaders("pubsongs.kugou.com"),
        )
        return KugouParser.parsePlaylistInfo(raw, platform, gcid)
    }

    suspend fun userPlaylists(limit: Int = 100): List<PlaylistSummary> {
        val account = credentials.account(platform)
        if (!account.isLoggedIn) return emptyList()
        val userId = account.userId ?: return emptyList()
        val token = account.token ?: return emptyList()
        val dfid = dfidForRequest()
        val params = baseParams(dfid = dfid).apply {
            put("plat", 1)
            put("token", token)
            put("userid", userId)
        }
        val body = JSONObject()
            .put("userid", userId)
            .put("token", token)
            .put("total_ver", 979)
            .put("type", 2)
            .put("page", 1)
            .put("pagesize", limit)
            .toString()
        val raw = postSignedJson(
            "${KugouConfig.GATEWAY}/v7/get_all_list",
            params,
            body,
            headers = androidHeaders("cloudlist.service.kugou.com"),
        )
        return KugouParser.parseUserPlaylists(raw, platform)
    }

    suspend fun dailyRecommend(): List<Song> {
        val dfid = dfidForRequest()
        val params = baseParams(dfid = dfid).apply { put("platform", "ios") }
        val raw = postSignedJson(
            "${KugouConfig.GATEWAY}/everyday_song_recommend",
            params,
            bodyObj = null,
            headers = androidHeaders("everydayrec.service.kugou.com"),
        )
        return KugouParser.parseDailySongs(raw, platform, "data", "song_list")
    }

    suspend fun personalFm(): List<Song> {
        val account = credentials.account(platform)
        if (!account.isLoggedIn) return emptyList()
        val userId = account.userId ?: return emptyList()
        val token = account.token ?: return emptyList()
        val dfid = dfidForRequest()
        val clienttimeMs = System.currentTimeMillis()
        val params = baseParams(clienttime = clienttimeMs / 1000L, dfid = dfid)
        val body = JSONObject()
            .put("appid", KugouConfig.appidOf(platform))
            .put("clienttime", clienttimeMs)
            .put("mid", device.mid)
            .put("action", "play")
            .put("recommend_source_locked", 0)
            .put("song_pool_id", 0)
            .put("callerid", 0)
            .put("m_type", 1)
            .put("platform", "ios")
            .put("area_code", 1)
            .put("remain_songcnt", 0)
            .put("clientver", KugouConfig.clientverOf(platform))
            .put("is_overplay", 0)
            .put("mode", "normal")
            .put("fakem", "ca981cfc583a4c37f28d2d49000013c16a0a")
            .put("key", KugouSign.paramsKey(clienttimeMs, platform))
            .put("userid", userId)
            .put("kguid", userId)
            .put("token", token)
            .toString()
        val raw = postSignedJson(
            "${KugouConfig.GATEWAY}/v2/personal_recommend",
            params,
            body,
            headers = androidHeaders("persnfm.service.kugou.com") + mapOf("dfid" to dfid, "mid" to device.mid),
        )
        return KugouParser.parseDailySongs(raw, platform, "data")
    }

    // ── 扫码登录 ───────────────────────────────────────────

    suspend fun createQr(): KugouQrSession? {
        val dfid = device.dfidOrNull(platform) ?: "-"
        val clienttime = System.currentTimeMillis()
        val params = mutableMapOf<String, Any?>(
            "appid" to KugouConfig.appidOf(platform),
            "srcappid" to KugouConfig.SRC_APPID,
            "clientver" to KugouConfig.clientverOf(platform),
            "clienttime" to clienttime,
            "mid" to device.mid,
            "uuid" to device.mid,
            "dfid" to dfid,
            "type" to 1,
            "plat" to 4,
            "qrcode_txt" to KugouConfig.qrTxtOf(platform),
        )
        return runCatching {
            val raw = getSigned(
                "${KugouConfig.LOGIN_HOST}/v2/qrcode",
                params,
                headers = mapOf(
                    "User-Agent" to KugouConfig.WEB_UA,
                    "Referer" to "https://www.kugou.com/",
                    "Origin" to "https://www.kugou.com/",
                ),
                webSign = true,
            )
            val d = KugouParser.toJsonObject(raw)?.optJSONObject("data") ?: return null
            val key = d.optString("qrcode").trim()
            if (key.isEmpty()) return null
            KugouQrSession(
                key = key,
                imageDataUri = d.optString("qrcode_img"),
                expiresAtMs = System.currentTimeMillis() + 120_000L,
            )
        }.getOrNull()
    }

    suspend fun pollQr(key: String): KugouQrPoll? {
        val dfid = device.dfidOrNull(platform) ?: "-"
        val params = mutableMapOf<String, Any?>(
            "plat" to 4,
            "appid" to KugouConfig.appidOf(platform),
            "srcappid" to KugouConfig.SRC_APPID,
            "qrcode" to key,
            "clientver" to KugouConfig.clientverOf(platform),
            "clienttime" to System.currentTimeMillis(),
            "mid" to device.mid,
            "uuid" to device.mid,
            "dfid" to dfid,
        )
        return runCatching {
            val raw = getSigned(
                "${KugouConfig.LOGIN_HOST}/v2/get_userinfo_qrcode",
                params,
                headers = mapOf(
                    "User-Agent" to KugouConfig.WEB_UA,
                    "Referer" to "https://www.kugou.com/",
                    "Origin" to "https://www.kugou.com/",
                ),
                webSign = true,
            )
            val d = KugouParser.toJsonObject(raw)?.optJSONObject("data") ?: return KugouQrPoll(1)
            val status = d.optInt("status", 1)
            KugouQrPoll(
                status = status,
                token = d.optString("token").takeIf { it.isNotBlank() && it != "null" },
                userId = d.opt("userid")?.toString()?.takeIf { it.isNotBlank() && it != "null" },
            )
        }.getOrNull()
    }

    // ── 概念版每日领 VIP ───────────────────────────────────

    suspend fun claimDailyVip(): String {
        if (!credentials.hasCredentials(platform)) return "请先扫码登录"
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
        val dfid = dfidForRequest()
        val params = baseParams(dfid = dfid).apply {
            put("source_id", 90139)
            put("receive_day", today)
        }
        return runCatching {
            params["signature"] = KugouSign.androidSignature(params, platform)
            val url = UrlKugouTransport.buildUrl("${KugouConfig.GATEWAY}/youth/v1/recharge/receive_vip_listen_song", params)
            val headers = androidHeaders() + ("content-type" to "application/x-www-form-urlencoded")
            val resp = transport.execute("POST", url, headers, ByteArray(0), "application/x-www-form-urlencoded")
            parseVipResult(String(resp.body, Charsets.UTF_8), successText = "签到成功，获得 1 天畅听 VIP")
        }.getOrElse { "领取失败：${it.message ?: "网络异常"}" }
    }

    suspend fun upgradeVip(): String {
        if (!credentials.hasCredentials(platform)) return "请先扫码登录"
        val dfid = dfidForRequest()
        val params = baseParams(dfid = dfid).apply {
            put("kugouid", credentials.account(platform).userId?.toLongOrNull() ?: 0L)
            put("ad_type", 1)
        }
        return runCatching {
            params["signature"] = KugouSign.androidSignature(params, platform)
            val url = UrlKugouTransport.buildUrl("${KugouConfig.GATEWAY}/youth/v1/listen_song/upgrade_vip_reward", params)
            val headers = androidHeaders() + ("content-type" to "application/x-www-form-urlencoded")
            val resp = transport.execute("POST", url, headers, ByteArray(0), "application/x-www-form-urlencoded")
            parseVipResult(String(resp.body, Charsets.UTF_8), successText = "升级成功，获得 1 天概念版 VIP")
        }.getOrElse { "升级失败：${it.message ?: "网络异常"}" }
    }

    private fun parseVipResult(raw: String, successText: String): String {
        val root = KugouParser.toJsonObject(raw)
        if (root == null) return if (raw.isNotBlank()) raw.take(80) else "服务器无响应"
        val status = root.optInt("status", 0)
        val errorCode = root.optInt("error_code", 0)
        val data = root.optJSONObject("data")
        return when {
            status == 1 -> {
                val hour = data?.optInt("award_vip_hour", 0) ?: 0
                if (hour > 0) "签到成功，获得 ${hour} 小时 VIP 时长" else successText
            }
            errorCode == 131001 -> "今天已经领取过了，明天再来吧"
            else -> root.optString("error_msg").takeIf { it.isNotBlank() }
                ?: root.optString("errmsg").takeIf { it.isNotBlank() }
                ?: root.optString("message").takeIf { it.isNotBlank() }
                ?: root.optString("error").takeIf { it.isNotBlank() }
                ?: "领取失败（error_code=$errorCode）"
        }
    }

    // ── 歌单链接解析 ───────────────────────────────────────

    suspend fun resolvePlaylistId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        parsePlaylistId(trimmed)?.let { return it }
        val url = Regex("https?://[^\\s]+").find(trimmed)?.value ?: return null
        return runCatching {
            val resp = transport.execute("GET", url, mapOf("User-Agent" to KugouConfig.MOBILE_UA), null, null)
            val text = String(resp.body, Charsets.UTF_8)
            parsePlaylistId(text) ?: parsePlaylistId(resp.finalUrl) ?: parsePlaylistId(resp.location.orEmpty())
        }.getOrNull()
    }

    companion object {
        private val COLLECTION_REGEX = Regex("collection_\\d+_\\d+_\\d+_\\d+")

        fun parsePlaylistId(input: String): String? {
            val s = input.trim()
            if (s.isEmpty()) return null
            COLLECTION_REGEX.find(s)?.value?.let { return it }
            val li = Regex("[?&]list_?id=([^&#\\s]+)").find(s)?.groupValues?.get(1)
            if (li != null) {
                val decoded = runCatching { java.net.URLDecoder.decode(li, "UTF-8") }.getOrDefault(li)
                COLLECTION_REGEX.find(decoded)?.value?.let { return it }
            }
            return null
        }
    }

}
