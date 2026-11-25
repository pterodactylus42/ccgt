package com.example.vibetuner.audio.spectral

import com.example.vibetuner.audio.TestSignals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class SpectralNegativeFilterTest {

    private val sampleRateHz = 44_100
    private val frameSize = 4096
    private val filter = SpectralNegativeFilter()

    @Test
    fun removesInterferingToneThatIsNotInLearnedProfile() {
        val profile = profileFor(440.0)
        val signal = mix(
            TestSignals.sine(440.0, frameSize, sampleRateHz, amplitude = 0.3f),
            TestSignals.sine(1000.0, frameSize, sampleRateHz, amplitude = 0.3f)
        )

        val targetBefore = bandMagnitude(signal, 440.0)
        val interferenceBefore = bandMagnitude(signal, 1000.0)

        val filtered = requireNotNull(filter.filter(signal, sampleRateHz, profile, 440.0))

        val targetAfter = bandMagnitude(filtered, 440.0)
        val interferenceAfter = bandMagnitude(filtered, 1000.0)

        assertTrue("Target tone should be preserved", targetAfter > targetBefore * 0.5)
        assertTrue(
            "Interference should be suppressed: $interferenceBefore -> $interferenceAfter",
            interferenceAfter < interferenceBefore * 0.05
        )
    }

    @Test
    fun followsSimilarFrequencyWhenBuildingTheMask() {
        val profile = profileFor(440.0)
        val signal = mix(
            TestSignals.sine(452.0, frameSize, sampleRateHz, amplitude = 0.3f),
            TestSignals.sine(1000.0, frameSize, sampleRateHz, amplitude = 0.3f)
        )

        val targetBefore = bandMagnitude(signal, 452.0)
        val interferenceBefore = bandMagnitude(signal, 1000.0)

        val filtered = requireNotNull(filter.filter(signal, sampleRateHz, profile, 452.0))

        val targetAfter = bandMagnitude(filtered, 452.0)
        val interferenceAfter = bandMagnitude(filtered, 1000.0)

        assertTrue("Detuned target should be preserved", targetAfter > targetBefore * 0.5)
        assertTrue(
            "Interference should be suppressed: $interferenceBefore -> $interferenceAfter",
            interferenceAfter < interferenceBefore * 0.05
        )
    }

    @Test
    fun returnsNullForMismatchedSampleRate() {
        val profile = profileFor(440.0)
        val signal = TestSignals.sine(440.0, frameSize, sampleRateHz)

        assertNull(filter.filter(signal, 48_000, profile, 440.0))
    }

    @Test
    fun returnsNullForEmptyProfile() {
        val profile = SpectralProfile(
            frequencyHz = 440.0,
            sampleRateHz = sampleRateHz,
            fftSize = frameSize,
            magnitudes = FloatArray(frameSize / 2 + 1),
            sampleCount = 1
        )
        val signal = TestSignals.sine(440.0, frameSize, sampleRateHz)

        assertNull(filter.filter(signal, sampleRateHz, profile, 440.0))
    }

    @Test
    fun returnsNullForInvalidInput() {
        val profile = profileFor(440.0)

        assertNull(filter.filter(FloatArray(0), sampleRateHz, profile, 440.0))
        assertNull(
            filter.filter(
                TestSignals.sine(440.0, frameSize * 2, sampleRateHz),
                sampleRateHz,
                profile,
                440.0
            )
        )
        assertNull(
            filter.filter(
                TestSignals.sine(440.0, frameSize, sampleRateHz),
                sampleRateHz,
                profile,
                0.0
            )
        )
    }

    private fun profileFor(frequencyHz: Double): SpectralProfile {
        val store = InMemorySpectralProfileStore()
        store.record(
            TestSignals.sine(frequencyHz, frameSize, sampleRateHz),
            sampleRateHz,
            frequencyHz,
            confidence = 1f
        )
        return requireNotNull(store.findProfile(frequencyHz))
    }

    private fun bandMagnitude(samples: FloatArray, frequencyHz: Double): Double {
        val frame = SpectralTransform(nextPowerOfTwo(samples.size)).analyze(samples)
        val centerBin = (frequencyHz * frame.fftSize / sampleRateHz).roundToInt()
        var magnitude = 0.0
        for (bin in (centerBin - 2).coerceAtLeast(0)..(centerBin + 2).coerceAtMost(frame.binCount - 1)) {
            magnitude += frame.magnitudeAt(bin)
        }
        return magnitude
    }

    private fun mix(vararg signals: FloatArray): FloatArray {
        val size = signals.minOf { signal -> signal.size }
        return FloatArray(size) { index ->
            signals.sumOf { signal -> signal[index].toDouble() }.toFloat()
        }
    }
}
