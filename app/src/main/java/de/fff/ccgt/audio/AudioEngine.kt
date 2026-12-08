package de.fff.ccgt.audio

import de.fff.ccgt.audio.noise.NoiseFilter
import de.fff.ccgt.audio.spectral.InMemorySpectralProfileStore
import de.fff.ccgt.audio.spectral.SpectralProfiler
import de.fff.ccgt.domain.model.NoiseAttenuation
import de.fff.ccgt.domain.model.PitchReading
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class AudioEngine(
    private val audioSourceFactory: () -> AudioSource,
    private val spectralProfiler: SpectralProfiler = InMemorySpectralProfileStore(),
    private val noiseFilterFactory: (Int) -> NoiseFilter? = { null },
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
    private val spectrumFlow = MutableSharedFlow<SpectrumFrame>(
        replay = 0,
        extraBufferCapacity = SPECTRUM_BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    override val readings: Flow<PitchReading?> = readingsFlow.asSharedFlow()
    override val errors: Flow<Throwable> = errorsFlow.asSharedFlow()
    override val spectrumFrames: Flow<SpectrumFrame> = spectrumFlow.asSharedFlow()

    private val lock = Any()
    @Volatile
    private var running = false
    private var source: AudioSource? = null
    private var pipeline: AudioPipeline? = null
    private var noiseFilter: NoiseFilter? = null
    private var noiseFilterSampleRateHz: Int? = null
    private var noiseAttenuationPercent = NoiseAttenuation.DEFAULT_PERCENT
    private var noiseFilterDisabled = false
    private var spectrumEnabled = false

    override fun start() {
        synchronized(lock) {
            if (running) return
            running = true
            pipeline = null
            noiseFilterDisabled = false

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
        val (activeSource, activeFilter) = synchronized(lock) {
            if (!running) return
            running = false
            pipeline = null
            noiseFilterDisabled = false
            val currentSource = source
            source = null
            currentSource to noiseFilter
        }
        activeSource?.stop()
        runCatching { activeFilter?.reset() }
    }

    override fun setNoiseAttenuationPercent(percent: Float) {
        val sanitized = NoiseAttenuation.sanitize(percent)
        val activeFilter = synchronized(lock) {
            noiseAttenuationPercent = sanitized
            noiseFilter
        }
        activeFilter?.setAttenuationLimitPercent(sanitized)
    }

    override fun setSpectrumEnabled(enabled: Boolean) {
        synchronized(lock) {
            spectrumEnabled = enabled
            pipeline?.setSpectrumEnabled(enabled)
        }
    }

    private fun handleSamples(samples: FloatArray, sampleRateHz: Int) {
        val components = synchronized(lock) {
            if (!running) return
            val activePipeline = pipeline ?: pipelineFactory(sampleRateHz).also { created ->
                created.spectrumListener = ::emitSpectrumFrame
                created.setSpectrumEnabled(spectrumEnabled)
                pipeline = created
            }
            var staleFilter: NoiseFilter? = null
            if (noiseFilterSampleRateHz != sampleRateHz) {
                staleFilter = noiseFilter
                noiseFilter = null
                noiseFilterSampleRateHz = sampleRateHz
                noiseFilterDisabled = false
            }
            if (noiseFilter == null && !noiseFilterDisabled) {
                val createdFilter = runCatching { noiseFilterFactory(sampleRateHz) }.getOrNull()
                if (createdFilter == null) {
                    noiseFilterDisabled = true
                } else {
                    runCatching {
                        createdFilter.setAttenuationLimitPercent(noiseAttenuationPercent)
                    }
                    noiseFilter = createdFilter
                }
            }
            ProcessingComponents(activePipeline, noiseFilter, staleFilter)
        }
        components.staleFilter?.let { filter -> runCatching { filter.close() } }

        val filteredSamples = components.noiseFilter?.let { filter ->
            runCatching { filter.process(samples) }.getOrElse {
                disableNoiseFilter(filter)
                samples
            }
        } ?: samples

        val results = runCatching { components.pipeline.process(filteredSamples) }
            .getOrElse { throwable ->
                fail(throwable)
                return
            }
        if (!running) return

        for (reading in results) {
            readingsFlow.tryEmit(reading)
        }
    }

    private fun emitSpectrumFrame(frame: SpectrumFrame) {
        if (running) {
            spectrumFlow.tryEmit(frame)
        }
    }

    private fun disableNoiseFilter(filter: NoiseFilter) {
        synchronized(lock) {
            if (noiseFilter === filter) {
                noiseFilter = null
            }
            noiseFilterDisabled = true
        }
        runCatching { filter.close() }
    }

    private fun fail(throwable: Throwable) {
        if (!running) return
        errorsFlow.tryEmit(throwable)
        stop()
    }

    companion object {
        private const val READINGS_BUFFER_CAPACITY = 8
        private const val ERRORS_BUFFER_CAPACITY = 4
        private const val SPECTRUM_BUFFER_CAPACITY = 4
    }
}

private class ProcessingComponents(
    val pipeline: AudioPipeline,
    val noiseFilter: NoiseFilter?,
    val staleFilter: NoiseFilter?
)
