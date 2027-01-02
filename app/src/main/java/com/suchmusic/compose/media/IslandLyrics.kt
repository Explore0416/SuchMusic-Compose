package com.suchmusic.compose.media

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import com.suchmusic.compose.R
import com.suchmusic.compose.model.Lyrics
import com.suchmusic.compose.model.Song
import java.util.Locale
import org.json.JSONObject

/** 主流国产与海外 ROM 的「灵动胶囊 / 实况通知」品牌分类。 */
enum class IslandBrand { Xiaomi, Vivo, Oppo, Meizu, Honor, Huawei, Samsung, Generic }

/**
 * 各家灵动岛 / 实况通知 / 状态栏歌词的多协议适配引擎（零额外依赖，纯函数部分支持 JVM 单测）。
 *
 * 覆盖链路：
 * 1. **小米 HyperOS 2 焦点通知 & HyperOS 3 / 3.1+ / 4 小米超级岛**：
 *    - 写入标准 `miui.focus.param`（含 HyperOS 3 完整 `param_v2` + `param_island` 大岛/小岛布局 + `baseInfo` + `ticker` + `aodTitle`）及 `miui.focus.pics` 图标 Bundle
 *    - 在 HyperOS 3.1+（Android 16）上叠加原生 Live Updates 实况胶囊，无需企业白名单也能上超级岛
 * 2. **OPPO / 一加 / 真我 ColorOS 15/16/17 流体云**：
 *    - 向 `MediaSession.MediaMetadata` 发布标准 `lyricInfo` JSON（完整时间轴 LRC + 翻译 + `songId`），切歌瞬间重置避免残影
 *    - 在 ColorOS 16+（Android 16）上叠加原生 Live Updates 状态栏实况胶囊
 * 3. **vivo / iQOO OriginOS 原子岛 / 原子随身听**：
 *    - 向 `MediaSession.MediaMetadata` 发布 `vivomusicmix.media.metadata.support_event = 4095L` 与完整 LRC，并通过 `session.setExtras` 推送 `vivomusicmix.extra.lrc_change`
 *    - 同时向独立胶囊通知注入 `notification.superx.*`（状态栏 / 锁屏 / 通知栏同步展示当前歌词）
 * 4. **魅族 Flyme 状态栏歌词**：
 *    - 独立胶囊通知设置 `tickerText` 与 `FLAG_ALWAYS_SHOW_TICKER | FLAG_ONLY_UPDATE_TICKER`
 * 5. **荣耀 MagicOS / 华为 HarmonyOS / 三星 OneUI 8 / Pixel / 车载 CarLink**：
 *    - `MediaMetadata` 发布通用 `android.media.metadata.LYRIC` 与 `ucar.media.metadata.LYRICS_WHOLE`
 *    - Android 16+（API 36+）通过 `POST_PROMOTED_NOTIFICATIONS` + `EXTRA_REQUEST_PROMOTED_ONGOING` + `setShortCriticalText` + `ProgressStyle` 上系统状态栏实况胶囊
 */
object IslandLyrics {

    const val LYRIC_INFO_KEY = "lyricInfo"
    const val ANDROID_LYRIC_KEY = "android.media.metadata.LYRIC"
    const val UCAR_LYRICS_WHOLE_KEY = "ucar.media.metadata.LYRICS_WHOLE"
    const val UCAR_LYRICS_STATUS_KEY = "ucar.media.metadata.LYRICS_STATUS"
    const val UCAR_TITLE_KEY = "ucar.media.metadata.UCAR_TITLE"
    const val UCAR_ARTIST_KEY = "ucar.media.metadata.UCAR_ARTIST"

    // vivo OriginOS 原子随身听 / 原子岛官方协议键名（"meida" / "meidia_id" 为 OEM 原始拼写）
    const val VIVO_SUPPORT_EVENT_KEY = "vivomusicmix.media.metadata.support_event"
    const val VIVO_SUPPORT_EVENT_ALL = 4095L
    const val VIVO_EXTRA_KEY_ACTION = "vivomusicmix.meida.extra.key.action"
    const val VIVO_ACTION_LRC_CHANGE = "vivomusicmix.extra.lrc_change"
    const val VIVO_EXTRA_KEY_LYRIC = "vivomusicmix.extra.key.lyric"
    const val VIVO_EXTRA_KEY_MEDIA_ID = "vivomusicmix.extra.key.meidia_id"

