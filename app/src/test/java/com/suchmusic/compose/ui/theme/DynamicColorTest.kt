package com.suchmusic.compose.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.haooz.nexioui.theme.NexioDarkColorScheme
import com.haooz.nexioui.theme.NexioLightColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicColorTest {

    @Test
    fun `bestOnColor picks black on light and white on dark`() {
        assertEquals(Color.Black, bestOnColor(Color.White))
        assertEquals(Color.White, bestOnColor(Color.Black))
        val blue = Color(0xFF4C5BFF)
        val onBlue = bestOnColor(blue)
        assertTrue(contrastRatio(blue, onBlue) >= 4.5f)
    }

    @Test
    fun `contrast ratio is symmetric and bounded`() {
        val a = Color(0xFF808080)
        val b = Color.White
        assertEquals(contrastRatio(a, b), contrastRatio(b, a), 0.0001f)
        assertEquals(1f, contrastRatio(a, a), 0.0001f)
        assertTrue(contrastRatio(Color.Black, Color.White) >= 20f)
    }

    @Test
    fun `deriveScheme light keeps readable onPrimary and tints containers`() {
        val seed = Color(0xFF2F6BFF)
        val derived = deriveScheme(NexioLightColorScheme, seed, isDark = false)
        assertNotEquals(NexioLightColorScheme.primary, derived.primary)
        assertTrue(contrastRatio(derived.primary, derived.onPrimary) >= 4.5f)
        assertTrue(contrastRatio(derived.primaryContainer, derived.onPrimaryContainer) >= 4.5f)
        assertTrue(contrastRatio(derived.secondary, derived.onSecondary) >= 4.5f)
        assertNotEquals(NexioLightColorScheme.surfaceContainer, derived.surfaceContainer)
    }

    @Test
    fun `deriveScheme dark lightens primary and keeps containers readable`() {
        val seed = Color(0xFF2F6BFF)
        val derived = deriveScheme(NexioDarkColorScheme, seed, isDark = true)
        assertTrue(derived.primary.luminance() > seed.luminance())
        assertTrue(contrastRatio(derived.primary, derived.onPrimary) >= 4.5f)
        assertTrue(contrastRatio(derived.primaryContainer, derived.onPrimaryContainer) >= 4.5f)
        assertTrue(contrastRatio(derived.secondary, derived.onSecondary) >= 4.5f)
    }

    @Test
    fun `deriveScheme only touches accent and container slots`() {
        val seed = Color(0xFFE91E63)
        val derived = deriveScheme(NexioLightColorScheme, seed, isDark = false)
        assertEquals(NexioLightColorScheme.background, derived.background)
        assertEquals(NexioLightColorScheme.surface, derived.surface)
        assertEquals(NexioLightColorScheme.error, derived.error)
        assertEquals(NexioLightColorScheme.onBackground, derived.onBackground)
    }

    @Test
    fun `deriveScheme with grayscale seed still yields readable text colors`() {
        val derived = deriveScheme(NexioDarkColorScheme, Color(0xFF777777), isDark = true)
        assertTrue(contrastRatio(derived.primary, derived.onPrimary) >= 4.5f)
        assertEquals(lerp(Color(0xFF777777), Color.White, 0.28f), derived.primary)
    }
}
