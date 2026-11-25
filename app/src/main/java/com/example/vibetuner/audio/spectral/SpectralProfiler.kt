package com.example.vibetuner.audio.spectral

interface SpectralProfiler {
    val goodSampleMinConfidence: Float

    fun record(
        samples: FloatArray,
        sampleRateHz: Int,
        frequencyHz: Double,
        confidence: Float
    )

    fun findProfile(frequencyHz: Double): SpectralProfile?
}
