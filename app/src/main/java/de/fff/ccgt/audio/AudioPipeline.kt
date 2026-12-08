package de.fff.ccgt.audio

import de.fff.ccgt.audio.spectral.InMemorySpectralProfileStore
import de.fff.ccgt.audio.spectral.SpectralFilter
import de.fff.ccgt.audio.spectral.SpectralNegativeFilter
import de.fff.ccgt.audio.spectral.SpectralProfiler
import de.fff.ccgt.audio.spectral.SpectralTransform
import de.fff.ccgt.audio.spectral.nextPowerOfTwo
import de.fff.ccgt.domain.model.PitchReading
import kotlin.collections.plusAssign

class AudioPipeline(
    private val sampleRateHz: Int,
    private val frameSize: Int = DEFAULT_FRAME_SIZE,
    private val hopSize: Int = DEFAULT_HOP_SIZE,
    private val preprocessor: SignalPreprocessor = SignalPreprocessor(sampleRateHz),
    private val detector: PitchDetector = YinPitchDetector(),
    private val smoother: PitchSmoother = PitchSmoother(),
    private val minConfidence: Float = DEFAULT_MIN_CONFIDENCE,
    private val spectralProfiler: SpectralProfiler = InMemorySpectralProfileStore(),
    private val spectralFilter: SpectralFilter = SpectralNegativeFilter()
) {

    init {
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(frameSize > 0) { "frameSize must be positive" }
        require(hopSize in 1..frameSize) { "hopSize must be within 1..frameSize" }
        require(minConfidence in 0f..1f) { "minConfidence must be within 0..1" }
    }

    private val frame = FloatArray(frameSize)
    private val analysisBuffer = FloatArray(frameSize)
    private var filledSamples = 0
    private var nextFrameTimestampNanos = 0L
    private val hopDurationNanos = hopSize * NANOS_PER_SECOND / sampleRateHz
    private var spectrumTransform: SpectralTransform? = null

    @Volatile
    private var spectrumEnabled = false

    @Volatile
    var spectrumListener: ((SpectrumFrame) -> Unit)? = null

    fun setSpectrumEnabled(enabled: Boolean) {
        spectrumEnabled = enabled
    }

    fun process(samples: FloatArray): List<PitchReading?> {
        if (samples.isEmpty()) return emptyList()

        val results = ArrayList<PitchReading?>(1)
        var offset = 0
        while (offset < samples.size) {
            val copyCount = minOf(frameSize - filledSamples, samples.size - offset)
            samples.copyInto(
                destination = frame,
                destinationOffset = filledSamples,
                startIndex = offset,
                endIndex = offset + copyCount
            )
            filledSamples += copyCount
            offset += copyCount

            if (filledSamples == frameSize) {
                results += analyzeFrame()
                shiftFrame()
            }
        }
        return results
    }

    fun reset() {
        filledSamples = 0
        nextFrameTimestampNanos = 0L
        smoother.reset()
        preprocessor.reset()
    }

    private fun analyzeFrame(): PitchReading? {
        val timestampNanos = nextFrameTimestampNanos
        nextFrameTimestampNanos += hopDurationNanos

        frame.copyInto(analysisBuffer)
        val hasSignal = preprocessor.process(analysisBuffer)
        emitSpectrumFrame()
        val reading = if (hasSignal) detector.detect(analysisBuffer, sampleRateHz) else null

        val selectedReading = when {
            reading == null || reading.confidence < minConfidence -> null

            reading.confidence >= spectralProfiler.goodSampleMinConfidence -> {
                spectralProfiler.record(
                    samples = analysisBuffer,
                    sampleRateHz = sampleRateHz,
                    frequencyHz = reading.frequencyHz,
                    confidence = reading.confidence
                )
                reading
            }

            else -> {
                val profile = spectralProfiler.findProfile(reading.frequencyHz)
                val filteredReading = profile?.let { knownProfile ->
                    spectralFilter.filter(
                        samples = analysisBuffer,
                        sampleRateHz = sampleRateHz,
                        profile = knownProfile,
                        currentFrequencyHz = reading.frequencyHz
                    )?.let { filteredSamples ->
                        detector.detect(filteredSamples, sampleRateHz)
                    }
                }
                if (filteredReading != null &&
                    filteredReading.confidence > reading.confidence
                ) {
                    filteredReading.copy(isRepaired = true)
                } else {
                    reading
                }
            }
        }
        return smoother.smooth(selectedReading, timestampNanos)
    }

    private fun emitSpectrumFrame() {
        if (!spectrumEnabled) return
        val listener = spectrumListener ?: return
        val transform = spectrumTransform
            ?: SpectralTransform(nextPowerOfTwo(frameSize)).also { spectrumTransform = it }
        listener(
            SpectrumFrame(
                sampleRateHz = sampleRateHz,
                magnitudes = transform.analyze(analysisBuffer).magnitudes()
            )
        )
    }

    private fun shiftFrame() {
        frame.copyInto(
            destination = frame,
            destinationOffset = 0,
            startIndex = hopSize,
            endIndex = frameSize
        )
        filledSamples = frameSize - hopSize
    }

    companion object {
        const val DEFAULT_FRAME_SIZE = 4096
        const val DEFAULT_HOP_SIZE = 2048
        const val DEFAULT_MIN_CONFIDENCE = 0.7f
        private const val NANOS_PER_SECOND = 1_000_000_000L
    }
}