    // 魅族 Flyme 状态栏歌词 Notification flags
    const val FLYME_FLAG_ALWAYS_SHOW_TICKER = 0x01000000
    const val FLYME_FLAG_ONLY_UPDATE_TICKER = 0x02000000

    private const val DISPLAY_NOTIFICATION = 0x001
    private const val DISPLAY_LOCKSCREEN = 0x010
    private const val DISPLAY_STATUS_BAR = 0x100
    private const val DISPLAY_ALL = DISPLAY_NOTIFICATION or DISPLAY_LOCKSCREEN or DISPLAY_STATUS_BAR
    private const val OP_UPDATE = 1
    private const val OP_END = 2
    private const val COLOR_UNSPECIFIED = -1

    private const val PIC_APP_KEY = "miui.focus.pic_app"
    private const val PIC_ISLAND_KEY = "miui.focus.pic_island"

    /** 歌词 + 翻译同时展示时的最大合并长度（超出只显示原文，避免胶囊被截断）。 */
    private const val MAX_COMBINED_CHARS = 34

    fun detectBrand(manufacturer: String?, brand: String?): IslandBrand {
        val all = "${manufacturer.orEmpty()} ${brand.orEmpty()}".lowercase(Locale.ROOT)
        return when {
            all.contains("xiaomi") || all.contains("redmi") || all.contains("poco") -> IslandBrand.Xiaomi
            all.contains("vivo") || all.contains("iqoo") -> IslandBrand.Vivo
            all.contains("oppo") || all.contains("oneplus") || all.contains("realme") -> IslandBrand.Oppo
            all.contains("meizu") || all.contains("flyme") -> IslandBrand.Meizu
            all.contains("honor") || all.contains("magic") -> IslandBrand.Honor
            all.contains("huawei") -> IslandBrand.Huawei
            all.contains("samsung") -> IslandBrand.Samsung
            else -> IslandBrand.Generic
        }
    }

    fun currentBrand(): IslandBrand = detectBrand(Build.MANUFACTURER, Build.BRAND)

    /**
     * 当前进度对应的展示文本。
     * 还没唱到第一句 / 纯音乐 / 空行时返回 null（调用方回退到歌手名或隐藏胶囊）。
     */
    fun currentLine(lyrics: Lyrics, positionMs: Long): String? {
        if (lyrics.isEmpty) return null
        val index = lyrics.indexAt(positionMs)
        if (index < 0) return null
        val line = lyrics.lines[index]
        val text = line.text.trim()
        if (text.isEmpty()) return null
        val translation = line.translation?.trim()?.takeIf { it.isNotEmpty() && it != text }
        return if (translation != null && text.length + translation.length <= MAX_COMBINED_CHARS) {
            "$text · $translation"
        } else {
            text
        }
    }

    /** 压缩到适合状态栏胶囊 / 超级岛左右栏的短文本（中英混排按权重裁剪，避免被系统直接裁成仅图标）。 */
    fun compactForCapsule(text: String, maxWeight: Int = 14): String {
        val clean = text.trim()
        if (clean.isEmpty()) return ""
        var weight = 0
        val sb = StringBuilder(clean.length)
        for (ch in clean) {
            val w = if (ch.code > 0x7F) 2 else 1
            if (weight + w > maxWeight) break
            sb.append(ch)
            weight += w
        }
        return sb.toString().trimEnd()
    }

