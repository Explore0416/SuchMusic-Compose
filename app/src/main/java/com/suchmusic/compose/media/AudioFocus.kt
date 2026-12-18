package com.suchmusic.compose.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

enum class FocusEvent { Gain, Loss, LossTransient, Duck }

/** 音频焦点抽象（单测可替换为假实现）。 */
interface AudioFocus {
    var onEvent: ((FocusEvent) -> Unit)?
    fun request(): Boolean
    fun abandon()
}

/** Android O+ 的 `AudioFocusRequest` 实现。 */
class AndroidAudioFocus(context: Context) : AudioFocus {

    private val audioManager = context.applicationContext.getSystemService(AudioManager::class.java)
    private var activeRequest: AudioFocusRequest? = null

    override var onEvent: ((FocusEvent) -> Unit)? = null

    override fun request(): Boolean {
        val manager = audioManager ?: return false
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { change ->
                val event = when (change) {
                    AudioManager.AUDIOFOCUS_GAIN -> FocusEvent.Gain
                    AudioManager.AUDIOFOCUS_LOSS -> FocusEvent.Loss
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> FocusEvent.LossTransient
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> FocusEvent.Duck
                    else -> null
                }
                if (event != null) onEvent?.invoke(event)
            }
            .build()
        activeRequest = request
        return manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    override fun abandon() {
        val manager = audioManager ?: return
        activeRequest?.let { manager.abandonAudioFocusRequest(it) }
        activeRequest = null
    }
}
