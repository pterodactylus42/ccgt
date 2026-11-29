package de.fff.ccgt.audio.noise

interface NoiseFilter : AutoCloseable {
    fun process(samples: FloatArray): FloatArray

    fun setAttenuationLimitPercent(percent: Float) {}

    fun reset() {}

    override fun close() {}
}
