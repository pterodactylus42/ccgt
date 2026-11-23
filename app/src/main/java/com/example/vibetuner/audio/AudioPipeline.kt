package com.example.vibetuner.audio

import com.example.vibetuner.domain.model.PitchReading

class AudioPipeline(
    private val sampleRateHz: Int,
    private val frameSize: Int = DEFAULT_FRAME_SIZE,
    private val hopSize: Int = DEFAULT_HOP_SIZE,
    private val preprocessor: SignalPreprocessor = SignalPreprocessor(sampleRateHz),
    private val detector: PitchDetector = YinPitchDetector(),
    private val smoother: PitchSmoother = PitchSmoother(),
    private val minConfidence: Float = DEFAULT_MIN_CONFIDENCE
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
    private var consecutiveSilenceFrames = 0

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
        consecutiveSilenceFrames = 0
        smoother.reset()
        preprocessor.reset()
    }

    private fun analyzeFrame(): PitchReading? {
        frame.copyInto(analysisBuffer)
        val hasSignal = preprocessor.process(analysisBuffer)
        val reading = if (hasSignal) detector.detect(analysisBuffer, sampleRateHz) else null

        if (reading == null || reading.confidence < minConfidence) {
            consecutiveSilenceFrames++
            if (consecutiveSilenceFrames >= SILENCE_FRAMES_BEFORE_RESET) {
                smoother.reset()
            }
            return null
        }

        consecutiveSilenceFrames = 0
        return smoother.smooth(reading)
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
        private const val SILENCE_FRAMES_BEFORE_RESET = 2
    }
}
