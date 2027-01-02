package com.suchmusic.compose.kugou

import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.Song
import org.json.JSONArray
import org.json.JSONObject

/** 酷狗各接口 JSON 解析（纯函数，不抛异常，对异常形态容错为空列表）。 */
object KugouParser {

    private val EXT_REGEX = Regex("\\.(?:mp3|flac|m4a|ogg|wav|wma|aac|ape)$", RegexOption.IGNORE_CASE)

    fun toJsonObject(raw: String): JSONObject? = runCatching { JSONObject(raw) }.getOrNull()

    fun coverUrl(raw: String?, size: Int = 480): String? {
        var s = raw?.trim().orEmpty()
        if (s.isEmpty() || s == "null") return null
        if (s.startsWith("//")) s = "https:$s"
        return s.replace("{size}", size.toString())
    }

    fun extractList(root: JSONObject?, vararg path: String): JSONArray? {
        if (root == null) return null
        var current: Any? = root
        for (key in path) {
            current = (current as? JSONObject)?.opt(key)
            if (current is String) current = runCatching { JSONObject(current) }.getOrNull()
        }
        return current as? JSONArray
    }

    private fun JSONArray.toJsonList(): List<JSONObject> =
        (0 until length()).mapNotNull { optJSONObject(it) }

    private fun firstString(obj: JSONObject, vararg keys: String): String {
        for (key in keys) {
            val v = obj.opt(key)
            if (v != null && v != JSONObject.NULL) {
                val s = v.toString().trim()
                if (s.isNotEmpty() && s != "null") return s
            }
        }
        return ""
    }

    private fun toDurationMs(raw: Any?): Long {
        val d: Long = when (raw) {
            is Number -> raw.toLong()
            is String -> raw.toDoubleOrNull()?.toLong() ?: 0L
            else -> 0L
        }
        if (d <= 0L) return 0L
        return if (d > 10_000L) d else d * 1000L
    }

    private fun transCover(obj: JSONObject): String? =
        coverUrl(obj.optJSONObject("trans_param")?.optString("union_cover"))
            ?: coverUrl(obj.optString("album_img"))
            ?: coverUrl(obj.optString("cover"))

    private fun mapSearchItem(obj: JSONObject, platform: KugouPlatform): Song? {
        val hash = firstString(obj, "hash", "Hash", "FileHash", "filehash").lowercase()
        val albumAudioId = firstString(
            obj, "album_audio_id", "EMixSongID", "MixSongID", "mixsongid",
            "Audioid", "AudioId", "audio_id", "add_mixsongid",
        )
        var name = firstString(obj, "songname", "SongName", "song_name", "name")
        var artist = firstString(obj, "singername", "SingerName", "singer", "author_name")
        if (name.isEmpty() || artist.isEmpty()) {
            val fileName = firstString(obj, "filename", "FileName")
            val idx = fileName.indexOf(" - ")
            if (idx > 0) {
                if (artist.isEmpty()) artist = fileName.substring(0, idx).trim()
                if (name.isEmpty()) name = EXT_REGEX.replace(fileName.substring(idx + 3).trim(), "")
            }
        }
        name = EXT_REGEX.replace(name, "")
        if (name.isEmpty()) return null

        val id = hash.ifEmpty { albumAudioId.ifEmpty { name } }
        val priv = obj.optInt("Privilege", obj.optInt("privilege", -1))
        val fee = when (priv) {
            10 -> 1
            0, 8 -> 0
            else -> null
        }
        val durationRaw = obj.opt("timelength") ?: obj.opt("Duration") ?: obj.opt("duration")
        val cover = coverUrl(firstString(obj, "imgurl", "Image", "image", "union_cover", "cover"))
            ?: transCover(obj)

        return Song(
            id = id,
            name = name,
            artist = artist.ifEmpty { "未知歌手" },
            album = firstString(obj, "album_name", "AlbumName", "albumname"),
            coverUrl = cover,
            durationMs = toDurationMs(durationRaw),
            fee = fee,
            source = platform.source,
            hash = hash.ifEmpty { null },
            albumId = firstString(obj, "album_id", "AlbumID", "albumid").ifEmpty { null },
            albumAudioId = albumAudioId.ifEmpty { null },
        )
    }

