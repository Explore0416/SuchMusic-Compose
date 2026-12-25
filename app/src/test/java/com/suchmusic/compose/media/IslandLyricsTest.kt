package com.suchmusic.compose.media

import com.suchmusic.compose.model.LyricLine
import com.suchmusic.compose.model.Lyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IslandLyricsTest {

    private val lyrics = Lyrics(
        lines = listOf(
            LyricLine(1_000L, "晴天"),
            LyricLine(5_000L, "故事的小黄花", "The little yellow flower"),
            LyricLine(9_000L, "从出生那年就飘着", "这是一句特别特别长的翻译用来验证超过合并阈值时只显示原文"),
            LyricLine(13_000L, "   "),
            LyricLine(17_000L, "吹着前奏望着天空", "The prelude blows"),
        ),
        hasTranslation = true,
    )

    @Test
    fun `detects mainstream Chinese brands`() {
        assertEquals(IslandBrand.Xiaomi, IslandLyrics.detectBrand("Xiaomi", "Xiaomi"))
        assertEquals(IslandBrand.Xiaomi, IslandLyrics.detectBrand("Redmi", "Redmi"))
        assertEquals(IslandBrand.Vivo, IslandLyrics.detectBrand("vivo", "vivo"))
        assertEquals(IslandBrand.Oppo, IslandLyrics.detectBrand("OPPO", "OPPO"))
        assertEquals(IslandBrand.Oppo, IslandLyrics.detectBrand("OnePlus", "OnePlus"))
        assertEquals(IslandBrand.Honor, IslandLyrics.detectBrand("HONOR", "HONOR"))
        assertEquals(IslandBrand.Huawei, IslandLyrics.detectBrand("HUAWEI", "HUAWEI"))
        assertEquals(IslandBrand.Generic, IslandLyrics.detectBrand("Google", "google"))
        assertEquals(IslandBrand.Generic, IslandLyrics.detectBrand(null, null))
    }

    @Test
    fun `returns null before first line and on blank or empty lyrics`() {
        assertNull(IslandLyrics.currentLine(lyrics, 0L))
        assertNull(IslandLyrics.currentLine(lyrics, 500L))
        assertNull(IslandLyrics.currentLine(lyrics, 13_500L))
        assertNull(IslandLyrics.currentLine(Lyrics.Empty, 10_000L))
    }

    @Test
    fun `shows original line and merges short translation`() {
        assertEquals("晴天", IslandLyrics.currentLine(lyrics, 1_500L))
        assertEquals("故事的小黄花 · The little yellow flower", IslandLyrics.currentLine(lyrics, 5_000L))
    }

    @Test
    fun `drops translation when combined text would be too long`() {
        assertEquals("从出生那年就飘着", IslandLyrics.currentLine(lyrics, 9_500L))
    }

    @Test
    fun `translation equal to original is not duplicated`() {
        val same = Lyrics(listOf(LyricLine(1_000L, "晴天", "晴天")))
        assertEquals("晴天", IslandLyrics.currentLine(same, 2_000L))
    }
}
