package com.example.vibetuner.audio.confidence

import com.example.vibetuner.audio.PitchDetector
import com.example.vibetuner.audio.TestSignals
import com.example.vibetuner.domain.model.PitchReading
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfidenceAudioPipelineTest {

    private val sampleRateHz = 44_100
    private val fftSize = 2048
    private val hopSize = 512

    @Test
    fun highConfidenceToneLearnsKnownSpectrumAndEstimatesResidualNoise() {
        val pipeline = ConfidenceAudioPipeline(sampleRateHz, fftSize, hopSize)

        val estimates = feed(
            pipeline,
            TestSignals.sine(440.0, fftSize * 6, sampleRateHz)
        ).filterNotNull()

        assertTrue(estimates.isNotEmpty())
        val highConfidence = estimates.firstOrNull {
            it.state == FrameState.HIGH_CONFIDENCE_SIGNAL
        }
        assertNotNull(highConfidence)
        assertNotNull(highConfidence!!.assignedSpectrumId)
        assertEquals(1, pipeline.knownSpectra.size)
        assertTrue(highConfidence.noiseRatio < 0.5f)
        assertTrue(highConfidence.snrDb > 0f)
    }

    @Test
    fun lowConfidenceToneIsAssignedToKnownSpectrum() {
        val detector = MutablePitchDetector(PitchReading(440.0, 0.95f))
        val manager = KnownSpectraManager(sampleRateHz, fftSize)
        val pipeline = ConfidenceAudioPipeline(
            sampleRateHz = sampleRateHz,
            fftSize = fftSize,
            hopSize = hopSize,
            detector = detector,
            knownSpectra = manager
        )

        val warmup = feed(
            pipeline,
            TestSignals.sine(440.0, fftSize * 4, sampleRateHz)
        ).filterNotNull()
        assertTrue(warmup.any { it.state == FrameState.HIGH_CONFIDENCE_SIGNAL })
        assertEquals(1, manager.size)

        detector.reading = PitchReading(440.0, 0.5f)
        val estimates = feed(
            pipeline,
            TestSignals.sine(440.0, fftSize * 4, sampleRateHz)
        ).filterNotNull()

        val assigned = estimates.firstOrNull {
            it.state == FrameState.ASSIGNED_TO_KNOWN_SPECTRUM
        }
        assertNotNull(assigned)
        assertEquals(manager.spectra.single().id, assigned!!.assignedSpectrumId)
        assertTrue(assigned.noiseRatio < 0.5f)
    }

    @Test
    fun lowConfidenceUnknownToneIsTreatedAsNoise() {
        val detector = MutablePitchDetector(PitchReading(440.0, 0.95f))
        val manager = KnownSpectraManager(sampleRateHz, fftSize)
        val pipeline = ConfidenceAudioPipeline(
            sampleRateHz = sampleRateHz,
            fftSize = fftSize,
            hopSize = hopSize,
            detector = detector,
            knownSpectra = manager
        )

        feed(pipeline, TestSignals.sine(440.0, fftSize * 4, sampleRateHz))
        assertEquals(1, manager.size)

        detector.reading = PitchReading(1000.0, 0.5f)
        val estimates = feed(
            pipeline,
            TestSignals.sine(1000.0, fftSize * 8, sampleRateHz)
        ).filterNotNull()

        val noiseDominant = estimates.lastOrNull {
            it.state == FrameState.NOISE_DOMINANT
        }
        assertNotNull(noiseDominant)
        assertTrue(noiseDominant!!.noiseRatio > 0.5f)
    }

    @Test
    fun uncertainConfidenceHoldsPreviousNoiseEstimate() {
        val detector = MutablePitchDetector(PitchReading(440.0, 0.95f))
        val pipeline = ConfidenceAudioPipeline(
            sampleRateHz = sampleRateHz,
            fftSize = fftSize,
            hopSize = hopSize,
            detector = detector
        )

        val warmup = feed(
            pipeline,
            TestSignals.sine(440.0, fftSize * 4, sampleRateHz)
        ).filterNotNull()
        val lastHighConfidence = warmup.last()

        detector.reading = PitchReading(440.0, 0.7f)
        val estimates = feed(
            pipeline,
            TestSignals.sine(440.0, fftSize * 2, sampleRateHz)
        ).filterNotNull()

        val held = estimates.first()
        assertEquals(FrameState.HIGH_CONFIDENCE_SIGNAL, held.state)
        assertArrayEquals(lastHighConfidence.noisePsd, held.noisePsd, 1e-6f)
    }

    @Test
    fun returnsNoEstimatesForSilence() {
        val pipeline = ConfidenceAudioPipeline(sampleRateHz, fftSize, hopSize)

        val estimates = feed(
            pipeline,
            TestSignals.silence(fftSize * 4)
        ).filterNotNull()

        assertTrue(estimates.isEmpty())
    }

    @Test
    fun resetKeepsKnownSpectraByDefault() {
        val pipeline = ConfidenceAudioPipeline(sampleRateHz, fftSize, hopSize)

        feed(pipeline, TestSignals.sine(440.0, fftSize * 4, sampleRateHz))
        assertEquals(1, pipeline.knownSpectra.size)

        pipeline.reset()
        assertEquals(1, pipeline.knownSpectra.size)

        pipeline.reset(clearKnownSpectra = true)
        assertEquals(0, pipeline.knownSpectra.size)
    }

    private fun feed(
        pipeline: ConfidenceAudioPipeline,
        samples: FloatArray
    ): List<NoiseEstimate?> {
        val estimates = mutableListOf<NoiseEstimate?>()
        var offset = 0
        while (offset + hopSize <= samples.size) {
            estimates += pipeline.process(samples.copyOfRange(offset, offset + hopSize))
            offset += hopSize
        }
        return estimates
    }

    private class MutablePitchDetector(
        var reading: PitchReading?
    ) : PitchDetector {
        override fun detect(samples: FloatArray, sampleRateHz: Int): PitchReading? = reading
    }
}
