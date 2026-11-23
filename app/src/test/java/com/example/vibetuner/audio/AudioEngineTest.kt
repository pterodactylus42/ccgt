package com.example.vibetuner.audio

import com.example.vibetuner.domain.model.PitchReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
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
