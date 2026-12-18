package com.suchmusic.compose.core

import java.util.Locale

/** 毫秒 → `m:ss` / `h:mm:ss`。 */
fun formatDuration(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}

/** 播放量 / 收藏量等计数 → 中文习惯的 `万` / `亿`。 */
fun formatCount(count: Long): String {
    if (count < 0) return "0"
    return when {
        count >= 100_000_000L -> trimZero(count / 100_000_000.0) + "亿"
        count >= 10_000L -> trimZero(count / 10_000.0) + "万"
        else -> count.toString()
    }
}

private fun trimZero(value: Double): String =
    String.format(Locale.ROOT, "%.1f", value).removeSuffix(".0")

/** 按当前时段给一句问候。 */
fun greetingByHour(hour: Int): String = when (hour) {
    in 5..10 -> "早上好"
    in 11..13 -> "中午好"
    in 14..17 -> "下午好"
    in 18..22 -> "晚上好"
    else -> "夜深了，听点轻的"
}

/** 字节数 → 易读大小（缓存展示用）。 */
fun formatBytes(bytes: Long): String {
    val value = bytes.coerceAtLeast(0L)
    return when {
        value >= 1024L * 1024L * 1024L -> String.format(Locale.ROOT, "%.1f GB", value / 1073741824.0)
        value >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", value / 1048576.0)
        value >= 1024L -> String.format(Locale.ROOT, "%.1f KB", value / 1024.0)
        else -> "$value B"
    }
}
