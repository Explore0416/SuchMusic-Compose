package com.suchmusic.compose.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.haooz.nexioui.theme.NexioDarkColorScheme
import com.haooz.nexioui.theme.NexioLightColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicColorTest {

    @Test
    fun deriveScheme_keepsContrastOnPrimaryInLightTheme() {
        val seed = Color(0xFF3482FF)
        val scheme = deriveScheme(NexioLightColorScheme, seed, isDark = false)
        assertTrue(
            "onPrimary 对比度不足: ${contrastRatio(scheme.primary, scheme.onPrimary)}",
            contrastRatio(scheme.primary, scheme.onPrimary) >= 4.5f,
        )
        assertTrue(contrastRatio(scheme.primaryContainer, scheme.onPrimaryContainer) >= 4.5f)
        assertTrue(contrastRatio(scheme.secondary, scheme.onSecondary) >= 4.5f)
    }

    @Test
    fun deriveScheme_keepsContrastInDarkTheme() {
        val seed = Color(0xFF3482FF)
        val scheme = deriveScheme(NexioDarkColorScheme, seed, isDark = true)
        assertTrue(
            "onPrimary 对比度不足: ${contrastRatio(scheme.primary, scheme.onPrimary)}",
            contrastRatio(scheme.primary, scheme.onPrimary) >= 4.5f,
        )
        assertTrue(contrastRatio(scheme.primaryContainer, scheme.onPrimaryContainer) >= 4.5f)
    }

    @Test
    fun deriveScheme_onlyTouchesAccentSlots() {
        val seed = Color(0xFF00C853)
        val base = NexioLightColorScheme
        val scheme = deriveScheme(base, seed, isDark = false)

        assertEquals(base.background, scheme.background)
        assertEquals(base.onSurface, scheme.onSurface)
        assertEquals(base.error, scheme.error)
        assertEquals(base.outline, scheme.outline)
        // 强调色确实变了
        assertTrue(scheme.primary != base.primary)
    }

    @Test
    fun deriveScheme_darkIsBrighterThanLight() {
        val seed = Color(0xFF8000FF)
        val light = deriveScheme(NexioLightColorScheme, seed, isDark = false)
        val dark = deriveScheme(NexioDarkColorScheme, seed, isDark = true)
        assertTrue(dark.primary.luminance() > light.primary.luminance())
    }

    @Test
    fun bestOnColor_alwaysReachesFourPointFive() {
        listOf(0xFF000000, 0xFF3482FF, 0xFFFFFFFF, 0xFF767676, 0xFFFFEB3B).forEach { raw ->
            val background = Color(raw.toInt())
            val onColor = bestOnColor(background)
            assertTrue(
                "背景 $background 对比度不足",
                contrastRatio(background, onColor) >= 4.5f,
            )
        }
    }
}