    /** 格式化 `[mm:ss.SSS]` 时间戳供 ColorOS / OriginOS / 车载完整 LRC 使用。 */
    fun formatLrcTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val minutes = safe / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        val millis = safe % 1_000L
        return String.format(Locale.ROOT, "[%02d:%02d.%03d]", minutes, seconds, millis)
    }

    /** 组装标准时间轴 LRC 字符串，供 `android.media.metadata.LYRIC` / `ucar` / `vivomusicmix`。 */
    fun buildPlainLrcText(lyrics: Lyrics): String? {
        if (lyrics.isEmpty) return null
        val sb = StringBuilder(lyrics.lines.size * 28)
        for (line in lyrics.lines) {
            val text = line.text.trim()
            if (text.isEmpty()) continue
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(formatLrcTimestamp(line.timeMs)).append(text)
        }
        return sb.toString().takeIf { it.isNotEmpty() }
    }

    /** 切歌瞬间占位 `lyricInfo`（无歌词），避免 ColorOS 流体云残存上一首歌名与歌词。 */
    fun buildColorOsNoLyricInfoJson(song: Song): String = JSONObject().apply {
        put("songName", song.name.trim())
        put("artist", song.artist.trim())
        if (song.album.isNotBlank()) put("album", song.album.trim())
        if (song.key.isNotBlank()) put("songId", song.key)
        put("lyricType", 0)
        put("lyric", "")
        put("noLyric", true)
    }.toString()

    /** ColorOS 15/16/17 流体云锁屏岛原生 `lyricInfo` JSON。 */
    fun buildColorOsLyricInfoJson(song: Song, lyrics: Lyrics): String? {
        val lrc = buildPlainLrcText(lyrics) ?: return null
        val transSb = StringBuilder()
        if (lyrics.hasTranslation) {
            for (line in lyrics.lines) {
                val tr = line.translation?.trim().orEmpty()
                if (tr.isEmpty()) continue
                if (transSb.isNotEmpty()) transSb.append('\n')
                transSb.append(formatLrcTimestamp(line.timeMs)).append(tr)
            }
        }
        return JSONObject().apply {
            put("songName", song.name.trim())
            put("artist", song.artist.trim())
            if (song.album.isNotBlank()) put("album", song.album.trim())
            if (song.key.isNotBlank()) put("songId", song.key)
            put("lyricType", 0)
            put("noLyric", false)
            put("lyric", lrc)
            put("rawLyric", lrc)
            if (transSb.isNotEmpty()) put("translation", transSb.toString())
        }.toString()
    }

    /** vivo OriginOS `MediaSession.setExtras` 歌词同步载荷。 */
    fun buildVivoLrcChangeParams(plainLrc: String?, mediaId: String): Map<String, String>? {
        val clean = plainLrc?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return linkedMapOf(
            VIVO_EXTRA_KEY_ACTION to VIVO_ACTION_LRC_CHANGE,
            VIVO_EXTRA_KEY_LYRIC to clean,
            VIVO_EXTRA_KEY_MEDIA_ID to mediaId.trim(),
        )
    }

    /**
     * 构造小米 HyperOS 2 焦点通知 & HyperOS 3 / 3.1+ / 4 超级岛标准 `miui.focus.param` JSON。
     *
     * 对齐小米官方 V3 协议（`param_v2` + `param_island` + `bigIslandArea` + `smallIslandArea` + `baseInfo`）。
     */
    fun buildXiaomiFocusParamJson(
        songTitle: String,
        artist: String,
        lyric: String,
        hasIslandPic: Boolean,
        ending: Boolean = false,
    ): String {
        if (ending) {
            return JSONObject().put(
                "param_v2",
                JSONObject()
                    .put("business", "lyric_display")
                    .put("cancel", true),
            ).toString()
        }
        val cleanLyric = lyric.trim().ifEmpty { songTitle.ifBlank { "♪" } }
        val cleanTitle = songTitle.trim().ifEmpty { "SuchMusic" }
        val subtitle = if (artist.isNotBlank()) "$cleanTitle · $artist" else cleanTitle
        val leftCompact = compactForCapsule(cleanTitle, maxWeight = 10).ifEmpty { "♪" }
        val rightCompact = compactForCapsule(cleanLyric, maxWeight = 16).ifEmpty { "♪" }

        val leftImageText = JSONObject()
            .put("type", 1)
            .put(
                "textInfo",
                JSONObject()
                    .put("title", leftCompact)
                    .put("narrowFont", true),
            )
        if (hasIslandPic) {
            leftImageText.put(
                "picInfo",
                JSONObject()
                    .put("type", 1)
                    .put("pic", PIC_ISLAND_KEY),
            )
        }

        val bigIslandArea = JSONObject()
            .put("imageTextInfoLeft", leftImageText)
            .put(
                "textInfo",
                JSONObject()
                    .put("title", rightCompact)
                    .put("narrowFont", false),
            )

        val paramIsland = JSONObject()
            .put("islandProperty", 1)
            .put("bigIslandArea", bigIslandArea)
        if (hasIslandPic) {
            paramIsland.put(
                "smallIslandArea",
                JSONObject().put(
                    "picInfo",
                    JSONObject()
                        .put("type", 1)
                        .put("pic", PIC_ISLAND_KEY),
                ),
            )
        }

        val paramV2 = JSONObject()
            .put("business", "lyric_display")
            .put("isShowNotification", true)
            .put("enableFloat", false)
            .put("updatable", true)
            .put("islandFirstFloat", false)
            .put("aodTitle", cleanLyric.take(20))
            .put("ticker", cleanLyric)
            .put(
                "baseInfo",
                JSONObject()
                    .put("type", 1)
                    .put("title", cleanLyric)
                    .put("content", subtitle),
            )
            .put("param_island", paramIsland)
        if (hasIslandPic) {
            paramV2.put("tickerPic", PIC_APP_KEY)
        }

        return JSONObject().put("param_v2", paramV2).toString()
    }

    /**
     * 为独立的「灵动岛 / 实况歌词胶囊」通知注入系统级与各品牌协议字段（不与 MediaStyle 冲突）。
     */
    fun applyIslandCapsuleExtras(
        context: Context,
        builder: Notification.Builder,
        brand: IslandBrand,
        songTitle: String,
        artist: String,
        lyric: String,
        progressPercent: Int,
        cover: Bitmap?,
        ending: Boolean = false,
    ) {
        try {
            val compactLyric = compactForCapsule(lyric, maxWeight = 14).ifEmpty { lyric.take(10) }

            // 1. Android 16+ (API 36+) 原生 Live Updates：覆盖 HyperOS 3.1+、ColorOS 16+、OneUI 8、Pixel 等
            if (Build.VERSION.SDK_INT >= 36 && !ending) {
                builder.addExtras(
                    Bundle().apply {
                        putBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, true)
                    },
                )
                builder.setShortCriticalText(compactLyric)
                if (progressPercent in 0..100) {
                    val segment = Notification.ProgressStyle.Segment(100)
                    val style = Notification.ProgressStyle()
                        .setProgressSegments(listOf(segment))
                        .setStyledByProgress(true)
                        .setProgress(progressPercent)
                    builder.setStyle(style)
                }
            }

            // 2. 各品牌私有协议叠加（与原生 Live Updates 互补）
            when (brand) {
                IslandBrand.Xiaomi -> {
                    val islandIcon = cover?.let { Icon.createWithBitmap(it) }
                        ?: Icon.createWithResource(context, R.drawable.ic_stat_music)
                    val appIcon = Icon.createWithResource(context, R.drawable.ic_stat_music)
                    val paramJson = buildXiaomiFocusParamJson(
                        songTitle = songTitle,
                        artist = artist,
                        lyric = lyric,
                        hasIslandPic = !ending,
                        ending = ending,
                    )
                    val extras = Bundle().apply {
                        putString("miui.focus.param", paramJson)
                        if (!ending) {
                            putBundle(
                                "miui.focus.pics",
                                Bundle().apply {
                                    putParcelable(PIC_APP_KEY, appIcon)
                                    putParcelable(PIC_ISLAND_KEY, islandIcon)
                                },
                            )
                        }
                    }
                    builder.addExtras(extras)
                }

                IslandBrand.Vivo -> {
                    val operation = if (ending) OP_END else OP_UPDATE
                    val extras = Bundle().apply {
                        putInt("notification.superx.capsule.state", if (ending) 0 else 1)
                        putString("notification.superx.capsule.content", lyric)
                        putInt("notification.superx.capsule.contentColor", COLOR_UNSPECIFIED)
                        putInt("notification.superx.capsule.bgColor", COLOR_UNSPECIFIED)
                        putLong("notification.superx.capsule.showTime", System.currentTimeMillis())
                        putInt("notification.superx.capsule.clickResp", 1)
                        putInt("superx.displays", DISPLAY_ALL)
                        putInt("superx.operation", operation)
                    }
                    builder.addExtras(extras)
                }

                IslandBrand.Meizu -> {
                    if (!ending) {
                        builder.setTicker(lyric)
                    }
                }

                else -> Unit
            }
        } catch (_: Throwable) {
        }
    }

    /** 对已构建好的 Notification 补充魅族 Flyme 状态栏歌词 flags（仅 Meizu 生效）。 */
    fun applyPostBuildFlags(notification: Notification, brand: IslandBrand, ending: Boolean) {
        if (brand == IslandBrand.Meizu && !ending) {
            notification.flags = notification.flags or
                FLYME_FLAG_ALWAYS_SHOW_TICKER or
                FLYME_FLAG_ONLY_UPDATE_TICKER
        }
    }
}
