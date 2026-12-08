package de.fff.ccgt.audio

import de.fff.ccgt.domain.model.PitchReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AudioPipelineTest {

    private val sampleRateHz = 44_100
    private val chunkSize = 2048

    @Test
    fun detectsStableToneAcrossStreamingChunks() {
        val pipeline = AudioPipeline(sampleRateHz)
        val samples = TestSignals.sine(
            frequencyHz = 440.0,
            sampleCount = chunkSize * 12,
            sampleRateHz = sampleRateHz
        )
        val readings = feedInChunks(pipeline, samples)

        val detected = readings.filterNotNull()
        assertTrue("Expected pitch readings", detected.isNotEmpty())
        detected.forEach { reading ->
            val cents = abs(TestSignals.centsBetween(reading.frequencyHz, 440.0))
            assertTrue("Expected 440 Hz but was ${reading.frequencyHz}", cents < 2.0)
        }
    }

    @Test
    fun returnsNoPitchForSilence() {
        val pipeline = AudioPipeline(sampleRateHz)
        val readings = feedInChunks(
            pipeline,
            TestSignals.silence(chunkSize * 8)
        )

        assertTrue(readings.all { it == null })
    }

    @Test
    fun resetsAfterSilenceAndDetectsNewTone() {
        val pipeline = AudioPipeline(sampleRateHz)
        feedInChunks(
            pipeline,
            TestSignals.sine(440.0, chunkSize * 8, sampleRateHz)
        )
        feedInChunks(
            pipeline,
            TestSignals.silence(chunkSize * 6)
        )
        val readings = feedInChunks(
            pipeline,
            TestSignals.sine(330.0, chunkSize * 8, sampleRateHz)
        )

        val detected = readings
            .filterNotNull()
            .dropWhile { reading ->
                abs(TestSignals.centsBetween(reading.frequencyHz, 330.0)) > 5.0
            }
        assertTrue(detected.isNotEmpty())
        detected.forEach { reading ->
            val cents = abs(TestSignals.centsBetween(reading.frequencyHz, 330.0))
            assertTrue(cents < 5.0)
        }
    }

    @Test
    fun skipsPitchDetectionForSilence() {
        val detector = CountingPitchDetector()
        val pipeline = AudioPipeline(sampleRateHz, detector = detector)
        val readings = feedInChunks(
            pipeline,
            TestSignals.silence(chunkSize * 8)
        )

        assertTrue(readings.all { it == null })
        assertEquals(0, detector.invocations)
    }

    @Test
    fun emitsSpectrumFramesOnlyWhileEnabled() {
        val frames = mutableListOf<SpectrumFrame>()
        val pipeline = AudioPipeline(sampleRateHz)
        pipeline.spectrumListener = { frame -> frames += frame }

        feedInChunks(pipeline, TestSignals.sine(440.0, chunkSize * 4, sampleRateHz))
        assertTrue(frames.isEmpty())

        pipeline.setSpectrumEnabled(true)
        feedInChunks(pipeline, TestSignals.sine(440.0, chunkSize * 4, sampleRateHz))

        assertTrue(frames.isNotEmpty())
        assertEquals(sampleRateHz, frames.first().sampleRateHz)
        assertTrue(frames.first().magnitudes.isNotEmpty())
    }

    @Test
    fun holdsLastStableReadingBrieflyThenClears() {
        val pipeline = AudioPipeline(sampleRateHz)
        val toneReadings = feedInChunks(
            pipeline,
            TestSignals.sine(440.0, chunkSize * 4, sampleRateHz)
        )
        assertTrue(toneReadings.filterNotNull().isNotEmpty())

        val silenceReadings = feedInChunks(
            pipeline,
            TestSignals.silence(chunkSize * 12)
        )

        assertTrue(silenceReadings.any { reading -> reading != null })
        assertNull(silenceReadings.last())
    }

    private fun feedInChunks(
        pipeline: AudioPipeline,
        samples: FloatArray
    ): List<PitchReading?> {
        val readings = mutableListOf<PitchReading?>()
        var offset = 0
        while (offset + chunkSize <= samples.size) {
            readings += pipeline.process(samples.copyOfRange(offset, offset + chunkSize))
            offset += chunkSize
        }
        return readings
    }

    private class CountingPitchDetector : PitchDetector {
        var invocations = 0
            private set

        override fun detect(samples: FloatArray, sampleRateHz: Int): PitchReading? {
            invocations++
            return null
        }
    }
}
