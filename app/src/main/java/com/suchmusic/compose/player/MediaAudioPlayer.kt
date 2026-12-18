package com.suchmusic.compose.player

import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log

/**
 * [AudioPlayer] 的 `MediaPlayer` 实现：支持 https 流式 mp3、`prepareAsync`、`seekTo`。
 */
class MediaAudioPlayer : AudioPlayer {

    private var player: MediaPlayer? = null
    private var prepared: Boolean = false

    override var onCompletion: (() -> Unit)? = null
    override var onError: ((String) -> Unit)? = null

    override fun setSource(url: String) {
        releaseCurrent()
        prepared = false
        val created = MediaPlayer()
        try {
            @Suppress("DEPRECATION")
            created.setAudioStreamType(AudioManager.STREAM_MUSIC)
            created.setOnCompletionListener { onCompletion?.invoke() }
            created.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                onError?.invoke("播放出错（$what/$extra）")
                true
            }
            created.setDataSource(url)
            player = created
        } catch (e: Exception) {
            Log.w(TAG, "setSource failed: $url", e)
            runCatching { created.release() }
            player = null
            onError?.invoke("音频地址无效")
        }
    }

    override fun prepare(onPrepared: () -> Unit, onError: (String) -> Unit) {
        val current = player
        if (current == null) {
            onError("播放器未初始化")
            return
        }
        try {
            current.setOnPreparedListener {
                prepared = true
                onPrepared()
            }
            current.prepareAsync()
        } catch (e: Exception) {
            Log.w(TAG, "prepare failed", e)
            onError("准备失败：${e.message}")
        }
    }

    override fun start() {
        runCatching { if (prepared) player?.start() }
            .onFailure { Log.w(TAG, "start failed", it) }
    }

    override fun pause() {
        runCatching { if (prepared) player?.pause() }
            .onFailure { Log.w(TAG, "pause failed", it) }
    }

    override fun stop() {
        runCatching {
            if (prepared) player?.stop()
            prepared = false
        }.onFailure { Log.w(TAG, "stop failed", it) }
    }

    override fun seekTo(positionMs: Long) {
        runCatching {
            if (prepared) player?.seekTo(positionMs.coerceAtLeast(0L).toInt())
        }.onFailure { Log.w(TAG, "seekTo failed", it) }
    }

    override fun release() {
        releaseCurrent()
        prepared = false
    }

    override val positionMs: Long
        get() = runCatching { if (prepared) player?.currentPosition?.toLong() ?: 0L else 0L }
            .getOrDefault(0L)

    override val durationMs: Long
        get() = runCatching { if (prepared) player?.duration?.toLong() ?: 0L else 0L }
            .getOrDefault(0L)

    private fun releaseCurrent() {
        val current = player ?: return
        player = null
        runCatching {
            current.setOnCompletionListener(null)
            current.setOnPreparedListener(null)
            current.reset()
            current.release()
        }.onFailure { Log.w(TAG, "release failed", it) }
    }

    private companion object {
        const val TAG = "SuchMusic"
    }
}
