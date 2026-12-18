package com.suchmusic.compose.media

import com.suchmusic.compose.data.store.EqPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerCurveTest {

    @Test
    fun `off preset is flat`() {
        for (x in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            assertEquals(0f, MediaPlayerEngine.equalizerGain(EqPreset.Off, x), 0.0001f)
        }
    }

    @Test
    fun `anchors match preset definitions`() {
        assertEquals(2.5f, MediaPlayerEngine.equalizerGain(EqPreset.Pop, 0f), 0.001f)
        assertEquals(1.0f, MediaPlayerEngine.equalizerGain(EqPreset.Pop, 0.5f), 0.001f)
        assertEquals(3.0f, MediaPlayerEngine.equalizerGain(EqPreset.Pop, 1f), 0.001f)
        assertEquals(6.0f, MediaPlayerEngine.equalizerGain(EqPreset.Bass, 0f), 0.001f)
        assertEquals(-1.0f, MediaPlayerEngine.equalizerGain(EqPreset.Bass, 1f), 0.001f)
        assertEquals(4.0f, MediaPlayerEngine.equalizerGain(EqPreset.Vocal, 0.5f), 0.001f)
    }

    @Test
    fun `curve interpolates linearly between anchors`() {
        // 0.25 位于低音锚点与中点之间
        assertEquals((2.5f + 1.0f) / 2f, MediaPlayerEngine.equalizerGain(EqPreset.Pop, 0.25f), 0.001f)
        // 0.75 位于中点与高频锚点之间
        assertEquals((1.0f + 3.0f) / 2f, MediaPlayerEngine.equalizerGain(EqPreset.Pop, 0.75f), 0.001f)
    }

    @Test
    fun `out of range positions are clamped`() {
        assertEquals(MediaPlayerEngine.equalizerGain(EqPreset.Rock, 0f), MediaPlayerEngine.equalizerGain(EqPreset.Rock, -2f), 0.0001f)
        assertEquals(MediaPlayerEngine.equalizerGain(EqPreset.Rock, 1f), MediaPlayerEngine.equalizerGain(EqPreset.Rock, 5f), 0.0001f)
    }

    @Test
    fun `bass preset boosts lows more than highs`() {
        val low = MediaPlayerEngine.equalizerGain(EqPreset.Bass, 0.1f)
        val high = MediaPlayerEngine.equalizerGain(EqPreset.Bass, 0.9f)
        assertTrue(low > high)
    }
}
