package com.example.vibetuner.audio

enum class AudioFocusChange {
    GAIN,
    LOSS,
    LOSS_TRANSIENT,
    LOSS_TRANSIENT_CAN_DUCK
}

interface AudioFocusController {
    fun requestFocus(onChange: (AudioFocusChange) -> Unit): Boolean

    fun abandonFocus()
}
