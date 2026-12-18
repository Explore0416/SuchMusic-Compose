package com.suchmusic.compose.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.PowerManager
import android.util.Log
import com.suchmusic.compose.data.store.EqPreset

/**
 * `android.media.MediaPlayer` 封装：支持 https 流媒体、本地 content://、音频焦点属性、
 * 缓冲回调与系统 `Equalizer` 均衡器。零第三方依赖。
 */
class MediaPlayerEngine(context: Context) : PlaybackEngine {

    private val appContext = context.applicationContext

    private var player: MediaPlayer? = null
    private var prepared: Boolean = false
    private var equalizer: Equalizer? = null
    private var pendingPreset: EqPreset = EqPreset.Off

    override var callbacks: PlaybackEngine.Callbacks? = null

    override fun prepare(source: String) {
        releasePlayer()
        prepared = false
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            runCatching { mp.setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK) }

            when {
                source.startsWith("content://") -> mp.setDataSource(appContext, Uri.parse(source))
                source.startsWith("file://") -> mp.setDataSource(appContext, Uri.parse(source))
                else -> mp.setDataSource(source)
            }

            mp.setOnPreparedListener { preparedPlayer ->
                if (player !== preparedPlayer) return@setOnPreparedListener
                prepared = true
                val duration = runCatching { preparedPlayer.duration.toLong() }.getOrDefault(0L)
                callbacks?.onPrepared(duration)
            }
            mp.setOnCompletionListener { completed ->
                if (player === completed) callbacks?.onCompletion()
            }
            mp.setOnErrorListener { failed, what, extra ->
                if (player === failed) callbacks?.onError("播放失败（$what/$extra）")
                true
            }
            mp.setOnInfoListener { infoPlayer, what, _ ->
                if (player !== infoPlayer) return@setOnInfoListener false
                when (what) {
                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> callbacks?.onBufferingChanged(true)
                    MediaPlayer.MEDIA_INFO_BUFFERING_END -> callbacks?.onBufferingChanged(false)
                }
                false
            }
            player = mp
            mp.prepareAsync()
        } catch (e: Exception) {
            Log.w(TAG, "prepare failed", e)
            runCatching { mp.release() }
            player = null
            callbacks?.onError("音频地址无法播放")
        }
    }

    override fun play() {
        val mp = player ?: return
        if (!prepared) return
        runCatching { mp.start() }.onFailure { Log.w(TAG, "start failed", it) }
    }

    override fun pause() {
        val mp = player ?: return
        if (!prepared) return
        runCatching { if (mp.isPlaying) mp.pause() }.onFailure { Log.w(TAG, "pause failed", it) }
    }

    override fun stop() {
        val mp = player ?: return
        if (!prepared) return
        runCatching { mp.stop() }.onFailure { Log.w(TAG, "stop failed", it) }
    }

    override fun seekTo(positionMs: Long) {
        val mp = player ?: return
        if (!prepared) return
        runCatching { mp.seekTo(positionMs.coerceAtLeast(0L).toInt()) }
            .onFailure { Log.w(TAG, "seek failed", it) }
    }

    override fun setVolume(volume: Float) {
        val mp = player ?: return
        val v = volume.coerceIn(0f, 1f)
        runCatching { mp.setVolume(v, v) }
    }

    override fun applyEqualizer(preset: EqPreset): Boolean {
        pendingPreset = preset
        if (!prepared || player == null) return true
        return runCatching { applyEqualizerInternal(preset) }.getOrElse {
            Log.w(TAG, "equalizer unavailable", it)
            false
        }
    }

    private fun applyEqualizerInternal(preset: EqPreset): Boolean {
        val sessionId = player?.audioSessionId ?: return false
        if (sessionId == 0) return false

        if (preset == EqPreset.Off) {
            equalizer?.let { eq -> runCatching { eq.enabled = false } }
            return true
        }

        val eq = equalizer ?: Equalizer(0, sessionId).also {
            runCatching { it.enabled = true }
            equalizer = it
        }
        val bands = eq.numberOfBands.toInt().coerceAtLeast(1)
        val range = eq.bandLevelRange // [min, max]，单位 millibel
        val minLevel = range[0].toInt()
        val maxLevel = range[1].toInt()
        val maxDb = maxLevel / 100f
        for (i in 0 until bands) {
            val position = if (bands == 1) 0.5f else i.toFloat() / (bands - 1).toFloat()
            val gainDb = equalizerGain(preset, position).coerceIn(-maxDb, maxDb)
            val level = (gainDb * 1000).toInt().coerceIn(minLevel, maxLevel).toShort()
            eq.setBandLevel(i.toShort(), level)
        }
        eq.enabled = true
        return true
    }

    override fun release() {
        releasePlayer()
        callbacks = null
    }

    override val positionMs: Long
        get() = runCatching { if (prepared) player?.currentPosition?.toLong() ?: 0L else 0L }.getOrDefault(0L)

    override val durationMs: Long
        get() = runCatching { if (prepared) player?.duration?.toLong() ?: 0L else 0L }.getOrDefault(0L)

    private fun releasePlayer() {
        prepared = false
        runCatching { equalizer?.release() }
        equalizer = null
        val mp = player ?: return
        player = null
        runCatching {
            mp.setOnPreparedListener(null)
            mp.setOnCompletionListener(null)
            mp.setOnErrorListener(null)
            mp.setOnInfoListener(null)
            mp.reset()
            mp.release()
        }.onFailure { Log.w(TAG, "release failed", it) }
    }

    companion object {
        private const val TAG = "SuchMusic.Player"

        /**
         * 均衡器预设曲线：x ∈ [0,1] 表示频段从低到高的位置，返回增益 dB。
         * 三个锚点（低 / 中 / 高）线性插值，简单、任何频段数的设备都适用。
         */
        internal fun equalizerGain(preset: EqPreset, x: Float): Float {
            val anchors: Triple<Float, Float, Float> = when (preset) {
                EqPreset.Off -> Triple(0f, 0f, 0f)
                EqPreset.Pop -> Triple(2.5f, 1.0f, 3.0f)
                EqPreset.Rock -> Triple(4.0f, -1.0f, 4.0f)
                EqPreset.Vocal -> Triple(-2.0f, 4.0f, 1.5f)
                EqPreset.Bass -> Triple(6.0f, 0.5f, -1.0f)
            }
            val clamped = x.coerceIn(0f, 1f)
            return if (clamped <= 0.5f) {
                val t = clamped / 0.5f
                anchors.first + (anchors.second - anchors.first) * t
            } else {
                val t = (clamped - 0.5f) / 0.5f
                anchors.second + (anchors.third - anchors.second) * t
            }
        }
    }
}
