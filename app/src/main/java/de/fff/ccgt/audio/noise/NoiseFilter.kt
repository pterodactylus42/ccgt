package de.fff.ccgt.audio.noise

interface NoiseFilter : AutoCloseable {
    fun process(samples: FloatArray): FloatArray

    fun reset() {}

    override fun close() {}
}
