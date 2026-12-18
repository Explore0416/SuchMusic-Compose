package com.suchmusic.compose.player

import com.suchmusic.compose.data.model.Lyrics
import com.suchmusic.compose.data.model.Song

/** 播放模式。 */
enum class PlayMode(val label: String) {
    Sequential("顺序播放"),
    RepeatAll("列表循环"),
    RepeatOne("单曲循环"),
    Shuffle("随机播放"),
}

/** 播放器对外状态（唯一真相源，UI 只读）。 */
data class PlayerState(
    val current: Song? = null,
    val queue: List<Song> = emptyList(),
    val index: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val mode: PlayMode = PlayMode.Sequential,
    val lyrics: Lyrics = Lyrics.Empty,
    val error: String? = null,
) {
    val hasSong: Boolean get() = current != null

    val progress: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}
