package com.example.vibetuner.audio.spectral

class SpectralProfile(
    val frequencyHz: Double,
    val sampleRateHz: Int,
    val fftSize: Int,
    magnitudes: FloatArray,
    val sampleCount: Int
) {
    val magnitudes: FloatArray = magnitudes.copyOf()

    init {
        require(frequencyHz.isFinite() && frequencyHz > 0.0) {
            "frequencyHz must be positive and finite"
        }
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(fftSize >= 2 && fftSize and (fftSize - 1) == 0) {
            "fftSize must be a power of two of at least 2"
        }
        require(this.magnitudes.size == fftSize / 2 + 1) {
            "magnitudes must contain ${fftSize / 2 + 1} bins"
        }
        require(sampleCount > 0) { "sampleCount must be positive" }
        require(this.magnitudes.all { magnitude -> magnitude.isFinite() && magnitude >= 0f }) {
            "magnitudes must be finite and non-negative"
        }
    }
}
