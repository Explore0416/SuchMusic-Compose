package com.suchmusic.compose.data.store

import com.suchmusic.compose.model.Source
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 当前音乐音源与失败回退开关（持久化在本地）。 */
class SourceSettings(private val store: KeyValueStore) {

    private val _current = MutableStateFlow(readSource())
    val current: StateFlow<Source> = _current.asStateFlow()

    private val _fallbackEnabled = MutableStateFlow(store.getString(KEY_FALLBACK) != "0")
    val fallbackEnabled: StateFlow<Boolean> = _fallbackEnabled.asStateFlow()

    fun setCurrent(source: Source) {
        if (source == Source.Local) return
        _current.value = source
        store.putString(KEY_SOURCE, source.id)
    }

    fun setFallbackEnabled(enabled: Boolean) {
        _fallbackEnabled.value = enabled
        store.putString(KEY_FALLBACK, if (enabled) "1" else "0")
    }

    private fun readSource(): Source {
        val raw = store.getString(KEY_SOURCE)
        return Source.fromId(raw).let { if (it == Source.Local) Source.Netease else it }
    }

    private companion object {
        const val KEY_SOURCE = "source.current"
        const val KEY_FALLBACK = "source.fallback"
    }
}
