package com.example.vibetuner.audio.confidence

import com.example.vibetuner.domain.tuning.CentCalculator
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sqrt

data class SpectrumMatch(
    val spectrum: KnownSpectrum,
    val cost: Double,
    val harmonicMultiplier: Int,
    val assignedFundamentalHz: Double,
    val gain: Float
)

class SpectrumMatcher(
    private val sampleRateHz: Int,
    private val fftSize: Int,
    private val minKnownConfidence: Float = DEFAULT_MIN_KNOWN_CONFIDENCE,
    private val frequencyGateCents: Double = DEFAULT_FREQUENCY_GATE_CENTS,
    private val harmonicToleranceCents: Double = DEFAULT_HARMONIC_TOLERANCE_CENTS,
    private val maxHarmonics: Int = HarmonicModel.DEFAULT_MAX_HARMONICS,
    private val temporalTauMs: Double = DEFAULT_TEMPORAL_TAU_MS,
    private val frequencyWeight: Double = DEFAULT_FREQUENCY_WEIGHT,
    private val harmonicWeight: Double = DEFAULT_HARMONIC_WEIGHT,
    private val spectralWeight: Double = DEFAULT_SPECTRAL_WEIGHT,
    private val temporalWeight: Double = DEFAULT_TEMPORAL_WEIGHT,
    private val confidenceWeight: Double = DEFAULT_CONFIDENCE_WEIGHT
) {

    init {
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(fftSize > 0) { "fftSize must be positive" }
        require(minKnownConfidence.isFinite() && minKnownConfidence in 0f..1f) {
            "minKnownConfidence must be within 0..1"
        }
        require(frequencyGateCents.isFinite() && frequencyGateCents > 0.0) {
            "frequencyGateCents must be positive and finite"
        }
        require(harmonicToleranceCents.isFinite() && harmonicToleranceCents > 0.0) {
            "harmonicToleranceCents must be positive and finite"
        }
        require(maxHarmonics > 0) { "maxHarmonics must be positive" }
        require(temporalTauMs.isFinite() && temporalTauMs > 0.0) {
            "temporalTauMs must be positive and finite"
        }
        require(frequencyWeight >= 0.0 && frequencyWeight.isFinite()) {
            "frequencyWeight must be non-negative and finite"
        }
        require(harmonicWeight >= 0.0 && harmonicWeight.isFinite()) {
            "harmonicWeight must be non-negative and finite"
        }
        require(spectralWeight >= 0.0 && spectralWeight.isFinite()) {
            "spectralWeight must be non-negative and finite"
        }
        require(temporalWeight >= 0.0 && temporalWeight.isFinite()) {
            "temporalWeight must be non-negative and finite"
        }
        require(confidenceWeight >= 0.0 && confidenceWeight.isFinite()) {
            "confidenceWeight must be non-negative and finite"
        }
    }

    fun match(
        candidate: FrequencyCandidate,
        magnitude: FloatArray,
        knownSpectra: List<KnownSpectrum>,
        timestampMs: Long
    ): SpectrumMatch? {
        if (!candidate.frequencyHz.isFinite() || candidate.frequencyHz <= 0.0) return null
        if (magnitude.isEmpty()) return null

        var bestMatch: SpectrumMatch? = null
        for (spectrum in knownSpectra) {
            if (spectrum.confidence < minKnownConfidence) continue
            if (spectrum.sampleRateHz != sampleRateHz || spectrum.fftSize != fftSize) continue
            val match = matchSpectrum(candidate, magnitude, spectrum, timestampMs) ?: continue
            if (bestMatch == null || match.cost < bestMatch.cost) {
                bestMatch = match
            }
        }
        return bestMatch
    }

    private fun matchSpectrum(
        candidate: FrequencyCandidate,
        magnitude: FloatArray,
        spectrum: KnownSpectrum,
        timestampMs: Long
    ): SpectrumMatch? {
        val fundamentalHz = spectrum.f0Hz
        if (!fundamentalHz.isFinite() || fundamentalHz <= 0.0) return null

        val maxMultiplier = min(
            maxHarmonics,
            floor((sampleRateHz / 2.0) / fundamentalHz).toInt()
        )
        if (maxMultiplier < 1) return null

        var bestMultiplier = 0
        var bestCents = Double.MAX_VALUE
        for (multiplier in 1..maxMultiplier) {
            val harmonicHz = multiplier * fundamentalHz
            val cents = abs(CentCalculator.centsBetween(candidate.frequencyHz, harmonicHz))
            if (cents < bestCents) {
                bestCents = cents
                bestMultiplier = multiplier
            }
        }
        if (bestMultiplier == 0 || bestCents > frequencyGateCents) return null

        val assignedFundamentalHz = candidate.frequencyHz / bestMultiplier
        val shape = HarmonicModel.renderShape(
            harmonicAmplitudes = spectrum.harmonicAmplitudes,
            fundamentalHz = assignedFundamentalHz,
            sampleRateHz = sampleRateHz,
            fftSize = fftSize,
            binCount = magnitude.size
        )
        val gain = HarmonicModel.fitGain(magnitude, shape)
        if (gain <= 0f) return null

        val spectralDistance = spectralDistance(magnitude, shape, gain)
        val frequencyDistance = (bestCents / frequencyGateCents).coerceIn(0.0, 1.0)
        val harmonicDistance = (bestCents / harmonicToleranceCents).coerceIn(0.0, 1.0)
        val ageMs = (timestampMs - spectrum.lastSeenMs).coerceAtLeast(0L)
        val temporalDistance = (ageMs.toDouble() / temporalTauMs).coerceIn(0.0, 1.0)
        val confidenceDistance = (1.0 - spectrum.confidence).coerceIn(0.0, 1.0)

        val cost =
            frequencyWeight * frequencyDistance +
                harmonicWeight * harmonicDistance +
                spectralWeight * spectralDistance +
                temporalWeight * temporalDistance +
                confidenceWeight * confidenceDistance

        return SpectrumMatch(
            spectrum = spectrum,
            cost = cost,
            harmonicMultiplier = bestMultiplier,
            assignedFundamentalHz = assignedFundamentalHz,
            gain = gain
        )
    }

    private fun spectralDistance(
        current: FloatArray,
        shape: FloatArray,
        gain: Float
    ): Double {
        val size = min(current.size, shape.size)
        var dot = 0.0
        var currentNorm = 0.0
        var shapeNorm = 0.0
        for (index in 0 until size) {
            val currentValue = current[index].toDouble().coerceAtLeast(0.0)
            val shapeValue = shape[index].toDouble() * gain
            dot += currentValue * shapeValue
            currentNorm += currentValue * currentValue
            shapeNorm += shapeValue * shapeValue
        }
        if (currentNorm <= EPSILON || shapeNorm <= EPSILON) return 1.0
        val cosine = dot / sqrt(currentNorm * shapeNorm)
        return (1.0 - cosine.coerceIn(-1.0, 1.0)).coerceIn(0.0, 1.0)
    }

    companion object {
        const val DEFAULT_MIN_KNOWN_CONFIDENCE = 0.85f
        const val DEFAULT_FREQUENCY_GATE_CENTS = 100.0
        const val DEFAULT_HARMONIC_TOLERANCE_CENTS = 50.0
        const val DEFAULT_TEMPORAL_TAU_MS = 1000.0
        const val DEFAULT_FREQUENCY_WEIGHT = 1.0
        const val DEFAULT_HARMONIC_WEIGHT = 1.0
        const val DEFAULT_SPECTRAL_WEIGHT = 1.0
        const val DEFAULT_TEMPORAL_WEIGHT = 0.5
        const val DEFAULT_CONFIDENCE_WEIGHT = 0.5
        private const val EPSILON = 1e-12
    }
}
