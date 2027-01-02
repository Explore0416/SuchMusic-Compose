package com.suchmusic.compose.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun `parses basic timestamps and sorts by time`() {
        val lrc = """
            [00:20.00]第二句
            [00:10.00]第一句
            [00:30.50]第三句
        """.trimIndent()
        val lyrics = LrcParser.parse(lrc)
        assertEquals(3, lyrics.lines.size)
        assertEquals(10_000L, lyrics.lines[0].timeMs)
        assertEquals("第一句", lyrics.lines[0].text)
        assertEquals(20_000L, lyrics.lines[1].timeMs)
        assertEquals(30_500L, lyrics.lines[2].timeMs)
        assertFalse(lyrics.hasTranslation)
    }

    @Test
    fun `expands multiple timestamps on one line`() {
        val lyrics = LrcParser.parse("[00:01.00][00:11.00]副歌")
        assertEquals(listOf(1_000L, 11_000L), lyrics.lines.map { it.timeMs })
        assertEquals(listOf("副歌", "副歌"), lyrics.lines.map { it.text })
    }

    @Test
    fun `supports fraction with 1 2 3 digits and colon separator`() {
        val lyrics = LrcParser.parse(
            """
            [00:01.5]a
            [00:02.05]b
            [00:03.123]c
            [00:04:25]d
            [00:05]e
            """.trimIndent(),
        )
        assertEquals(listOf(1_500L, 2_050L, 3_123L, 4_250L, 5_000L), lyrics.lines.map { it.timeMs })
        assertEquals(listOf("a", "b", "c", "d", "e"), lyrics.lines.map { it.text })
    }

    @Test
    fun `ignores metadata tags and empty timed lines`() {
        val lrc = """
            [ti:晴天]
            [ar:周杰伦]
            [al:叶惠美]
            [by:someone]
            [00:00.000]
            [00:01.000]  作词 : 周杰伦
            [00:02.000]
        """.trimIndent()
        val lyrics = LrcParser.parse(lrc)
        assertEquals(1, lyrics.lines.size)
        assertEquals("作词 : 周杰伦", lyrics.lines[0].text)
        assertEquals(1_000L, lyrics.lines[0].timeMs)
    }

    @Test
    fun `strips enhanced lrc word tags`() {
        val lrc = "[00:10.00]<00:10.00>Hello <00:10.50>world<10,20>"
        val lyrics = LrcParser.parse(lrc)
        assertEquals(1, lyrics.lines.size)
        assertEquals("Hello world", lyrics.lines[0].text)
    }

    @Test
    fun `positive offset makes lyrics appear earlier and clamps to zero`() {
        val lrc = "[offset:500]\n[00:01.00]a\n[00:00.20]b"
        val lyrics = LrcParser.parse(lrc)
        assertEquals(0L, lyrics.lines[0].timeMs)
        assertEquals("b", lyrics.lines[0].text)
        assertEquals(500L, lyrics.lines[1].timeMs)
        assertEquals("a", lyrics.lines[1].text)
    }

    @Test
    fun `negative offset delays lyrics`() {
        val lyrics = LrcParser.parse("[offset:-300]\n[00:01.00]a")
        assertEquals(1_300L, lyrics.lines.single().timeMs)
    }

    @Test
    fun `pairs translation by exact time then nearest within 800ms`() {
        val lrc = """
            [00:01.00]one
            [00:05.00]two
            [00:12.00]three
        """.trimIndent()
        val tr = """
            [00:01.02]一
            [00:04.60]二
            [00:20.00]too far
        """.trimIndent()
        val lyrics = LrcParser.parse(lrc, tr)
        assertTrue(lyrics.hasTranslation)
        assertEquals("一", lyrics.lines[0].translation)
        assertEquals("二", lyrics.lines[1].translation)
        // 12.00 与 20.00 相差 8s，超出 800ms 容差，不配对
        assertEquals(null, lyrics.lines[2].translation)
    }

    @Test
    fun `blank translation text is ignored`() {
        val lrc = "[00:01.00]hello"
        val tr = "[00:01.00]\n[00:02.00]"
        val lyrics = LrcParser.parse(lrc, tr)
        assertFalse(lyrics.hasTranslation)
        assertEquals(null, lyrics.lines.single().translation)
    }

    @Test
    fun `deduplicates identical time and text`() {
        val lyrics = LrcParser.parse("[00:01.00]same\n[00:01.00]same\n[00:01.00]other")
        assertEquals(2, lyrics.lines.size)
        assertEquals(listOf("other", "same"), lyrics.lines.map { it.text }) // 同时间按文本排序
    }

    @Test
    fun `empty or lyricless input returns Empty`() {
        assertTrue(LrcParser.parse("").isEmpty)
        assertTrue(LrcParser.parse("[ti:纯音乐]\n[ar:none]").isEmpty)
        assertTrue(LrcParser.parse("   \n\n").isEmpty)
    }

    @Test
    fun `indexAt uses binary search across boundaries`() {
        val lyrics = LrcParser.parse("[00:01.00]a\n[00:03.00]b\n[00:05.00]c")
        assertEquals(-1, lyrics.indexAt(0L))
        assertEquals(-1, lyrics.indexAt(999L))
        assertEquals(0, lyrics.indexAt(1_000L))
        assertEquals(0, lyrics.indexAt(2_999L))
        assertEquals(1, lyrics.indexAt(3_000L))
        assertEquals(2, lyrics.indexAt(99_000L))
    }

    @Test
    fun `indexAt on empty lyrics returns minus one`() {
        assertEquals(-1, com.suchmusic.compose.model.Lyrics.Empty.indexAt(1000L))
    }

    @Test
    fun `ignores netease v1 json metadata lines`() {
        val lrc = """
            {"t":0,"c":[{"tx":"作词: "},{"tx":"方文山"}]}
            {"t":1000,"c":[{"tx":"作曲: "},{"tx":"周杰伦"}]}
            [00:12.00]故事的小黄花
        """.trimIndent()
        val lyrics = LrcParser.parse(lrc)
        assertEquals(1, lyrics.lines.size)
        assertEquals("故事的小黄花", lyrics.lines.single().text)
        assertEquals(12_000L, lyrics.lines.single().timeMs)
    }
}
