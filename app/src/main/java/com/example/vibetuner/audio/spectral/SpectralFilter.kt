package com.example.vibetuner.audio.spectral

fun interface SpectralFilter {
    fun filter(
        samples: FloatArray,
        sampleRateHz: Int,
        profile: SpectralProfile,
        currentFrequencyHz: Double
    ): FloatArray?
}
