package de.fff.ccgt.audio

interface AudioSource {
    fun start(onSamples: (FloatArray, Int) -> Unit, onError: (Throwable) -> Unit): Boolean

    fun stop()
}
