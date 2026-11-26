package com.example.vibetuner.audio.spectral

import com.example.vibetuner.audio.TestSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemorySpectralProfileStoreTest {

    private val sampleRateHz = 44_100
    private val frameSize = 4096

    @Test
    fun storesNormalizedProfileForGoodSample() {
        val store = InMemorySpectralProfileStore()
        val samples = TestSignals.sine(440.0, frameSize, sampleRateHz)

        store.record(samples, sampleRateHz, 440.0, confidence = 1f)

        val profile = requireNotNull(store.findProfile(440.0))
        assertEquals(440.0, profile.frequencyHz, 1e-9)
        assertEquals(sampleRateHz, profile.sampleRateHz)
        assertEquals(frameSize, profile.fftSize)
        assertEquals(1, profile.sampleCount)
        assertEquals(1f, profile.magnitudes.max(), 1e-4f)
    }

    @Test
    fun ignoresSamplesBelowGoodConfidence() {
        val store = InMemorySpectralProfileStore()
        val samples = TestSignals.sine(440.0, frameSize, sampleRateHz)

        store.record(samples, sampleRateHz, 440.0, confidence = 0.89f)

        assertNull(store.findProfile(440.0))
    }

    @Test
    fun mergesGoodSamplesOfSimilarFrequency() {
        val store = InMemorySpectralProfileStore()

        store.record(TestSignals.sine(440.0, frameSize, sampleRateHz), sampleRateHz, 440.0, 1f)
        store.record(TestSignals.sine(442.0, frameSize, sampleRateHz), sampleRateHz, 442.0, 1f)

        val profile = requireNotNull(store.findProfile(441.0))
        assertEquals(2, profile.sampleCount)
        assertEquals(441.0, profile.frequencyHz, 1e-9)
    }

    @Test
    fun keepsDistinctFrequenciesApart() {
        val store = InMemorySpectralProfileStore()

        store.record(TestSignals.sine(220.0, frameSize, sampleRateHz), sampleRateHz, 220.0, 1f)
        store.record(TestSignals.sine(330.0, frameSize, sampleRateHz), sampleRateHz, 330.0, 1f)

        assertEquals(1, requireNotNull(store.findProfile(220.0)).sampleCount)
        assertEquals(1, requireNotNull(store.findProfile(330.0)).sampleCount)
    }

    @Test
    fun findsProfileOnlyWithinSimilarityTolerance() {
        val store = InMemorySpectralProfileStore()
        store.record(TestSignals.sine(440.0, frameSize, sampleRateHz), sampleRateHz, 440.0, 1f)

        assertNotNull(store.findProfile(440.0 * Math.pow(2.0, 45.0 / 1200.0)))
        assertNull(store.findProfile(440.0 * Math.pow(2.0, 60.0 / 1200.0)))
    }

    @Test
    fun evictsOldestProfileWhenCapacityIsExceeded() {
        val store = InMemorySpectralProfileStore(maxProfiles = 2)

        store.record(TestSignals.sine(220.0, frameSize, sampleRateHz), sampleRateHz, 220.0, 1f)
        store.record(TestSignals.sine(330.0, frameSize, sampleRateHz), sampleRateHz, 330.0, 1f)
        store.record(TestSignals.sine(440.0, frameSize, sampleRateHz), sampleRateHz, 440.0, 1f)

        assertNull(store.findProfile(220.0))
        assertNotNull(store.findProfile(330.0))
        assertNotNull(store.findProfile(440.0))
    }

    @Test
    fun ignoresInvalidInput() {
        val store = InMemorySpectralProfileStore()

        store.record(FloatArray(0), sampleRateHz, 440.0, 1f)
        store.record(TestSignals.sine(440.0, frameSize, sampleRateHz), 0, 440.0, 1f)
        store.record(TestSignals.sine(440.0, frameSize, sampleRateHz), sampleRateHz, 0.0, 1f)
        store.record(TestSignals.sine(440.0, frameSize, sampleRateHz), sampleRateHz, 440.0, Float.NaN)
        store.record(TestSignals.silence(frameSize), sampleRateHz, 440.0, 1f)

        assertNull(store.findProfile(440.0))
    }

    @Test
    fun publishesCollectedProfilesSortedByFrequency() {
        val store = InMemorySpectralProfileStore()

        store.record(TestSignals.sine(440.0, frameSize, sampleRateHz), sampleRateHz, 440.0, 1f)
        store.record(TestSignals.sine(220.0, frameSize, sampleRateHz), sampleRateHz, 220.0, 1f)

        assertEquals(
            listOf(220.0, 440.0),
            store.collectedProfiles.value.map { it.frequencyHz }
        )
    }

    @Test
    fun publishingReflectsMergedAndEvictedProfiles() {
        val store = InMemorySpectralProfileStore(maxProfiles = 2)

        store.record(TestSignals.sine(220.0, frameSize, sampleRateHz), sampleRateHz, 220.0, 1f)
        store.record(TestSignals.sine(440.0, frameSize, sampleRateHz), sampleRateHz, 440.0, 1f)
        store.record(TestSignals.sine(442.0, frameSize, sampleRateHz), sampleRateHz, 442.0, 1f)
        store.record(TestSignals.sine(330.0, frameSize, sampleRateHz), sampleRateHz, 330.0, 1f)

        val profiles = store.collectedProfiles.value
        assertEquals(listOf(330.0, 441.0), profiles.map { it.frequencyHz })
        assertEquals(2, profiles.last().sampleCount)
    }

    @Test
    fun resetClearsCollectedProfiles() {
        val store = InMemorySpectralProfileStore()
        store.record(TestSignals.sine(440.0, frameSize, sampleRateHz), sampleRateHz, 440.0, 1f)
        store.record(TestSignals.sine(220.0, frameSize, sampleRateHz), sampleRateHz, 220.0, 1f)

        store.reset()

        assertNull(store.findProfile(440.0))
        assertNull(store.findProfile(220.0))
        assertTrue(store.collectedProfiles.value.isEmpty())

        store.record(TestSignals.sine(440.0, frameSize, sampleRateHz), sampleRateHz, 440.0, 1f)
        assertNotNull(store.findProfile(440.0))
    }

    @Test
    fun rejectsInvalidConfiguration() {
        assertThrows(IllegalArgumentException::class.java) {
            InMemorySpectralProfileStore(goodSampleMinConfidence = 1.1f)
        }
        assertThrows(IllegalArgumentException::class.java) {
            InMemorySpectralProfileStore(similarityToleranceCents = 0.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            InMemorySpectralProfileStore(maxProfiles = 0)
        }
    }
}
