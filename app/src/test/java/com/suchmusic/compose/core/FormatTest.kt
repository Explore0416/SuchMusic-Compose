package com.suchmusic.compose.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test
    fun `formats durations under and over an hour`() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("0:00", formatDuration(-100L))
        assertEquals("0:09", formatDuration(9_999L))
        assertEquals("1:01", formatDuration(61_000L))
        assertEquals("59:59", formatDuration(3_599_000L))
        assertEquals("1:00:00", formatDuration(3_600_000L))
        assertEquals("1:02:03", formatDuration(3_723_000L))
    }

    @Test
    fun `formats counts with chinese units`() {
        assertEquals("0", formatCount(0))
        assertEquals("9999", formatCount(9_999))
        assertEquals("1万", formatCount(10_000))
        assertEquals("1.2万", formatCount(12_345))
        assertEquals("1亿", formatCount(100_000_000))
        assertEquals("2.5亿", formatCount(250_000_000))
    }

    @Test
    fun `formats bytes`() {
        assertEquals("0 B", formatBytes(0))
        assertEquals("512 B", formatBytes(512))
        assertEquals("1.0 KB", formatBytes(1024))
        assertEquals("1.5 MB", formatBytes(1024 * 1024 * 3 / 2))
        assertEquals("2.0 GB", formatBytes(2L * 1024 * 1024 * 1024))
    }

    @Test
    fun `greeting by hour covers all day parts`() {
        assertEquals("早上好", greetingByHour(5))
        assertEquals("早上好", greetingByHour(10))
        assertEquals("中午好", greetingByHour(11))
        assertEquals("中午好", greetingByHour(13))
        assertEquals("下午好", greetingByHour(14))
        assertEquals("下午好", greetingByHour(17))
        assertEquals("晚上好", greetingByHour(18))
        assertEquals("晚上好", greetingByHour(22))
        assertEquals("夜深了，听点轻的", greetingByHour(23))
        assertEquals("夜深了，听点轻的", greetingByHour(2))
    }
}