    fun parseSearch(json: String, platform: KugouPlatform): List<Song> {
        val root = toJsonObject(json) ?: return emptyList()
        val list = extractList(root, "data", "lists")
            ?: extractList(root, "data", "info")
            ?: extractList(root, "lists")
            ?: extractList(root, "info")
            ?: return emptyList()
        return list.toJsonList().mapNotNull { mapSearchItem(it, platform) }.distinctBy { it.key }
    }

    fun parseRankSongs(json: String, platform: KugouPlatform): List<Song> {
        val root = toJsonObject(json) ?: return emptyList()
        val list = extractList(root, "data", "songlist") ?: extractList(root, "data", "lists") ?: return emptyList()
        return list.toJsonList().mapNotNull { obj ->
            val info = obj.optJSONObject("audio_info")
            val hash = firstString(info ?: JSONObject(), "hash_128", "hash_320", "hash")
                .ifEmpty { obj.optJSONObject("deprecated")?.let { firstString(it, "hash") }.orEmpty() }
                .ifEmpty { firstString(obj, "hash") }
            val name = firstString(obj, "songname", "name")
            if (name.isEmpty() || hash.isEmpty()) return@mapNotNull null
            val priv = obj.optInt("privilege", -1)
            val cover = transCover(obj)
            val duration = toDurationMs(
                info?.opt("duration_128") ?: info?.opt("duration") ?: obj.opt("time_length") ?: obj.opt("timelen"),
            )
            val albumId = obj.opt("album_id")?.toString()?.takeIf { it.isNotEmpty() }
            val albumAudioId = obj.opt("album_audio_id")?.toString()?.takeIf { it.isNotEmpty() }
            Song(
                id = hash,
                name = name,
                artist = firstString(obj, "author_name").ifEmpty { "未知歌手" },
                album = obj.optJSONObject("album_info")?.let { firstString(it, "album_name") }.orEmpty(),
                coverUrl = cover,
                durationMs = duration,
                fee = if (priv == 10) 1 else if (priv == 0) 0 else null,
                source = platform.source,
                hash = hash.lowercase(),
                albumId = albumId,
                albumAudioId = albumAudioId,
            )
        }.distinctBy { it.key }
    }

    fun parsePlaylistSongs(json: String, platform: KugouPlatform): List<Song> {
        val root = toJsonObject(json) ?: return emptyList()
        val list = extractList(root, "data", "songs") ?: extractList(root, "data", "info") ?: return emptyList()
        return list.toJsonList().mapNotNull { obj ->
            val rawName = firstString(obj, "name", "filename", "songname")
            var songName = rawName
            var artist = firstString(obj, "author_name", "singername")
            if (artist.isEmpty()) {
                val idx = rawName.lastIndexOf(" - ")
                if (idx > 0) {
                    artist = rawName.substring(0, idx).trim()
                    songName = rawName.substring(idx + 3).trim()
                }
            }
            songName = EXT_REGEX.replace(songName, "").trim()
            val hash = firstString(obj, "hash")
            if (songName.isEmpty() || hash.isEmpty()) return@mapNotNull null
            Song(
                id = hash,
                name = songName,
                artist = artist.ifEmpty { "未知歌手" },
                album = firstString(obj, "album_name"),
                coverUrl = transCover(obj),
                durationMs = toDurationMs(obj.opt("timelen") ?: obj.opt("time_length") ?: obj.opt("timelength")),
                source = platform.source,
                hash = hash.lowercase(),
                albumId = obj.opt("album_id")?.toString()?.takeIf { it.isNotBlank() },
                albumAudioId = firstString(obj, "add_mixsongid", "mixsongid", "album_audio_id").ifEmpty { null },
            )
        }.distinctBy { it.key }
    }

