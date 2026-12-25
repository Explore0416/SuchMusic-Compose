package com.suchmusic.compose.media

import android.app.Notification
import android.os.Build
import android.os.Bundle
import com.suchmusic.compose.model.Lyrics
import org.json.JSONObject

/** 主流国产 ROM 的「灵动胶囊」品牌分类。 */
enum class IslandBrand { Xiaomi, Vivo, Oppo, Honor, Huawei, Generic }

/**
 * 通知栏 / 锁屏 / 灵动岛歌词的纯逻辑与品牌注入。
 *
 * - 所有品牌都走标准通知内容（标题 = 歌名，正文 = 当前歌词），保证任何设备可见
 * - 小米 HyperOS 超级岛：注入 `miui.focus.param`（协议 v2）
 * - vivo 原子岛：注入 `notification.superx.*`
 * - OPPO / 一加 / realme（Android 16+）：走系统原生 Live Updates，不注入私有字段
 * - 其余品牌：标准通知兜底
 *
 * 纯函数部分（品牌识别、当前歌词选取）可在 JVM 单测中直接验证。
 */
object IslandLyrics {

    private const val BRAND_XIAOMI = "xiaomi"
    private const val BRAND_VIVO = "vivo"
    private const val BRAND_HONOR = "honor"
    private const val BRAND_OPPO = "oppo"
    private const val BRAND_HUAWEI = "huawei"

    private const val DISPLAY_NOTIFICATION = 0x001
    private const val DISPLAY_LOCKSCREEN = 0x010
    private const val DISPLAY_STATUS_BAR = 0x100
    private const val DISPLAY_ALL = DISPLAY_NOTIFICATION or DISPLAY_LOCKSCREEN or DISPLAY_STATUS_BAR
    private const val OP_UPDATE = 1
    private const val OP_END = 2
    private const val COLOR_UNSPECIFIED = -1

    /** 歌词 + 翻译同时展示时的最大合并长度（超出只显示原文，避免胶囊被截断）。 */
    private const val MAX_COMBINED_CHARS = 34

    fun detectBrand(manufacturer: String?, brand: String?): IslandBrand {
        val all = "${manufacturer.orEmpty()} ${brand.orEmpty()}".lowercase()
        return when {
            all.contains("xiaomi") || all.contains("redmi") -> IslandBrand.Xiaomi
            all.contains("vivo") -> IslandBrand.Vivo
            all.contains("honor") || all.contains("magic") -> IslandBrand.Honor
            all.contains("oppo") || all.contains("oneplus") || all.contains("realme") -> IslandBrand.Oppo
            all.contains("huawei") -> IslandBrand.Huawei
            else -> IslandBrand.Generic
        }
    }

    fun currentBrand(): IslandBrand = detectBrand(Build.MANUFACTURER, Build.BRAND)

    /**
     * 当前进度对应的展示文本。
     *
     * 还没唱到第一句 / 纯音乐 / 空行时返回 null（调用方回退到歌手名）。
     * 有翻译且合并长度不超过阈值时用 `原文 · 翻译`，否则只展示原文。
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

    /** 为人格化通知注入品牌灵动岛 extras（失败时静默降级，不影响标准通知）。 */
    fun applyExtras(
        builder: Notification.Builder,
        brand: IslandBrand,
        title: String,
        content: String,
        ending: Boolean = false,
    ) {
        runCatching {
            when (brand) {
                IslandBrand.Xiaomi -> {
                    val param = if (ending) {
                        JSONObject().put("param_v2", JSONObject.NULL)
                    } else {
                        JSONObject().put(
                            "param_v2",
                            JSONObject()
                                .put("business", "such_music")
                                .put("protocol", 2)
                                .put("version", 1)
                                .put("islandId", "such_music_lyric")
                                .put("title", title)
                                .put("content", content)
                                .put(
                                    "islandProperty",
                                    JSONObject().put("islandTitle", title).put("islandContent", content),
                                ),
                        )
                    }
                    builder.addExtras(Bundle().apply { putString("miui.focus.param", param.toString()) })
                }

                IslandBrand.Vivo -> {
                    val operation = if (ending) OP_END else OP_UPDATE
                    val extras = Bundle().apply {
                        putInt("notification.superx.capsule.state", if (ending) 0 else 1)
                        putString("notification.superx.capsule.content", content)
                        putInt("notification.superx.capsule.contentColor", COLOR_UNSPECIFIED)
                        putInt("notification.superx.capsule.bgColor", COLOR_UNSPECIFIED)
                        putLong("notification.superx.capsule.showTime", System.currentTimeMillis())
                        putInt("notification.superx.capsule.clickResp", 1)
                        putInt("superx.displays", DISPLAY_ALL)
                        putInt("superx.operation", operation)
                    }
                    builder.addExtras(extras)
                }

                // ColorOS 16+ 原生支持 Android 16 Live Updates；其它品牌无公开接口
                else -> Unit
            }
        }
    }
}
