package com.example.vibetuner.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class YinPitchDetectorTest {

    private val detector = YinPitchDetector()
    private val sampleRateHz = 44_100

    @Test
    fun detectsConcertA() {
        val reading = detector.detect(
            TestSignals.sine(440.0, sampleCount = 4096, sampleRateHz = sampleRateHz),
            sampleRateHz
        )

        assertNotNull(reading)
        assertEquals(440.0, reading!!.frequencyHz, 0.5)
        assertTrue(reading.confidence > 0.8f)
    }

    @Test
    fun detectsLowBassNote() {
        val expectedHz = 41.2
        val reading = detector.detect(
            TestSignals.sine(expectedHz, sampleCount = 4096, sampleRateHz = sampleRateHz),
            sampleRateHz
        )

        assertNotNull(reading)
        val cents = abs(TestSignals.centsBetween(reading!!.frequencyHz, expectedHz))
        assertTrue("Expected < 5 cents deviation but was $cents", cents < 5.0)
    }

    @Test
    fun detectsFundamentalWithStrongHarmonics() {
        val reading = detector.detect(
            TestSignals.sine(
                frequencyHz = 220.0,
                sampleCount = 4096,
                sampleRateHz = sampleRateHz,
                harmonics = listOf(2.0 to 0.8f, 3.0 to 0.5f, 4.0 to 0.3f)
            ),
            sampleRateHz
        )

        assertNotNull(reading)
        assertEquals(220.0, reading!!.frequencyHz, 1.0)
    }

    @Test
    fun returnsNullForSilence() {
        val reading = detector.detect(TestSignals.silence(4096), sampleRateHz)

        assertNull(reading)
    }

    @Test
    fun rejectsFrequenciesBelowSupportedRange() {
        val reading = detector.detect(
            TestSignals.sine(20.0, sampleCount = 4096, sampleRateHz = sampleRateHz),
            sampleRateHz
        )

        assertNull(reading)
    }

    @Test
    fun confidenceStaysWithinUnitRange() {
        val reading = detector.detect(
            TestSignals.sine(880.0, sampleCount = 4096, sampleRateHz = sampleRateHz),
            sampleRateHz
        )

        assertNotNull(reading)
        assertTrue(reading!!.confidence in 0f..1f)
    }

    @Test
    fun canReturnEstimateWhenNoTauPassesTheThreshold() {
        val samples = TestSignals.sine(440.0, sampleCount = 4096, sampleRateHz = sampleRateHz)
        val strictDetector = YinPitchDetector(
            threshold = 1e-5f,
            minFrequencyHz = 400.0,
            maxFrequencyHz = 500.0
        )
        val trackingDetector = YinPitchDetector(
            threshold = 1e-5f,
            minFrequencyHz = 400.0,
            maxFrequencyHz = 500.0,
            returnLowConfidenceEstimates = true
        )

        assertNull(strictDetector.detect(samples, sampleRateHz))
        val reading = trackingDetector.detect(samples, sampleRateHz)

        assertNotNull(reading)
        assertEquals(440.0, reading!!.frequencyHz, 2.0)
    }
}
