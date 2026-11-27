package com.example.vibetuner.audio.confidence

import kotlin.math.min
import kotlin.math.sqrt

class KnownSpectrum internal constructor(
    val id: Long,
    var f0Hz: Double,
    var f0Variance: Double,
    var confidence: Float,
    var harmonicAmplitudes: FloatArray,
    var spectralEnvelope: FloatArray,
    var noiseFloorEstimate: Float,
    var lastSeenMs: Long,
    var lastUpdateMs: Long,
    var stabilityScore: Float,
    var averageGain: Float,
    var sampleCount: Int,
    val sampleRateHz: Int,
    val fftSize: Int
) {

    val binCount: Int = fftSize / 2 + 1

    internal fun update(
        measuredF0Hz: Double,
        magnitude: FloatArray,
        frameConfidence: Float,
        timestampMs: Long
    ) {
        if (!measuredF0Hz.isFinite() || measuredF0Hz <= 0.0) return
        val safeConfidence = if (frameConfidence.isFinite()) {
            frameConfidence.coerceIn(0f, 1f)
        } else {
            0f
        }

        val f0Alpha = (0.1 + 0.4 * safeConfidence).coerceIn(0.05, 0.5)
        f0Hz += (measuredF0Hz - f0Hz) * f0Alpha
        val deviation = measuredF0Hz - f0Hz
        f0Variance = f0Variance * (1.0 - f0Alpha) + deviation * deviation * f0Alpha

        val confidenceAlpha = (0.1 + 0.3 * safeConfidence).coerceIn(0.05, 0.4).toFloat()
        confidence = (
            confidence * (1f - confidenceAlpha) +
                safeConfidence * confidenceAlpha
            ).coerceIn(0f, 1f)

        val newAmplitudes = HarmonicModel.analyze(
            magnitude = magnitude,
            f0Hz = measuredF0Hz,
            sampleRateHz = sampleRateHz,
            fftSize = fftSize,
            maxHarmonics = harmonicAmplitudes.size
        )
        for (index in harmonicAmplitudes.indices) {
            harmonicAmplitudes[index] = (
                harmonicAmplitudes[index] * (1f - AMPLITUDE_ALPHA) +
                    newAmplitudes[index] * AMPLITUDE_ALPHA
                )
        }
        normalizeHarmonicAmplitudes()

        val shape = HarmonicModel.renderShape(
            harmonicAmplitudes = harmonicAmplitudes,
            fundamentalHz = measuredF0Hz,
            sampleRateHz = sampleRateHz,
            fftSize = fftSize,
            binCount = binCount
        )
        val gain = HarmonicModel.fitGain(magnitude, shape)
        if (gain > 0f) {
            averageGain = if (averageGain <= 0f) {
                gain
            } else {
                averageGain * (1f - GAIN_ALPHA) + gain * GAIN_ALPHA
            }
        }

        updateEnvelope(magnitude)

        val noiseFloor = HarmonicModel.estimateNoiseFloor(magnitude)
        noiseFloorEstimate = (
            noiseFloorEstimate * (1f - NOISE_FLOOR_ALPHA) +
                noiseFloor * NOISE_FLOOR_ALPHA
            )

        val relativeStandardDeviation = if (f0Hz > 0.0) sqrt(f0Variance) / f0Hz else 0.0
        val instantaneousStability = (
            1.0 - relativeStandardDeviation * 1200.0 / STABILITY_CENTS
            ).coerceIn(0.0, 1.0).toFloat()
        stabilityScore = (
            stabilityScore * (1f - STABILITY_ALPHA) +
                instantaneousStability * STABILITY_ALPHA
            ).coerceIn(0f, 1f)

        lastSeenMs = timestampMs
        lastUpdateMs = timestampMs
        sampleCount++
    }

    internal fun markSeen(timestampMs: Long) {
        lastSeenMs = timestampMs
        stabilityScore = (stabilityScore + STABILITY_CONFIRMATION_BONUS).coerceAtMost(1f)
    }

    fun renderShape(
        fundamentalHz: Double = f0Hz,
        peakWidthBins: Double = HarmonicModel.DEFAULT_PEAK_WIDTH_BINS
    ): FloatArray = HarmonicModel.renderShape(
        harmonicAmplitudes = harmonicAmplitudes,
        fundamentalHz = fundamentalHz,
        sampleRateHz = sampleRateHz,
        fftSize = fftSize,
        binCount = binCount,
        peakWidthBins = peakWidthBins
    )

    fun renderMagnitude(
        fundamentalHz: Double = f0Hz,
        gain: Float = averageGain,
        peakWidthBins: Double = HarmonicModel.DEFAULT_PEAK_WIDTH_BINS
    ): FloatArray {
        val shape = renderShape(fundamentalHz, peakWidthBins)
        if (gain <= 0f) {
            shape.fill(0f)
            return shape
        }
        for (index in shape.indices) {
            shape[index] *= gain
        }
        return shape
    }

    private fun normalizeHarmonicAmplitudes() {
        var peak = 0f
        for (amplitude in harmonicAmplitudes) {
            if (amplitude > peak) peak = amplitude
        }
        if (peak <= 0f) return
        for (index in harmonicAmplitudes.indices) {
            harmonicAmplitudes[index] /= peak
        }
    }

    private fun updateEnvelope(magnitude: FloatArray) {
        val size = min(spectralEnvelope.size, magnitude.size)
        if (size == 0) return
        var peak = 0f
        for (index in 0 until size) {
            if (magnitude[index] > peak) peak = magnitude[index]
        }
        if (peak <= 0f) return
        for (index in 0 until size) {
            val normalized = magnitude[index] / peak
            spectralEnvelope[index] = (
                spectralEnvelope[index] * (1f - ENVELOPE_ALPHA) +
                    normalized * ENVELOPE_ALPHA
                )
        }
    }

    companion object {
        private const val AMPLITUDE_ALPHA = 0.3f
        private const val ENVELOPE_ALPHA = 0.2f
        private const val GAIN_ALPHA = 0.3f
        private const val NOISE_FLOOR_ALPHA = 0.2f
        private const val STABILITY_ALPHA = 0.2f
        private const val STABILITY_CENTS = 50.0
        private const val STABILITY_CONFIRMATION_BONUS = 0.02f
    }
}
