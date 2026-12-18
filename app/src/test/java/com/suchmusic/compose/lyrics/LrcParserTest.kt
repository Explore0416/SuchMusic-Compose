package com.suchmusic.compose.lyrics

import com.suchmusic.compose.data.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parse_handlesTwoAndThreeDigitMillis() {
        val lrc = """
            [00:37.2]第一行
            [00:37.229]第二行
            [01:02.30]第三行
        """.trimIndent()
        val lines = LrcParser.parse(lrc)
        assertEquals(3, lines.size)
        assertEquals(37_200L, lines[0].timeMs)
        assertEquals("第一行", lines[0].text)
        assertEquals(37_229L, lines[1].timeMs)
        assertEquals(62_300L, lines[2].timeMs)
    }

    @Test
    fun parse_supportsColonMillis() {
        val lines = LrcParser.parse("[00:07:50]冒号毫秒")
        assertEquals(1, lines.size)
        assertEquals(7_500L, lines[0].timeMs)
    }

    @Test
    fun parse_handlesMultipleTimestampsOnOneLine() {
        val lines = LrcParser.parse("[00:10.00][01:20.50]副歌重复")
        assertEquals(2, lines.size)
        assertEquals(10_000L, lines[0].timeMs)
        assertEquals(80_500L, lines[1].timeMs)
        assertEquals("副歌重复", lines[0].text)
        assertEquals("副歌重复", lines[1].text)
    }

    @Test
    fun parse_ignoresMetadataLines() {
        val lrc = """
            [ti:测试歌曲]
            [ar:测试歌手]
            [by:suchmusic]
            [offset:500]
            [00:01.00]正文
        """.trimIndent()
        val lines = LrcParser.parse(lrc)
        assertEquals(1, lines.size)
        assertEquals("正文", lines[0].text)
    }

    @Test
    fun parse_sortsByTimeAndDropsEmptyLines() {
        val lrc = """
            [00:20.00]后面
            [00:05.00]前面

            [00:30.00]
        """.trimIndent()
        val lines = LrcParser.parse(lrc)
        assertEquals(2, lines.size)
        assertEquals("前面", lines[0].text)
        assertEquals("后面", lines[1].text)
    }

    @Test
    fun parse_plainTextBecomesSingleLineAtZero() {
        val lines = LrcParser.parse("没有时间戳的歌词\n第二行")
        assertEquals(1, lines.size)
        assertEquals(0L, lines[0].timeMs)
        assertTrue(lines[0].text.contains("第二行"))
    }

    @Test
    fun parse_blankReturnsEmpty() {
        assertTrue(LrcParser.parse("  ").isEmpty())
    }

    @Test
    fun parseTranslation_matchesWithinTolerance() {
        val main = listOf(
            LyricLine(1_000L, "hello"),
            LyricLine(5_000L, "world"),
        )
        val tlyric = """
            [00:01.20]你好
            [00:05.00]世界
        """.trimIndent()
        val translated = LrcParser.parseTranslation(tlyric, main)
        assertEquals("你好", translated[1_000L])
        assertEquals("世界", translated[5_000L])
    }

    @Test
    fun parseTranslation_ignoresFarTimestamps() {
        val main = listOf(LyricLine(1_000L, "hello"))
        val translated = LrcParser.parseTranslation("[00:09.00]太远了", main)
        assertTrue(translated.isEmpty())
    }
}
