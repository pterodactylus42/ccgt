package com.example.vibetuner.audio.confidence

import com.example.vibetuner.domain.tuning.CentCalculator
import kotlin.math.abs
import kotlin.math.roundToInt

class CandidateExtractor(
    private val sampleRateHz: Int,
    private val fftSize: Int,
    private val maxCandidates: Int = DEFAULT_MAX_CANDIDATES,
    private val relativeFloor: Float = DEFAULT_RELATIVE_FLOOR,
    private val minFrequencyHz: Double = DEFAULT_MIN_FREQUENCY_HZ,
    private val duplicateToleranceCents: Double = DEFAULT_DUPLICATE_TOLERANCE_CENTS
) {

    init {
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(fftSize > 0) { "fftSize must be positive" }
        require(maxCandidates > 0) { "maxCandidates must be positive" }
        require(relativeFloor.isFinite() && relativeFloor in 0f..1f) {
            "relativeFloor must be within 0..1"
        }
        require(minFrequencyHz.isFinite() && minFrequencyHz > 0.0) {
            "minFrequencyHz must be positive and finite"
        }
        require(duplicateToleranceCents.isFinite() && duplicateToleranceCents > 0.0) {
            "duplicateToleranceCents must be positive and finite"
        }
    }

    fun extract(
        magnitude: FloatArray,
        yinFrequencyHz: Double?,
        yinConfidence: Float
    ): List<FrequencyCandidate> {
        val peaks = findPeaks(magnitude)
        val candidates = ArrayList<FrequencyCandidate>(peaks.size + 1)
        val safeConfidence = if (yinConfidence.isFinite()) {
            yinConfidence.coerceIn(0f, 1f)
        } else {
            0f
        }

        if (yinFrequencyHz != null && yinFrequencyHz.isFinite() && yinFrequencyHz > 0.0) {
            candidates += FrequencyCandidate(
                frequencyHz = yinFrequencyHz,
                magnitude = magnitudeAt(magnitude, yinFrequencyHz),
                confidence = safeConfidence
            )
        }

        for (peak in peaks) {
            val duplicate = candidates.any { candidate ->
                abs(
                    CentCalculator.centsBetween(candidate.frequencyHz, peak.frequencyHz)
                ) <= duplicateToleranceCents
            }
            if (duplicate) continue
            candidates += FrequencyCandidate(
                frequencyHz = peak.frequencyHz,
                magnitude = peak.magnitude,
                confidence = safeConfidence
            )
        }
        return candidates
    }

    fun findPeaks(magnitude: FloatArray): List<SpectralPeak> {
        if (magnitude.size < 3) return emptyList()

        var peakMagnitude = 0f
        for (value in magnitude) {
            if (value > peakMagnitude) peakMagnitude = value
        }
        val threshold = peakMagnitude * relativeFloor
        if (threshold <= 0f) return emptyList()

        val binWidthHz = sampleRateHz.toDouble() / fftSize
        val peaks = ArrayList<SpectralPeak>()
        for (bin in 1 until magnitude.size - 1) {
            val value = magnitude[bin]
            if (value < threshold) continue
            if (value < magnitude[bin - 1] || value < magnitude[bin + 1]) continue
            if (value == magnitude[bin - 1] && value == magnitude[bin + 1]) continue

            val denominator = magnitude[bin - 1] - 2f * value + magnitude[bin + 1]
            val offset = if (abs(denominator) > 1e-12f) {
                (0.5f * (magnitude[bin - 1] - magnitude[bin + 1]) / denominator)
                    .coerceIn(-0.5f, 0.5f)
            } else {
                0f
            }
            val frequencyHz = (bin + offset) * binWidthHz
            if (frequencyHz < minFrequencyHz) continue
            peaks += SpectralPeak(
                frequencyHz = frequencyHz,
                magnitude = value,
                bin = bin
            )
        }

        peaks.sortByDescending { peak -> peak.magnitude }
        return if (peaks.size > maxCandidates) {
            peaks.subList(0, maxCandidates)
        } else {
            peaks
        }
    }

    private fun magnitudeAt(magnitude: FloatArray, frequencyHz: Double): Float {
        val bin = (frequencyHz * fftSize / sampleRateHz).roundToInt()
        if (bin !in magnitude.indices) return 0f
        return magnitude[bin]
    }

    companion object {
        const val DEFAULT_MAX_CANDIDATES = 8
        const val DEFAULT_RELATIVE_FLOOR = 0.03f
        const val DEFAULT_MIN_FREQUENCY_HZ = 40.0
        const val DEFAULT_DUPLICATE_TOLERANCE_CENTS = 5.0
    }
}
