package com.example.vibetuner.audio.confidence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpectrumMatcherTest {

    private val sampleRateHz = 44_100
    private val fftSize = 2048
    private val manager = KnownSpectraManager(sampleRateHz, fftSize)
    private val matcher = SpectrumMatcher(sampleRateHz, fftSize)

    @Test
    fun matchesFundamentalCandidate() {
        val spectrum = manager.record(
            f0Hz = 220.0,
            magnitude = ConfidenceTestSignals.magnitudeSpectrum(
                220.0,
                sampleRateHz,
                fftSize,
                listOf(1f, 0.7f, 0.5f)
            ),
            confidence = 0.95f,
            timestampMs = 1000L
        )
        val current = ConfidenceTestSignals.magnitudeSpectrum(
            220.0,
            sampleRateHz,
            fftSize,
            listOf(1f, 0.7f, 0.5f)
        )

        val match = matcher.match(
            candidate = FrequencyCandidate(220.0, 1f, 0.5f),
            magnitude = current,
            knownSpectra = manager.spectra,
            timestampMs = 1100L
        )

        assertNotNull(match)
        assertEquals(spectrum.id, match!!.spectrum.id)
        assertEquals(1, match.harmonicMultiplier)
        assertEquals(220.0, match.assignedFundamentalHz, 0.5)
        assertTrue(match.cost < 0.3)
    }

    @Test
    fun matchesHarmonicCandidate() {
        val spectrum = manager.record(
            f0Hz = 220.0,
            magnitude = ConfidenceTestSignals.magnitudeSpectrum(
                220.0,
                sampleRateHz,
                fftSize,
                listOf(1f, 0.8f)
            ),
            confidence = 0.95f,
            timestampMs = 1000L
        )
        val current = ConfidenceTestSignals.magnitudeSpectrum(
            220.0,
            sampleRateHz,
            fftSize,
            listOf(1f, 0.8f)
        )

        val match = matcher.match(
            candidate = FrequencyCandidate(440.0, 1f, 0.5f),
            magnitude = current,
            knownSpectra = manager.spectra,
            timestampMs = 1100L
        )

        assertNotNull(match)
        assertEquals(spectrum.id, match!!.spectrum.id)
        assertEquals(2, match.harmonicMultiplier)
        assertEquals(220.0, match.assignedFundamentalHz, 0.5)
    }

    @Test
    fun rejectsDistantCandidate() {
        manager.record(
            f0Hz = 220.0,
            magnitude = ConfidenceTestSignals.magnitudeSpectrum(220.0, sampleRateHz, fftSize),
            confidence = 0.95f,
            timestampMs = 1000L
        )
        val current = ConfidenceTestSignals.magnitudeSpectrum(220.0, sampleRateHz, fftSize)

        val match = matcher.match(
            candidate = FrequencyCandidate(1000.0, 1f, 0.5f),
            magnitude = current,
            knownSpectra = manager.spectra,
            timestampMs = 1100L
        )

        assertNull(match)
    }

    @Test
    fun ignoresKnownSpectraWithLowConfidence() {
        val spectrum = manager.record(
            f0Hz = 220.0,
            magnitude = ConfidenceTestSignals.magnitudeSpectrum(220.0, sampleRateHz, fftSize),
            confidence = 0.6f,
            timestampMs = 1000L
        )
        val current = ConfidenceTestSignals.magnitudeSpectrum(220.0, sampleRateHz, fftSize)

        val match = matcher.match(
            candidate = FrequencyCandidate(220.0, 1f, 0.5f),
            magnitude = current,
            knownSpectra = manager.spectra,
            timestampMs = 1100L
        )

        assertTrue(spectrum.confidence < 0.85f)
        assertNull(match)
    }
}
