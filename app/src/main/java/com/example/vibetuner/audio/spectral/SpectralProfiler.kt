package com.example.vibetuner.audio.spectral

import kotlinx.coroutines.flow.StateFlow

interface SpectralProfiler {
    val goodSampleMinConfidence: Float

    val collectedProfiles: StateFlow<List<SpectralProfile>>

    fun record(
        samples: FloatArray,
        sampleRateHz: Int,
        frequencyHz: Double,
        confidence: Float
    )

    fun findProfile(frequencyHz: Double): SpectralProfile?

    fun reset()
}
