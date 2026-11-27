package com.example.vibetuner.audio.confidence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class KnownSpectraManagerTest {

    private val sampleRateHz = 44_100
    private val fftSize = 2048
    private val manager = KnownSpectraManager(sampleRateHz, fftSize)

    @Test
    fun createsAndUpdatesKnownSpectrum() {
        val magnitude = ConfidenceTestSignals.magnitudeSpectrum(
            f0Hz = 440.0,
            sampleRateHz = sampleRateHz,
            fftSize = fftSize,
            harmonicAmplitudes = listOf(1f, 0.5f)
        )

        val spectrum = manager.record(440.0, magnitude, 0.95f, 1000L)

        assertEquals(1, manager.size)
        assertEquals(440.0, spectrum.f0Hz, 1.0)
        assertEquals(1, spectrum.sampleCount)
        assertTrue(spectrum.confidence > 0.9f)
        assertTrue(spectrum.harmonicAmplitudes[0] > 0.9f)
        assertTrue(spectrum.harmonicAmplitudes[1] > 0.3f)
        assertTrue(spectrum.averageGain > 0f)
    }

    @Test
    fun mergesNearbyFrequencies() {
        manager.record(
            440.0,
            ConfidenceTestSignals.magnitudeSpectrum(440.0, sampleRateHz, fftSize),
            0.95f,
            1000L
        )
        val merged = manager.record(
            441.0,
            ConfidenceTestSignals.magnitudeSpectrum(441.0, sampleRateHz, fftSize),
            0.95f,
            1100L
        )

        assertEquals(1, manager.size)
        assertEquals(2, merged.sampleCount)
        assertTrue(merged.f0Hz in 440.0..441.0)
    }

    @Test
    fun rendersHarmonicPeaksAtExpectedBins() {
        val magnitude = ConfidenceTestSignals.magnitudeSpectrum(
            f0Hz = 220.0,
            sampleRateHz = sampleRateHz,
            fftSize = fftSize,
            harmonicAmplitudes = listOf(1f, 0.6f)
        )
        val spectrum = manager.record(220.0, magnitude, 0.95f, 1000L)

        val shape = spectrum.renderShape(220.0)
        val fundamentalBin = ConfidenceTestSignals.binOf(220.0, sampleRateHz, fftSize)
        val secondHarmonicBin = ConfidenceTestSignals.binOf(440.0, sampleRateHz, fftSize)

        assertTrue(shape[fundamentalBin] > 0.9f)
        assertTrue(shape[secondHarmonicBin] > 0.3f)
    }

    @Test
    fun evictsStaleSpectra() {
        manager.record(
            440.0,
            ConfidenceTestSignals.magnitudeSpectrum(440.0, sampleRateHz, fftSize),
            0.95f,
            1000L
        )

        manager.evictStale(1000L + KnownSpectraManager.DEFAULT_STALE_TIMEOUT_MS + 1L)

        assertEquals(0, manager.size)
    }

    @Test
    fun returnsExistingSpectrumForNearbyFrequency() {
        val magnitude = ConfidenceTestSignals.magnitudeSpectrum(440.0, sampleRateHz, fftSize)

        val first = manager.findOrCreate(440.0, magnitude, 0.95f, 1000L)
        val second = manager.findOrCreate(440.5, magnitude, 0.95f, 1100L)

        assertSame(first, second)
    }
}
