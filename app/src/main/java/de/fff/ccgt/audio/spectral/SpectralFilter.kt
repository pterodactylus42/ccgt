package de.fff.ccgt.audio.spectral

fun interface SpectralFilter {
    fun filter(
        samples: FloatArray,
        sampleRateHz: Int,
        profile: SpectralProfile,
        currentFrequencyHz: Double
    ): FloatArray?
}
