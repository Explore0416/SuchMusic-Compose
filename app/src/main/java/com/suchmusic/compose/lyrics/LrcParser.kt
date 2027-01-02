package com.suchmusic.compose.lyrics

import com.suchmusic.compose.model.LyricLine
import com.suchmusic.compose.model.Lyrics

/**
 * LRC 歌词解析（纯函数）。
 *
 * 支持：
 * - 一行多个时间标签 `[00:12.00][01:20.00]歌词`
 * - `[mm:ss]` / `[mm:ss.xx]` / `[mm:ss.xxx]` / `[mm:ss:xx]`
 * - `[offset:±ms]`（正值表示歌词提前显示）
 * - 增强 LRC 的行内字级标签 `<00:12.34>` / `<0,120>` 会被剥离
 * - 翻译 LRC 与原文按时间戳配对（精确 ±40ms，兜底最近 800ms 内）
 */
object LrcParser {

    private val TIME_TAG = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val META_TAG = Regex("""^\[(ti|ar|al|by|offset|length|re|ve|au):(.*)]$""", RegexOption.IGNORE_CASE)
    private val WORD_TAG = Regex("""<\d+:\d+(?:[.:]\d+)?>|<\d+,\d+>""")
    private val OFFSET_TAG = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)

    fun parse(lrc: String, translation: String? = null): Lyrics {
        if (lrc.isBlank()) return Lyrics.Empty
        val offset = detectOffset(lrc)
        val main = parseLines(lrc, offset)
        if (main.isEmpty()) return Lyrics.Empty
        val trans = if (translation.isNullOrBlank()) emptyList() else parseLines(translation, detectOffset(translation))
        val lines = if (trans.isEmpty()) {
            main.map { LyricLine(it.timeMs, it.text) }
        } else {
            val transMap = trans.associate { it.timeMs to it.text }
            main.map { entry ->
                val paired = transMap[entry.timeMs]
                    ?: trans.minByOrNull { kotlin.math.abs(it.timeMs - entry.timeMs) }
                        ?.takeIf { kotlin.math.abs(it.timeMs - entry.timeMs) <= 800L }
                        ?.text
                LyricLine(entry.timeMs, entry.text, paired)
            }
        }
        return Lyrics(lines = lines, hasTranslation = lines.any { it.translation != null })
    }

    /** 单独解析一轨，返回按时间升序、同时间同文本去重的行列表。 */
    internal fun parseLines(text: String, offsetMs: Long = 0L): List<TimedText> {
        val result = ArrayList<TimedText>()
        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith('{') && line.endsWith('}')) return@forEach
            if (META_TAG.matches(line)) return@forEach
            val matches = TIME_TAG.findAll(line).toList()
            if (matches.isEmpty()) return@forEach
            // 只认行首连续的时间标签（一行多时间戳），正文里出现的方括号不算
            val tags = ArrayList<MatchResult>()
            var cursor = 0
            for (match in matches) {
                if (match.range.first < cursor) continue
                if (match.range.first > cursor && line.substring(cursor, match.range.first).isNotBlank()) break
                tags.add(match)
                cursor = match.range.last + 1
            }
            if (tags.isEmpty()) return@forEach

            val content = WORD_TAG.replace(line.substring(cursor), "").trim()
            if (content.isEmpty() || (content.startsWith('{') && content.endsWith('}'))) return@forEach

            for (tag in tags) {
                val time = parseTimestamp(tag)?.let { (it - offsetMs).coerceAtLeast(0L) } ?: continue
                result.add(TimedText(time, content))
            }
        }
        return result
            .sortedWith(compareBy({ it.timeMs }, { it.text }))
            .distinctBy { it.timeMs to it.text }
    }

    private fun detectOffset(text: String): Long =
        OFFSET_TAG.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L

    private fun parseTimestamp(match: MatchResult): Long? {
        val minutes = match.groupValues[1].toLongOrNull() ?: return null
        val seconds = match.groupValues[2].toLongOrNull() ?: return null
        val fractionRaw = match.groupValues[3]
        val millis = when (fractionRaw.length) {
            0 -> 0L
            1 -> fractionRaw.toLong() * 100L
            2 -> fractionRaw.toLong() * 10L
            else -> fractionRaw.take(3).toLong()
        }
        return (minutes * 60_000L) + (seconds * 1_000L) + millis
    }

    internal data class TimedText(val timeMs: Long, val text: String)
}
