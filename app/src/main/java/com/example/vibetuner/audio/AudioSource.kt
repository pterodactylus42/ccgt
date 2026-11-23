package com.example.vibetuner.audio

interface AudioSource {
    fun start(onSamples: (FloatArray, Int) -> Unit, onError: (Throwable) -> Unit): Boolean

    fun stop()
}
