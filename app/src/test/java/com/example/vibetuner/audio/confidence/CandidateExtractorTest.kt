package com.example.vibetuner.audio.confidence

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CandidateExtractorTest {

    private val sampleRateHz = 44_100
    private val fftSize = 2048
    private val extractor = CandidateExtractor(sampleRateHz, fftSize)

    @Test
    fun includesYinCandidateAndDominantSpectralPeaks() {
        val magnitude = ConfidenceTestSignals.magnitudeSpectrum(
            f0Hz = 440.0,
            sampleRateHz = sampleRateHz,
            fftSize = fftSize,
            harmonicAmplitudes = listOf(1f, 0.5f)
        )

        val candidates = extractor.extract(magnitude, 440.0, 0.5f)

        assertTrue(candidates.any { candidate -> abs(candidate.frequencyHz - 440.0) < 2.0 })
        assertTrue(candidates.any { candidate -> abs(candidate.frequencyHz - 880.0) < 5.0 })
    }

    @Test
    fun returnsNoCandidatesForSilentSpectrum() {
        val candidates = extractor.extract(
            FloatArray(fftSize / 2 + 1),
            yinFrequencyHz = null,
            yinConfidence = 0f
        )

        assertTrue(candidates.isEmpty())
    }

    @Test
    fun limitsNumberOfCandidates() {
        val magnitude = ConfidenceTestSignals.magnitudeSpectrum(
            f0Hz = 110.0,
            sampleRateHz = sampleRateHz,
            fftSize = fftSize,
            harmonicAmplitudes = listOf(1f, 0.9f, 0.8f, 0.7f, 0.6f, 0.5f, 0.4f, 0.3f, 0.2f, 0.1f)
        )
        val limitedExtractor = CandidateExtractor(
            sampleRateHz = sampleRateHz,
            fftSize = fftSize,
            maxCandidates = 3
        )

        val candidates = limitedExtractor.extract(magnitude, 110.0, 0.5f)

        assertTrue(candidates.size <= 4)
    }
}
