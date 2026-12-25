package com.suchmusic.compose.data.store

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    System("跟随系统"),
    Light("浅色"),
    Dark("深色"),
}

/** 材质档位（与 NexioUI 的 `NexioMaterialLevel` 一一对应，数据层不直接依赖 UI）。 */
enum class MaterialLevel(val label: String) {
    Soft("柔光"),
    Liquid("液态"),
    Frosted("清透磨砂"),
    None("无材质"),
}

/** 均衡器预设（真实作用于系统 `Equalizer`）。 */
enum class EqPreset(val label: String) {
    Off("原声"),
    Pop("流行"),
    Rock("摇滚"),
    Vocal("人声"),
    Bass("低音增强"),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val materialLevel: MaterialLevel = MaterialLevel.Liquid,
    val dynamicColor: Boolean = true,
    val dynamicBackground: Boolean = true,
    val eqPreset: EqPreset = EqPreset.Off,
    /** 通知栏 / 锁屏 / 品牌灵动岛显示实时歌词。 */
    val islandLyrics: Boolean = true,
)

/** 设置持久化：写内存状态的同时落盘，读时容错。 */
class SettingsStore(private val store: KeyValueStore) {

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    fun setThemeMode(mode: ThemeMode) = update { it.copy(themeMode = mode) }

    fun setMaterialLevel(level: MaterialLevel) = update { it.copy(materialLevel = level) }

    fun setDynamicColor(enabled: Boolean) = update { it.copy(dynamicColor = enabled) }

    fun setDynamicBackground(enabled: Boolean) = update { it.copy(dynamicBackground = enabled) }

    fun setEqPreset(preset: EqPreset) = update { it.copy(eqPreset = preset) }

    fun setIslandLyrics(enabled: Boolean) = update { it.copy(islandLyrics = enabled) }

    private fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_state.value)
        _state.value = next
        persist(next)
    }

    private fun load(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = enumOrNull<ThemeMode>(store.getString(KEY_THEME)) ?: defaults.themeMode,
            materialLevel = enumOrNull<MaterialLevel>(store.getString(KEY_MATERIAL)) ?: defaults.materialLevel,
            dynamicColor = boolOrNull(store.getString(KEY_DYNAMIC_COLOR)) ?: defaults.dynamicColor,
            dynamicBackground = boolOrNull(store.getString(KEY_DYNAMIC_BG)) ?: defaults.dynamicBackground,
            eqPreset = enumOrNull<EqPreset>(store.getString(KEY_EQ)) ?: defaults.eqPreset,
            islandLyrics = boolOrNull(store.getString(KEY_ISLAND_LYRICS)) ?: defaults.islandLyrics,
        )
    }

    private fun persist(settings: AppSettings) {
        store.putString(KEY_THEME, settings.themeMode.name)
        store.putString(KEY_MATERIAL, settings.materialLevel.name)
        store.putString(KEY_DYNAMIC_COLOR, settings.dynamicColor.toString())
        store.putString(KEY_DYNAMIC_BG, settings.dynamicBackground.toString())
        store.putString(KEY_EQ, settings.eqPreset.name)
        store.putString(KEY_ISLAND_LYRICS, settings.islandLyrics.toString())
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
        name?.let { runCatching { enumValueOf<T>(it) }.getOrNull() }

    private fun boolOrNull(raw: String?): Boolean? = raw?.toBooleanStrictOrNull()

    private companion object {
        const val KEY_THEME = "settings.theme"
        const val KEY_MATERIAL = "settings.material"
        const val KEY_DYNAMIC_COLOR = "settings.dynamic_color"
        const val KEY_DYNAMIC_BG = "settings.dynamic_bg"
        const val KEY_EQ = "settings.eq"
        const val KEY_ISLAND_LYRICS = "settings.island_lyrics"
    }
}
