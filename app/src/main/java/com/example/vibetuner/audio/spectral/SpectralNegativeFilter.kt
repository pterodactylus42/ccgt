package com.example.vibetuner.audio.spectral

import kotlin.math.round

class SpectralNegativeFilter(
    private val profileFloorRatio: Float = DEFAULT_PROFILE_FLOOR_RATIO,
    private val maskPaddingBins: Int = DEFAULT_MASK_PADDING_BINS
) : SpectralFilter {

    init {
        require(profileFloorRatio.isFinite() && profileFloorRatio in 0f..1f) {
            "profileFloorRatio must be within 0..1"
        }
        require(maskPaddingBins >= 0) { "maskPaddingBins must not be negative" }
    }

    private val lock = Any()
    private var cachedTransform: SpectralTransform? = null

    override fun filter(
        samples: FloatArray,
        sampleRateHz: Int,
        profile: SpectralProfile,
        currentFrequencyHz: Double
    ): FloatArray? {
        if (samples.isEmpty() || samples.size > profile.fftSize) return null
        if (sampleRateHz != profile.sampleRateHz) return null
        if (!currentFrequencyHz.isFinite() || currentFrequencyHz <= 0.0) return null

        synchronized(lock) {
            val transform = transformFor(profile.fftSize)
            val frame = transform.analyze(samples)
            val mask = buildMask(profile, currentFrequencyHz, frame.binCount)

            var keptBins = 0
            for (bin in 0 until frame.binCount) {
                if (mask[bin]) {
                    keptBins++
                    continue
                }
                frame.real[bin] = 0.0
                frame.imaginary[bin] = 0.0
                val mirrorBin = profile.fftSize - bin
                if (mirrorBin in frame.real.indices && mirrorBin != bin) {
                    frame.real[mirrorBin] = 0.0
                    frame.imaginary[mirrorBin] = 0.0
                }
            }
            if (keptBins == 0) return null

            val filtered = transform.synthesize(frame)
            return FloatArray(samples.size) { index -> filtered[index] }
        }
    }

    private fun buildMask(
        profile: SpectralProfile,
        currentFrequencyHz: Double,
        binCount: Int
    ): BooleanArray {
        val mask = BooleanArray(binCount)
        var peak = 0f
        for (magnitude in profile.magnitudes) {
            if (magnitude > peak) peak = magnitude
        }
        if (peak <= 0f) return mask

        val threshold = peak * profileFloorRatio
        val frequencyRatio = currentFrequencyHz / profile.frequencyHz
        val binWidthHz = profile.sampleRateHz.toDouble() / profile.fftSize

        for (profileBin in profile.magnitudes.indices) {
            if (profile.magnitudes[profileBin] < threshold) continue
            val shiftedFrequencyHz = profileBin * binWidthHz * frequencyRatio
            val centerBin = round(shiftedFrequencyHz / binWidthHz).toInt()
            val firstBin = (centerBin - maskPaddingBins).coerceAtLeast(0)
            val lastBin = (centerBin + maskPaddingBins).coerceAtMost(binCount - 1)
            for (bin in firstBin..lastBin) {
                mask[bin] = true
            }
        }
        return mask
    }

    private fun transformFor(fftSize: Int): SpectralTransform {
        val cached = cachedTransform
        if (cached != null && cached.fftSize == fftSize) return cached
        return SpectralTransform(fftSize).also { cachedTransform = it }
    }

    companion object {
        const val DEFAULT_PROFILE_FLOOR_RATIO = 0.05f
        const val DEFAULT_MASK_PADDING_BINS = 2
    }
}
