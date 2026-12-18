package com.suchmusic.compose.media

import com.suchmusic.compose.data.store.EqPreset
import com.suchmusic.compose.model.Lyrics
import com.suchmusic.compose.model.PlayMode
import com.suchmusic.compose.model.Song

/**
 * 播放器对 UI 暴露的全部状态。
 *
 * 注意：**不包含当前进度**。进度单独走 `PlayerController.progress`，
 * 只有进度条、时间文本、歌词高亮这几个小节点订阅它，避免 200ms 一次的整页重组。
 */
data class PlayerState(
    val current: Song? = null,
    val queue: List<Song> = emptyList(),
    val index: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val durationMs: Long = 0L,
    val mode: PlayMode = PlayMode.RepeatAll,
    val lyrics: Lyrics = Lyrics.Empty,
    val lyricsLoading: Boolean = false,
    val error: String? = null,
    /** 均衡器是否可用：null 尚未探测 / true 可用 / false 设备不支持 */
    val eqSupported: Boolean? = null,
) {
    val hasSong: Boolean get() = current != null
}

/** 底层音频引擎抽象（正式实现：`MediaPlayerEngine`；单测：假引擎）。 */
interface PlaybackEngine {

    interface Callbacks {
        fun onPrepared(durationMs: Long)
        fun onCompletion()
        fun onError(message: String)
        fun onBufferingChanged(buffering: Boolean)
    }

    var callbacks: Callbacks?

    /** 准备音源（在线 https 地址或本地 `content://`）。完成后回调 [Callbacks.onPrepared]。 */
    fun prepare(source: String)

    fun play()

    fun pause()

    fun stop()

    fun seekTo(positionMs: Long)

    fun setVolume(volume: Float)

    /**
     * 应用均衡器预设。返回 false 表示设备/音频会话不支持。
     * 未准备完成时先记住预设，准备完成后由实现自动套用。
     */
    fun applyEqualizer(preset: EqPreset): Boolean

    fun release()

    val positionMs: Long
    val durationMs: Long
}
