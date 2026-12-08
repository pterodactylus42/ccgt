package de.fff.ccgt.audio

/**
 * One live FFT frame used by the original v1.53 spectrum display.
 *
 * [magnitudes] contains the non-negative half spectrum, starting at 0 Hz.
 */
class SpectrumFrame(
    val sampleRateHz: Int,
    val magnitudes: FloatArray
) {
    init {
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(magnitudes.isNotEmpty()) { "magnitudes must not be empty" }
    }

    val fftSize: Int
        get() = (magnitudes.size - 1) * 2

    fun binFrequencyHz(bin: Int): Double {
        require(bin in magnitudes.indices) { "bin must be within the spectrum" }
        return bin * sampleRateHz.toDouble() / fftSize
    }
}
