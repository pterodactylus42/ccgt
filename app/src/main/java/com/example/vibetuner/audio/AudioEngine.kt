package com.example.vibetuner.audio

import com.example.vibetuner.audio.spectral.InMemorySpectralProfileStore
import com.example.vibetuner.audio.spectral.SpectralProfiler
import com.example.vibetuner.domain.model.PitchReading
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class AudioEngine(
    private val audioSourceFactory: () -> AudioSource,
    private val spectralProfiler: SpectralProfiler = InMemorySpectralProfileStore(),
    private val pipelineFactory: (Int) -> AudioPipeline = { sampleRateHz ->
        AudioPipeline(sampleRateHz, spectralProfiler = spectralProfiler)
    }
) : PitchSource {

    private val readingsFlow = MutableSharedFlow<PitchReading?>(
        replay = 0,
        extraBufferCapacity = READINGS_BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val errorsFlow = MutableSharedFlow<Throwable>(
        replay = 0,
        extraBufferCapacity = ERRORS_BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    override val readings: Flow<PitchReading?> = readingsFlow.asSharedFlow()
    override val errors: Flow<Throwable> = errorsFlow.asSharedFlow()

    private val lock = Any()
    @Volatile
    private var running = false
    private var source: AudioSource? = null
    private var pipeline: AudioPipeline? = null

    override fun start() {
        synchronized(lock) {
            if (running) return
            running = true
            pipeline = null

            val newSource = try {
                audioSourceFactory()
            } catch (throwable: Throwable) {
                running = false
                errorsFlow.tryEmit(throwable)
                return
            }
            source = newSource

            val started = newSource.start(
                { samples, sampleRateHz -> handleSamples(samples, sampleRateHz) },
                { throwable -> fail(throwable) }
            )
            if (!started) {
                running = false
                source = null
                runCatching { newSource.stop() }
                errorsFlow.tryEmit(IllegalStateException("Audio source could not be started"))
            }
        }
    }

    override fun stop() {
        val activeSource = synchronized(lock) {
            if (!running) return
            running = false
            pipeline = null
            val currentSource = source
            source = null
            currentSource
        }
        activeSource?.stop()
    }

    private fun handleSamples(samples: FloatArray, sampleRateHz: Int) {
        val activePipeline = synchronized(lock) {
            if (!running) return
            pipeline ?: pipelineFactory(sampleRateHz).also { pipeline = it }
        }

        val results = runCatching { activePipeline.process(samples) }.getOrElse { throwable ->
            fail(throwable)
            return
        }
        if (!running) return

        for (reading in results) {
            readingsFlow.tryEmit(reading)
        }
    }

    private fun fail(throwable: Throwable) {
        if (!running) return
        errorsFlow.tryEmit(throwable)
        stop()
    }

    companion object {
        private const val READINGS_BUFFER_CAPACITY = 8
        private const val ERRORS_BUFFER_CAPACITY = 4
    }
}
