package com.suchmusic.compose.settings

import com.haooz.nexioui.material.NexioMaterialLevel
import com.suchmusic.compose.data.model.SongSource

/** 主题模式。 */
enum class ThemeMode(val label: String) {
    System("跟随系统"),
    Light("浅色"),
    Dark("深色"),
}

/** 材质档位的中文标签（写 UI 用）。 */
val NexioMaterialLevel.label: String
    get() = when (this) {
        NexioMaterialLevel.Soft -> "柔光"
        NexioMaterialLevel.Liquid -> "液态"
        NexioMaterialLevel.Frosted -> "清透磨砂"
        NexioMaterialLevel.None -> "无材质"
    }

/** 应用设置（全部可持久化）。 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    /** PRD：默认 Liquid */
    val materialLevel: NexioMaterialLevel = NexioMaterialLevel.Liquid,
    val dynamicColor: Boolean = true,
    val source: SongSource = SongSource.Netease,
    /** 最多 10 条，新的在前 */
    val searchHistory: List<String> = emptyList(),
    /** 0..N 档位，P1 音效面板写 */
    val eqPreset: Int = 0,
    /** 1f..1.5f */
    val volumeBoost: Float = 1f,
    /** P1 登录壳占位 */
    val loggedInNickname: String? = null,
) {
    companion object {
        const val MAX_HISTORY = 10
    }
}
