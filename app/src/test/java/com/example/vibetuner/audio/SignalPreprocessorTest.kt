package com.example.vibetuner.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalPreprocessorTest {

    private val sampleRateHz = 44_100

    @Test
    fun rejectsSilence() {
        val preprocessor = SignalPreprocessor(sampleRateHz)

        assertFalse(preprocessor.process(TestSignals.silence(4096)))
    }

    @Test
    fun rejectsVeryQuietSignals() {
        val preprocessor = SignalPreprocessor(sampleRateHz)
        val quietTone = TestSignals.sine(
            frequencyHz = 440.0,
            sampleCount = 4096,
            sampleRateHz = sampleRateHz,
            amplitude = 0.001f
        )

        assertFalse(preprocessor.process(quietTone))
    }

    @Test
    fun acceptsAudibleToneWithDcOffset() {
        val preprocessor = SignalPreprocessor(sampleRateHz)
        val tone = TestSignals.sine(
            frequencyHz = 440.0,
            sampleCount = 4096,
            sampleRateHz = sampleRateHz
        )
        for (index in tone.indices) {
            tone[index] += 0.5f
        }

        assertTrue(preprocessor.process(tone))
    }

    @Test
    fun passesLowBassFrequencies() {
        val preprocessor = SignalPreprocessor(sampleRateHz)
        val lowTone = TestSignals.sine(
            frequencyHz = 41.2,
            sampleCount = 4096,
            sampleRateHz = sampleRateHz
        )

        assertTrue(preprocessor.process(lowTone))
    }
}