    fun parseDailySongs(json: String, platform: KugouPlatform, vararg path: String): List<Song> {
        val root = toJsonObject(json) ?: return emptyList()
        val list = extractList(root, *path) ?: return emptyList()
        return list.toJsonList().mapNotNull { obj ->
            val hash = firstString(obj, "hash", "hash_128", "FileHash")
            val name = firstString(obj, "songname", "ori_audio_name", "name")
            if (name.isEmpty() || hash.isEmpty()) return@mapNotNull null
            Song(
                id = hash,
                name = name,
                artist = firstString(obj, "author_name", "singername").ifEmpty { "未知歌手" },
                album = firstString(obj, "album_name"),
                coverUrl = coverUrl(firstString(obj, "sizable_cover", "cover", "imgurl")) ?: transCover(obj),
                durationMs = toDurationMs(
                    obj.opt("time_length") ?: obj.opt("timelength") ?: obj.opt("duration"),
                ),
                source = platform.source,
                hash = hash.lowercase(),
                albumId = obj.opt("album_id")?.toString()?.takeIf { it.isNotBlank() },
                albumAudioId = firstString(obj, "album_audio_id", "mixsongid").ifEmpty { null },
            )
        }.distinctBy { it.key }
    }

    fun parseRanks(json: String, platform: KugouPlatform): List<PlaylistSummary> {
        val root = toJsonObject(json) ?: return emptyList()
        val list = extractList(root, "data", "info") ?: return emptyList()
        return list.toJsonList().mapNotNull { obj ->
            val id = firstString(obj, "rankid", "rank_id", "id")
            val name = firstString(obj, "rankname", "name")
            if (id.isEmpty() || name.isEmpty()) return@mapNotNull null
            PlaylistSummary(
                id = id,
                name = name,
                coverUrl = coverUrl(firstString(obj, "imgurl", "img_9", "bannerurl")),
                trackCount = obj.optInt("songcount", 0),
                playCount = obj.optLong("play_times", 0L),
                updateFrequency = obj.optString("update_time").takeIf { it.isNotBlank() && it != "null" },
                isChart = true,
                source = platform.source,
            )
        }.distinctBy { it.id }
    }

    fun parseTopPlaylists(json: String, platform: KugouPlatform): List<PlaylistSummary> {
        val root = toJsonObject(json) ?: return emptyList()
        val list = extractList(root, "data", "special_list") ?: return emptyList()
        return list.toJsonList().mapNotNull { obj ->
            val gcid = firstString(obj, "global_collection_id")
            val name = firstString(obj, "specialname", "name")
            if (!gcid.startsWith("collection_") || name.isEmpty()) return@mapNotNull null
            PlaylistSummary(
                id = gcid,
                name = name,
                coverUrl = coverUrl(firstString(obj, "flexible_cover", "imgurl", "pic")),
                trackCount = obj.optInt("songcount", obj.optInt("percount", 0)),
                playCount = obj.optLong("play_count", 0L),
                description = obj.optString("intro").takeIf { it.isNotBlank() && it != "null" },
                source = platform.source,
            )
        }.distinctBy { it.id }
    }

    fun parseUserPlaylists(json: String, platform: KugouPlatform): List<PlaylistSummary> {
        val root = toJsonObject(json) ?: return emptyList()
        val list = extractList(root, "data", "info")
            ?: extractList(root, "data", "list")
            ?: extractList(root, "data", "lists")
            ?: extractList(root, "info")
            ?: return emptyList()
        return list.toJsonList().mapNotNull { obj ->
            val rawId = firstString(obj, "global_collection_id", "listid", "specialid", "id")
            val name = firstString(obj, "name", "specialname", "listname")
            if (rawId.isEmpty() || name.isEmpty()) return@mapNotNull null
            val gcid = if (rawId.startsWith("collection_")) rawId else "collection_3_${rawId}_1_0"
            PlaylistSummary(
                id = gcid,
                name = name,
                coverUrl = coverUrl(firstString(obj, "pic", "cover", "imgurl", "flexible_cover")),
                trackCount = obj.optInt("songcount", obj.optInt("count", 0)),
                source = platform.source,
            )
        }.distinctBy { it.id }
    }

