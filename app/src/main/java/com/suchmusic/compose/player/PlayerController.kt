package com.suchmusic.compose.player

import com.suchmusic.compose.data.model.Lyrics
import com.suchmusic.compose.data.model.Song
import kotlinx.coroutines.flow.StateFlow

/**
 * 播放控制器。跨页面存在，状态用 `StateFlow` 暴露。
 */
interface PlayerController {
    val state: StateFlow<PlayerState>

    fun playQueue(songs: List<Song>, startIndex: Int)

    fun toggle()

    fun playNext()

    fun playPrevious()

    fun seekTo(positionMs: Long)

    fun setMode(mode: PlayMode)

    fun removeAt(index: Int)

    fun clearQueue()

    fun release()

    /** 歌词搜索弹层「替换当前歌词」用（ARCH 之外的小扩展，见 DEV-NOTES）。 */
    fun overrideLyrics(lyrics: Lyrics)
}
