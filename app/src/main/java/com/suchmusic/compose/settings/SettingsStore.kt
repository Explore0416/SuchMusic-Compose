package com.suchmusic.compose.settings

import android.content.Context
import android.util.Log
import com.haooz.nexioui.material.NexioMaterialLevel
import com.suchmusic.compose.data.model.SongSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/**
 * 设置持久化：`SharedPreferences` ⇄ `StateFlow<AppSettings>`。
 *
 * 写入是同步 apply()（内存立即生效，磁盘异步），所以主题/材质改完当帧就生效。
 */
class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    /** 原子更新 + 落盘。 */
    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_state.value)
        if (next == _state.value) return
        _state.value = next
        write(next)
    }

    fun setThemeMode(mode: ThemeMode) = update { it.copy(themeMode = mode) }

    fun setMaterialLevel(level: NexioMaterialLevel) = update { it.copy(materialLevel = level) }

    fun setDynamicColor(enabled: Boolean) = update { it.copy(dynamicColor = enabled) }

    fun setSource(source: SongSource) = update { it.copy(source = source) }

    fun setEqPreset(preset: Int) = update { it.copy(eqPreset = preset) }

    fun setVolumeBoost(boost: Float) = update { it.copy(volumeBoost = boost.coerceIn(1f, 1.5f)) }

    fun setLoggedInNickname(nickname: String?) = update { it.copy(loggedInNickname = nickname) }

    /** 写入搜索历史：去重、置顶、最多 10 条。 */
    fun addSearchHistory(query: String) {
        val keyword = query.trim()
        if (keyword.isEmpty()) return
        update { current ->
            val next = listOf(keyword) + current.searchHistory.filterNot { it.equals(keyword, ignoreCase = true) }
            current.copy(searchHistory = next.take(AppSettings.MAX_HISTORY))
        }
    }

    fun removeSearchHistory(query: String) = update { current ->
        current.copy(searchHistory = current.searchHistory.filterNot { it == query })
    }

    fun clearSearchHistory() = update { it.copy(searchHistory = emptyList()) }

    /** 退出登录：清昵称 + 搜索历史（本地缓存由调用方另行清理）。 */
    fun signOut() = update { it.copy(loggedInNickname = null) }

    private fun read(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, defaults.themeMode.name).orEmpty())
            }.getOrDefault(defaults.themeMode),
            materialLevel = runCatching {
                NexioMaterialLevel.valueOf(
                    prefs.getString(KEY_MATERIAL_LEVEL, defaults.materialLevel.name).orEmpty(),
                )
            }.getOrDefault(defaults.materialLevel),
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, defaults.dynamicColor),
            source = runCatching {
                SongSource.valueOf(prefs.getString(KEY_SOURCE, defaults.source.name).orEmpty())
            }.getOrDefault(defaults.source),
            searchHistory = readHistory(),
            eqPreset = prefs.getInt(KEY_EQ_PRESET, defaults.eqPreset),
            volumeBoost = prefs.getFloat(KEY_VOLUME_BOOST, defaults.volumeBoost),
            loggedInNickname = prefs.getString(KEY_NICKNAME, null),
        )
    }

    private fun write(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_THEME_MODE, settings.themeMode.name)
            .putString(KEY_MATERIAL_LEVEL, settings.materialLevel.name)
            .putBoolean(KEY_DYNAMIC_COLOR, settings.dynamicColor)
            .putString(KEY_SOURCE, settings.source.name)
            .putString(KEY_HISTORY, JSONArray(settings.searchHistory).toString())
            .putInt(KEY_EQ_PRESET, settings.eqPreset)
            .putFloat(KEY_VOLUME_BOOST, settings.volumeBoost)
            .putString(KEY_NICKNAME, settings.loggedInNickname)
            .apply()
    }

    private fun readHistory(): List<String> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val value = array.optString(index).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }.take(AppSettings.MAX_HISTORY)
        }.getOrElse {
            Log.w(TAG, "read history failed", it)
            emptyList()
        }
    }

    private companion object {
        const val TAG = "SuchMusic"
        const val PREFS_NAME = "suchmusic_settings"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_MATERIAL_LEVEL = "material_level"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_SOURCE = "source"
        const val KEY_HISTORY = "search_history"
        const val KEY_EQ_PRESET = "eq_preset"
        const val KEY_VOLUME_BOOST = "volume_boost"
        const val KEY_NICKNAME = "logged_in_nickname"
    }
}