    fun parsePlaylistInfo(json: String, platform: KugouPlatform, gcid: String): PlaylistSummary? {
        val root = toJsonObject(json) ?: return null
        val data = root.optJSONObject("data") ?: return null
        val first = data.optJSONObject(gcid) ?: run {
            val keys = data.keys()
            var found: JSONObject? = null
            while (keys.hasNext()) {
                val k = keys.next()
                data.optJSONObject(k)?.let { found = it; break }
            }
            found
        } ?: return null
        val name = firstString(first, "specialname", "name", "listname")
        return PlaylistSummary(
            id = gcid,
            name = name.ifEmpty { "酷狗歌单" },
            coverUrl = coverUrl(firstString(first, "flexible_cover", "imgurl", "pic", "cover")),
            trackCount = first.optInt("songcount", first.optInt("count", 0)),
            playCount = first.optLong("play_count", 0L),
            description = firstString(first, "intro").ifEmpty { null },
            source = platform.source,
        )
    }

    fun parseSuggest(json: String, limit: Int = 10): List<String> {
        val root = toJsonObject(json) ?: return emptyList()
        val blocks = root.optJSONArray("data") ?: return emptyList()
        val out = LinkedHashSet<String>()
        for (i in 0 until blocks.length()) {
            val records = blocks.optJSONObject(i)?.optJSONArray("RecordDatas") ?: continue
            for (j in 0 until records.length()) {
                val hint = records.optJSONObject(j)?.optString("HintInfo")?.trim().orEmpty()
                if (hint.isNotEmpty()) out.add(hint)
                if (out.size >= limit) return out.toList()
            }
        }
        return out.toList()
    }

    /** 解析酷狗热搜列表（`mobilecdn.kugou.com/api/v3/search/hot` → `data.info[].keyword`）。 */
    fun parseHotSearches(json: String, limit: Int = 12): List<String> {
        val root = toJsonObject(json) ?: return emptyList()
        val list = extractList(root, "data", "info")
            ?: extractList(root, "data", "list")
            ?: return emptyList()
        val out = LinkedHashSet<String>()
        for (i in 0 until list.length()) {
            val obj = list.optJSONObject(i) ?: continue
            val word = firstString(obj, "keyword", "name", "word")
            if (word.isNotEmpty()) out.add(word)
            if (out.size >= limit) break
        }
        return out.toList()
    }

    data class ExtractedUrl(
        val url: String?,
        val status: Int,
        val privStatus: Int,
        val isPreview: Boolean,
    )

    /**
     * 解析 `/v5/url` 返回的播放地址，并识别是否为试听片段。
     *
     * 实测判据：
     * - 完整音频：URL 路径为 `/yp/full/...` 且 `priv_status = 1`；
     * - 试听片段：URL 路径含 `/p_`（如 `/yp/p_0_960115/...`）或 `priv_status = 0`，
     *   此时接口的 `timeLength` 字段仍可能写整曲时长，不能信。
     */
    fun extractPlayUrl(json: String): ExtractedUrl {
        val root = toJsonObject(json) ?: return ExtractedUrl(null, 0, -1, false)
        fun pickUrl(obj: JSONObject?): String? {
            if (obj == null) return null
            for (key in listOf("url", "play_url", "backupUrl", "backup_url")) {
                when (val v = obj.opt(key)) {
                    is String -> if (v.isNotBlank() && v != "null") return v
                    is JSONArray -> {
                        for (i in 0 until v.length()) {
                            val s = v.optString(i).trim()
                            if (s.isNotEmpty() && s != "null") return s
                        }
                    }
                }
            }
            return null
        }

        val top = pickUrl(root)
        val dataObj = root.optJSONObject("data")
        val dataArr = root.optJSONArray("data")
        val candidate = top ?: pickUrl(dataObj) ?: dataArr?.let { if (it.length() > 0) pickUrl(it.optJSONObject(0)) else null }
        val from = if (top != null) root else if (dataObj != null && pickUrl(dataObj) != null) dataObj else root
        val privStatus = from.optInt("priv_status", -1)
        val status = root.optInt("status", from.optInt("status", 0))
        val isPreview = candidate != null && (privStatus == 0 || "/p_" in candidate)
        return ExtractedUrl(candidate, status, privStatus, isPreview)
    }
}
