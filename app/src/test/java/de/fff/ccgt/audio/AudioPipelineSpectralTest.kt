package de.fff.ccgt.audio

import de.fff.ccgt.audio.spectral.InMemorySpectralProfileStore
import de.fff.ccgt.audio.spectral.SpectralFilter
import de.fff.ccgt.audio.spectral.SpectralProfile
import de.fff.ccgt.audio.spectral.SpectralProfiler
import de.fff.ccgt.domain.model.PitchReading
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPipelineSpectralTest {

    private val sampleRateHz = 44_100
    private val chunkSize = 2048

    @Test
    fun recordsGoodSamplesForHighConfidenceReadings() {
        val profiler = FakeSpectralProfiler()
        val pipeline = pipeline(
            detector = SequencedPitchDetector(PitchReading(440.0, 0.95f)),
            profiler = profiler
        )

        feed(pipeline, TestSignals.sine(440.0, chunkSize * 2, sampleRateHz))

        val recorded = profiler.recorded.single()
        assertEquals(440.0, recorded.frequencyHz, 0.0)
        assertEquals(0.95f, recorded.confidence, 0.0f)
        assertEquals(sampleRateHz, recorded.sampleRateHz)
        assertTrue(recorded.samples.any { sample -> sample != 0f })
    }

    @Test
    fun takesFilteredReadingWhenConfidenceImproves() {
        val profiler = FakeSpectralProfiler(profile = learnedProfile())
        val filter = FakeSpectralFilter()
        val pipeline = pipeline(
            detector = SequencedPitchDetector(
                PitchReading(440.0, 0.95f),
                PitchReading(440.0, 0.78f),
                PitchReading(440.5, 0.92f)
            ),
            profiler = profiler,
            filter = filter
        )

        val readings = feed(
            pipeline,
            TestSignals.sine(440.0, chunkSize * 3, sampleRateHz)
        ).filterNotNull()

        assertEquals(2, readings.size)
        assertEquals(1, filter.invocations)
        assertEquals(0.92f, readings.last().confidence, 0.0f)
        assertEquals(440.5, readings.last().frequencyHz, 0.0)
        assertTrue(readings.last().isRepaired)
    }

    @Test
    fun keepsOriginalReadingWhenFilteringDoesNotImproveConfidence() {
        val profiler = FakeSpectralProfiler(profile = learnedProfile())
        val filter = FakeSpectralFilter()
        val pipeline = pipeline(
            detector = SequencedPitchDetector(
                PitchReading(440.0, 0.95f),
                PitchReading(440.0, 0.78f),
                PitchReading(440.5, 0.74f)
            ),
            profiler = profiler,
            filter = filter
        )

        val readings = feed(
            pipeline,
            TestSignals.sine(440.0, chunkSize * 3, sampleRateHz)
        ).filterNotNull()

        assertEquals(1, filter.invocations)
        assertEquals(0.78f, readings.last().confidence, 0.0f)
        assertEquals(440.0, readings.last().frequencyHz, 0.0)
        assertFalse(readings.last().isRepaired)
    }

    @Test
    fun keepsOriginalReadingWhenFilterReturnsNoSignal() {
        val profiler = FakeSpectralProfiler(profile = learnedProfile())
        val filter = FakeSpectralFilter(returnNull = true)
        val pipeline = pipeline(
            detector = SequencedPitchDetector(
                PitchReading(440.0, 0.95f),
                PitchReading(440.0, 0.78f)
            ),
            profiler = profiler,
            filter = filter
        )

        val readings = feed(
            pipeline,
            TestSignals.sine(440.0, chunkSize * 3, sampleRateHz)
        ).filterNotNull()

        assertEquals(1, filter.invocations)
        assertEquals(0.78f, readings.last().confidence, 0.0f)
        assertEquals(440.0, readings.last().frequencyHz, 0.0)
        assertFalse(readings.last().isRepaired)
    }

    @Test
    fun doesNotFilterOrRecordWithoutLearnedProfile() {
        val profiler = FakeSpectralProfiler()
        val filter = FakeSpectralFilter()
        val pipeline = pipeline(
            detector = SequencedPitchDetector(PitchReading(440.0, 0.78f)),
            profiler = profiler,
            filter = filter
        )

        val readings = feed(
            pipeline,
            TestSignals.sine(440.0, chunkSize * 2, sampleRateHz)
        ).filterNotNull()

        assertEquals(0, filter.invocations)
        assertTrue(profiler.recorded.isEmpty())
        assertEquals(0.78f, readings.single().confidence, 0.0f)
        assertFalse(readings.single().isRepaired)
    }

    @Test
    fun ignoresReadingsBelowMinimumConfidence() {
        val profiler = FakeSpectralProfiler(profile = learnedProfile())
        val filter = FakeSpectralFilter()
        val pipeline = pipeline(
            detector = SequencedPitchDetector(PitchReading(440.0, 0.5f)),
            profiler = profiler,
            filter = filter
        )

        val readings = feed(
            pipeline,
            TestSignals.sine(440.0, chunkSize * 2, sampleRateHz)
        )

        assertTrue(readings.all { reading -> reading == null })
        assertEquals(0, filter.invocations)
        assertTrue(profiler.recorded.isEmpty())
    }

    @Test
    fun keepsLearnedProfilesAcrossPipelineReset() {
        val store = InMemorySpectralProfileStore()
        val pipeline = pipeline(
            detector = SequencedPitchDetector(PitchReading(440.0, 0.95f)),
            profiler = store
        )

        feed(pipeline, TestSignals.sine(440.0, chunkSize * 2, sampleRateHz))
        assertNotNull(store.findProfile(440.0))

        pipeline.reset()

        assertNotNull(store.findProfile(440.0))
    }

    private fun pipeline(
        detector: PitchDetector,
        profiler: SpectralProfiler,
        filter: SpectralFilter = FakeSpectralFilter()
    ): AudioPipeline = AudioPipeline(
        sampleRateHz = sampleRateHz,
        detector = detector,
        smoother = PitchSmoother(historySize = 1),
        spectralProfiler = profiler,
        spectralFilter = filter
    )

    private fun feed(pipeline: AudioPipeline, samples: FloatArray): List<PitchReading?> {
        val readings = mutableListOf<PitchReading?>()
        var offset = 0
        while (offset + chunkSize <= samples.size) {
            readings += pipeline.process(samples.copyOfRange(offset, offset + chunkSize))
            offset += chunkSize
        }
        return readings
    }

    private fun learnedProfile(): SpectralProfile = SpectralProfile(
        frequencyHz = 440.0,
        sampleRateHz = sampleRateHz,
        fftSize = 4096,
        magnitudes = FloatArray(4096 / 2 + 1) { 1f },
        sampleCount = 1
    )

    private class SequencedPitchDetector(vararg readings: PitchReading?) : PitchDetector {
        private val pending = ArrayDeque(readings.toList())

        override fun detect(samples: FloatArray, sampleRateHz: Int): PitchReading? =
            if (pending.isEmpty()) null else pending.removeFirst()
    }

    private class FakeSpectralProfiler(
        override val goodSampleMinConfidence: Float = 0.9f,
        var profile: SpectralProfile? = null
    ) : SpectralProfiler {

        val recorded = mutableListOf<RecordedSample>()

        private val profilesFlow = MutableStateFlow<List<SpectralProfile>>(emptyList())
        override val collectedProfiles: StateFlow<List<SpectralProfile>> =
            profilesFlow.asStateFlow()

        override fun record(
            samples: FloatArray,
            sampleRateHz: Int,
            frequencyHz: Double,
            confidence: Float
        ) {
            recorded += RecordedSample(
                samples = samples.copyOf(),
                sampleRateHz = sampleRateHz,
                frequencyHz = frequencyHz,
                confidence = confidence
            )
        }

        override fun findProfile(frequencyHz: Double): SpectralProfile? = profile

        override fun reset() {
            profile = null
            profilesFlow.value = emptyList()
        }
    }

    private data class RecordedSample(
        val samples: FloatArray,
        val sampleRateHz: Int,
        val frequencyHz: Double,
        val confidence: Float
    )

    private class FakeSpectralFilter(
        private val returnNull: Boolean = false
    ) : SpectralFilter {

        var invocations = 0
            private set

        override fun filter(
            samples: FloatArray,
            sampleRateHz: Int,
            profile: SpectralProfile,
            currentFrequencyHz: Double
        ): FloatArray? {
            invocations++
            return if (returnNull) null else samples.copyOf()
        }
    }
}
