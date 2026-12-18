package com.suchmusic.compose.data.model

/** 一行歌词。 */
data class LyricLine(val timeMs: Long, val text: String)

/** 解析后的歌词（原文 + 可选的翻译映射）。 */
data class Lyrics(
    val lines: List<LyricLine> = emptyList(),
    val translated: Map<Long, String> = emptyMap(),
) {
    val isEmpty: Boolean get() = lines.isEmpty()

    /**
     * 当前时间落在第几行（无歌词返回 -1）。
     *
     * 二分查找，滚动时按 250ms 调用不心疼。
     */
    fun indexAt(positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var answer = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                answer = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return answer
    }

    companion object {
        val Empty = Lyrics()
    }
}
