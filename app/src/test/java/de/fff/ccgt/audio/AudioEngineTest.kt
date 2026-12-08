package de.fff.ccgt.audio

import de.fff.ccgt.audio.noise.NoiseFilter
import de.fff.ccgt.domain.model.PitchReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AudioEngineTest {

    private val sampleRateHz = 44_100
    private val chunkSize = 2048

    @Test
    fun emitsDetectedPitchFromCapturedFrames() = runBlocking {
        val source = FakeAudioSource()
        val engine = AudioEngine({ source })
        val received = mutableListOf<PitchReading?>()
        val collector = launch(Dispatchers.Unconfined) {
            engine.readings.collect { received += it }
        }

        engine.start()
        val tone = TestSignals.sine(440.0, chunkSize * 10, sampleRateHz)
        feed(source, tone)
        yield()

        val detected = received.filterNotNull()
        assertTrue(detected.isNotEmpty())
        detected.forEach { reading ->
            assertTrue(abs(TestSignals.centsBetween(reading.frequencyHz, 440.0)) < 2.0)
        }
        assertTrue(source.started)

        engine.stop()
        assertTrue(source.stopped)
        collector.cancel()
    }

    @Test
    fun returnsNoPitchForSilentFrames() = runBlocking {
        val source = FakeAudioSource()
        val engine = AudioEngine({ source })
        val received = mutableListOf<PitchReading?>()
        val collector = launch(Dispatchers.Unconfined) {
            engine.readings.collect { received += it }
        }

        engine.start()
        feed(source, TestSignals.silence(chunkSize * 6))
        yield()

        assertTrue(received.isNotEmpty())
        assertTrue(received.all { it == null })
        assertEquals(0, received.filterNotNull().size)
        collector.cancel()
    }

    @Test
    fun reportsSourceErrorAndStopsEngine() = runBlocking {
        val source = FakeAudioSource()
        val engine = AudioEngine({ source })
        val errors = mutableListOf<Throwable>()
        val collector = launch(Dispatchers.Unconfined) {
            engine.errors.collect { errors += it }
        }

        engine.start()
        source.emitError(IllegalStateException("microphone failure"))
        yield()

        assertEquals(1, errors.size)
        assertTrue(source.stopped)
        collector.cancel()
    }

    @Test
    fun reportsStartFailure() = runBlocking {
        val source = FakeAudioSource(startResult = false)
        val engine = AudioEngine({ source })
        val errors = mutableListOf<Throwable>()
        val collector = launch(Dispatchers.Unconfined) {
            engine.errors.collect { errors += it }
        }

        engine.start()
        yield()

        assertEquals(1, errors.size)
        assertEquals(1, source.startAttempts)
        collector.cancel()
    }

    @Test
    fun startIsIdempotent() {
        val source = FakeAudioSource()
        val engine = AudioEngine({ source })

        engine.start()
        engine.start()

        assertEquals(1, source.startAttempts)
        engine.stop()
    }

    @Test
    fun stopIsSafeWhenNotRunning() {
        val source = FakeAudioSource()
        val engine = AudioEngine({ source })

        engine.stop()

        assertFalse(source.stopped)
    }

    @Test
    fun appliesNoiseFilterBeforePitchDetection() = runBlocking {
        val source = FakeAudioSource()
        val filter = ZeroingNoiseFilter()
        val engine = AudioEngine(
            audioSourceFactory = { source },
            noiseFilterFactory = { filter }
        )
        val received = mutableListOf<PitchReading?>()
        val collector = launch(Dispatchers.Unconfined) {
            engine.readings.collect { received += it }
        }

        engine.start()
        feed(source, TestSignals.sine(440.0, chunkSize * 10, sampleRateHz))
        yield()

        assertTrue(filter.processedSamples > 0)
        assertTrue(received.isNotEmpty())
        assertTrue(received.all { it == null })
        engine.stop()
        collector.cancel()
    }

    @Test
    fun reusesNoiseFilterAcrossCaptureSessions() {
        val source = FakeAudioSource()
        val filter = TrackingNoiseFilter()
        var factoryCalls = 0
        val engine = AudioEngine(
            audioSourceFactory = { source },
            noiseFilterFactory = {
                factoryCalls++
                filter
            }
        )

        engine.start()
        feed(source, TestSignals.silence(chunkSize * 2))
        engine.stop()
        engine.start()
        feed(source, TestSignals.silence(chunkSize * 2))
        engine.stop()

        assertEquals(1, factoryCalls)
        assertEquals(2, filter.resetCalls)
    }

    @Test
    fun keepsProcessingWhenNoiseFilterFails() = runBlocking {
        val source = FakeAudioSource()
        val filter = FailingNoiseFilter()
        val engine = AudioEngine(
            audioSourceFactory = { source },
            noiseFilterFactory = { filter }
        )
        val received = mutableListOf<PitchReading?>()
        val collector = launch(Dispatchers.Unconfined) {
            engine.readings.collect { received += it }
        }

        engine.start()
        feed(source, TestSignals.sine(440.0, chunkSize * 10, sampleRateHz))
        yield()

        val detected = received.filterNotNull()
        assertTrue(detected.isNotEmpty())
        assertTrue(filter.closed)
        engine.stop()
        collector.cancel()
    }

    @Test
    fun emitsSpectrumFramesOnlyWhileEnabled() = runBlocking {
        val source = FakeAudioSource()
        val engine = AudioEngine({ source })
        val frames = mutableListOf<SpectrumFrame>()
        val collector = launch(Dispatchers.Unconfined) {
            engine.spectrumFrames.collect { frame -> frames += frame }
        }

        engine.start()
        feed(source, TestSignals.sine(440.0, chunkSize * 4, sampleRateHz))
        yield()

        assertTrue(frames.isEmpty())

        engine.setSpectrumEnabled(true)
        feed(source, TestSignals.sine(440.0, chunkSize * 4, sampleRateHz))
        yield()

        assertTrue(frames.isNotEmpty())
        assertEquals(sampleRateHz, frames.first().sampleRateHz)
        assertTrue(frames.first().magnitudes.isNotEmpty())

        engine.setSpectrumEnabled(false)
        frames.clear()
        feed(source, TestSignals.sine(440.0, chunkSize * 4, sampleRateHz))
        yield()

        assertTrue(frames.isEmpty())

        engine.stop()
        collector.cancel()
    }

    @Test
    fun appliesNoiseAttenuationPercentToActiveAndFutureFilters() {
        val source = FakeAudioSource()
        val filter = TrackingNoiseFilter()
        val engine = AudioEngine(
            audioSourceFactory = { source },
            noiseFilterFactory = { filter }
        )

        engine.setNoiseAttenuationPercent(15f)
        engine.start()
        feed(source, TestSignals.silence(chunkSize))

        assertEquals(listOf(15f), filter.attenuationPercents)

        engine.setNoiseAttenuationPercent(25f)

        assertEquals(listOf(15f, 25f), filter.attenuationPercents)
        engine.stop()
    }

    private fun feed(source: FakeAudioSource, samples: FloatArray) {
        var offset = 0
        while (offset + chunkSize <= samples.size) {
            source.emitSamples(
                samples.copyOfRange(offset, offset + chunkSize),
                sampleRateHz
            )
            offset += chunkSize
        }
    }

    private class ZeroingNoiseFilter : NoiseFilter {
        var processedSamples = 0
            private set

        override fun process(samples: FloatArray): FloatArray {
            processedSamples += samples.size
            return FloatArray(samples.size)
        }
    }

    private class TrackingNoiseFilter : NoiseFilter {
        var resetCalls = 0
            private set
        val attenuationPercents = mutableListOf<Float>()

        override fun process(samples: FloatArray): FloatArray = samples

        override fun setAttenuationLimitPercent(percent: Float) {
            attenuationPercents += percent
        }

        override fun reset() {
            resetCalls++
        }
    }

    private class FailingNoiseFilter : NoiseFilter {
        var closed = false
            private set

        override fun process(samples: FloatArray): FloatArray = error("noise filter failure")

        override fun close() {
            closed = true
        }
    }

    private class FakeAudioSource(
        private val startResult: Boolean = true
    ) : AudioSource {
        var startAttempts = 0
        var started = false
        var stopped = false
        private var samplesListener: ((FloatArray, Int) -> Unit)? = null
        private var errorListener: ((Throwable) -> Unit)? = null

        override fun start(
            onSamples: (FloatArray, Int) -> Unit,
            onError: (Throwable) -> Unit
        ): Boolean {
            startAttempts++
            if (!startResult) return false
            started = true
            samplesListener = onSamples
            errorListener = onError
            return true
        }

        override fun stop() {
            stopped = true
            started = false
        }

        fun emitSamples(samples: FloatArray, sampleRateHz: Int) {
            samplesListener?.invoke(samples, sampleRateHz)
        }

        fun emitError(throwable: Throwable) {
            errorListener?.invoke(throwable)
        }
    }
}
