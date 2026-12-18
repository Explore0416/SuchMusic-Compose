package com.suchmusic.compose.data.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStoreTest {

    @Test
    fun `defaults are sane`() {
        val settings = SettingsStore(MemoryKeyValueStore()).state.value
        assertEquals(ThemeMode.System, settings.themeMode)
        assertEquals(MaterialLevel.Liquid, settings.materialLevel)
        assertTrue(settings.dynamicColor)
        assertTrue(settings.dynamicBackground)
        assertEquals(EqPreset.Off, settings.eqPreset)
    }

    @Test
    fun `setters update state and persist across reload`() {
        val kv = MemoryKeyValueStore()
        val store = SettingsStore(kv)
        store.setThemeMode(ThemeMode.Dark)
        store.setMaterialLevel(MaterialLevel.Frosted)
        store.setDynamicColor(false)
        store.setDynamicBackground(false)
        store.setEqPreset(EqPreset.Bass)

        val reloaded = SettingsStore(kv).state.value
        assertEquals(ThemeMode.Dark, reloaded.themeMode)
        assertEquals(MaterialLevel.Frosted, reloaded.materialLevel)
        assertFalse(reloaded.dynamicColor)
        assertFalse(reloaded.dynamicBackground)
        assertEquals(EqPreset.Bass, reloaded.eqPreset)
    }

    @Test
    fun `invalid persisted values fall back to defaults`() {
        val kv = MemoryKeyValueStore()
        kv.putString("settings.theme", "Neon")
        kv.putString("settings.material", "Glass")
        kv.putString("settings.dynamic_color", "maybe")
        kv.putString("settings.eq", "Metal")
        val settings = SettingsStore(kv).state.value
        assertEquals(ThemeMode.System, settings.themeMode)
        assertEquals(MaterialLevel.Liquid, settings.materialLevel)
        assertTrue(settings.dynamicColor)
        assertEquals(EqPreset.Off, settings.eqPreset)
    }

    @Test
    fun `state flow emits every change`() {
        val store = SettingsStore(MemoryKeyValueStore())
        val seen = mutableListOf<AppSettings>()
        seen += store.state.value
        store.setEqPreset(EqPreset.Rock)
        seen += store.state.value
        assertEquals(EqPreset.Rock, seen.last().eqPreset)
        assertEquals(2, seen.size)
    }
}
