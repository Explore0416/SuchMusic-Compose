package com.suchmusic.compose.player

/**
 * 音频播放最小抽象（P0 用 `android.media.MediaPlayer` 实现，P1 可换 Media3，接口不变）。
 *
 * 全部方法只在主线程调用。
 */
interface AudioPlayer {
    fun setSource(url: String)
    fun prepare(onPrepared: () -> Unit, onError: (String) -> Unit)
    fun start()
    fun pause()
    fun stop()
    fun seekTo(positionMs: Long)
    fun release()

    val positionMs: Long
    val durationMs: Long

    var onCompletion: (() -> Unit)?
    var onError: ((String) -> Unit)?
}
