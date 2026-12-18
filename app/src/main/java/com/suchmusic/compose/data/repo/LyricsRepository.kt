package com.suchmusic.compose.data.repo

import android.util.Log
import com.suchmusic.compose.data.api.GdStudioApi
import com.suchmusic.compose.data.api.NeteaseApi
import com.suchmusic.compose.data.model.Lyrics
import com.suchmusic.compose.data.model.Song
import com.suchmusic.compose.lyrics.LrcParser
import kotlin.coroutines.cancellation.CancellationException

/** 歌词搜索弹层的一条候选。 */
data class LyricPick(
    val song: Song,
    val lyrics: Lyrics,
    /** 命中行的预览文本 */
    val preview: String,
)

/**
 * 歌词获取 + 本地歌词库搜索。
 *
 * 内存里保留最近取过的歌词（上限 60 首），`LyricPickerSheet` 直接在这里搜，
 * 不落盘（P0 约定：重启重新拉）。
 */
class LyricsRepository(
    private val api: NeteaseApi,
    private val mirror: GdStudioApi,
    private val maxCached: Int = 60,
) {
    private val cache = LinkedHashMap<String, Pair<Song, Lyrics>>()

    /** 取歌词：网易云 → 镜像兜底；结果写入本地库。 */
    suspend fun fetch(song: Song): Result<Lyrics> {
        cache[song.key]?.let { (_, lyrics) -> return Result.success(lyrics) }
        if (song.id.isEmpty()) return Result.failure(IllegalArgumentException("歌曲 id 为空"))

        val primary = runCatchingCancellable { api.lyricText(song.id) }
        primary.getOrNull()?.let { (lrc, tlyric) ->
            val parsed = build(lrc, tlyric)
            if (!parsed.isEmpty) {
                remember(song, parsed)
                return Result.success(parsed)
            }
        }
        primary.exceptionOrNull()?.let { Log.w(TAG, "lyric api failed for ${song.key}", it) }

        val fallback = runCatchingCancellable { mirror.lyric(song.id) }
        fallback.getOrNull()?.let { lrc ->
            val parsed = build(lrc, null)
            if (!parsed.isEmpty) {
                remember(song, parsed)
                return Result.success(parsed)
            }
        }
        return Result.failure(IllegalStateException("暂无歌词"))
    }

    /** 记录到本地歌词库（播放页/弹层共用）。 */
    fun remember(song: Song, lyrics: Lyrics) {
        if (song.id.isEmpty() || lyrics.isEmpty) return
        cache.remove(song.key)
        cache[song.key] = song to lyrics
        while (cache.size > maxCached) {
            val oldest = cache.keys.firstOrNull() ?: break
            cache.remove(oldest)
        }
    }

    /** 本地歌词库搜索：匹配歌名 / 歌手 / 歌词正文。 */
    fun searchLocal(query: String): List<LyricPick> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return cache.values.mapNotNull { (song, lyrics) ->
            val hit = lyrics.lines.firstOrNull { it.text.contains(q, ignoreCase = true) }
            when {
                hit != null -> LyricPick(song, lyrics, hit.text)
                song.name.contains(q, ignoreCase = true) ->
                    LyricPick(song, lyrics, lyrics.lines.firstOrNull()?.text.orEmpty())
                song.artist.contains(q, ignoreCase = true) ->
                    LyricPick(song, lyrics, lyrics.lines.firstOrNull()?.text.orEmpty())
                else -> null
            }
        }
    }

    /** 本地歌词库全部条目（默认列表）。 */
    fun cachedPicks(): List<LyricPick> = cache.values.map { (song, lyrics) ->
        LyricPick(song, lyrics, lyrics.lines.firstOrNull()?.text.orEmpty())
    }

    private fun build(lrc: String, tlyric: String?): Lyrics {
        val lines = LrcParser.parse(lrc)
        if (lines.isEmpty()) return Lyrics.Empty
        val translated = if (tlyric.isNullOrBlank()) emptyMap() else LrcParser.parseTranslation(tlyric, lines)
        return Lyrics(lines = lines, translated = translated)
    }

    private suspend fun <T> runCatchingCancellable(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private companion object {
        const val TAG = "SuchMusic"
    }
}
