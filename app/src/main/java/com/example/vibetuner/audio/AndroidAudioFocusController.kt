package com.example.vibetuner.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

class AndroidAudioFocusController(context: Context) : AudioFocusController {

    private val audioManager = context.applicationContext
        .getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var focusRequest: AudioFocusRequest? = null

    override fun requestFocus(onChange: (AudioFocusChange) -> Unit): Boolean {
        abandonFocus()

        val newListener = AudioManager.OnAudioFocusChangeListener { change ->
            val mappedChange = when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> AudioFocusChange.GAIN
                AudioManager.AUDIOFOCUS_LOSS -> AudioFocusChange.LOSS
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> AudioFocusChange.LOSS_TRANSIENT
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                    AudioFocusChange.LOSS_TRANSIENT_CAN_DUCK
                else -> null
            }
            if (mappedChange != null) {
                onChange(mappedChange)
            }
        }

        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener(newListener, handler)
            .build()

        focusRequest = request
        val result = audioManager.requestAudioFocus(request)
        if (result != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            focusRequest = null
            return false
        }
        return true
    }

    override fun abandonFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }
}
