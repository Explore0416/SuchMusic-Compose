package com.suchmusic.compose.ui.components

/**
 * 把毫秒格式化成 `mm:ss`（ARCH §13.4：时间格式统一这里出）。
 */
fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
