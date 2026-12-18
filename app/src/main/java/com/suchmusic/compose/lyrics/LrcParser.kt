package com.suchmusic.compose.lyrics

import com.suchmusic.compose.data.model.LyricLine

/**
 * LRC 解析（纯函数，无副作用，可单测）。
 */
object LrcParser {

    /** `[mm:ss]` / `[mm:ss.xx]` / `[mm:ss.xxx]` / `[mm:ss:xx]` */
    private val TIME_TAG = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

    /** 元数据行：`[ti:..]` / `[ar:..]` / `[by:..]` / `[offset:..]` 等 */
    private val META_TAG = Regex("""^\[[a-zA-Z#]+:[^\]]*]$""")

    /**
     * 解析 LRC 文本。
     *
     * - 一行可含多个时间戳（`[00:10.00][01:20.00]副歌`）
     * - 忽略 `[ti:]` / `[ar:]` / `[by:]` / `[offset:]` 等元数据行
     * - 结果按时间升序；空文本行丢弃
     * - 整段没有任何时间戳时，把整段当作单行歌词（首行 timeMs = 0）
     */
    fun parse(lrc: String): List<LyricLine> {
        if (lrc.isBlank()) return emptyList()
        val timed = mutableListOf<LyricLine>()
        val plain = mutableListOf<String>()
        var sawTimestamp = false

        lrc.split('\n').forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            if (META_TAG.matches(line)) return@forEach

            val tags = TIME_TAG.findAll(line).toList()
            if (tags.isEmpty()) {
                plain += line
                return@forEach
            }
            sawTimestamp = true
            val text = TIME_TAG.replace(line, "").trim()
            if (text.isEmpty()) return@forEach
            tags.forEach { match ->
                timed += LyricLine(timeMs = toMillis(match), text = text)
            }
        }

        if (!sawTimestamp) {
            if (plain.isEmpty()) return emptyList()
            return listOf(LyricLine(timeMs = 0L, text = plain.joinToString("\n")))
        }
        return timed.sortedBy { it.timeMs }
    }

    /**
     * 翻译与主歌词按时间戳就近匹配（±300ms）。
     *
     * @return Map<主歌词 timeMs, 译文>
     */
    fun parseTranslation(tlyric: String, main: List<LyricLine>): Map<Long, String> {
        if (tlyric.isBlank() || main.isEmpty()) return emptyMap()
        val translated = parse(tlyric)
        if (translated.isEmpty()) return emptyMap()

        val result = LinkedHashMap<Long, String>()
        var cursor = 0
        main.forEach { line ->
            while (cursor < translated.lastIndex && translated[cursor].timeMs < line.timeMs - TOLERANCE_MS) {
                cursor++
            }
            val candidate = translated[cursor]
            if (kotlin.math.abs(candidate.timeMs - line.timeMs) <= TOLERANCE_MS) {
                result[line.timeMs] = candidate.text
            }
        }
        return result
    }

    private const val TOLERANCE_MS = 300L

    private fun toMillis(match: MatchResult): Long {
        val minutes = match.groupValues[1].toLongOrNull() ?: 0L
        val seconds = match.groupValues[2].toLongOrNull() ?: 0L
        val fraction = match.groupValues[3]
        val millis = when (fraction.length) {
            0 -> 0L
            1 -> (fraction.toLongOrNull() ?: 0L) * 100L
            2 -> (fraction.toLongOrNull() ?: 0L) * 10L
            else -> fraction.take(3).toLongOrNull() ?: 0L
        }
        return minutes * 60_000L + seconds * 1_000L + millis
    }
}
