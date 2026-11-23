package com.example.vibetuner.audio

import kotlin.math.PI
import kotlin.math.sqrt

class SignalPreprocessor(
    sampleRateHz: Int,
    private val minRms: Float = DEFAULT_MIN_RMS,
    highPassCutoffHz: Double = DEFAULT_HIGH_PASS_CUTOFF_HZ
) {

    init {
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(minRms >= 0f) { "minRms must not be negative" }
        require(highPassCutoffHz > 0.0) { "highPassCutoffHz must be positive" }
    }

    private val highPassFilter = OnePoleHighPassFilter(highPassCutoffHz, sampleRateHz)

    fun process(frame: FloatArray): Boolean {
        if (frame.isEmpty()) return false

        var sumOfSquares = 0.0
        for (index in frame.indices) {
            val filtered = highPassFilter.process(frame[index])
            frame[index] = filtered
            sumOfSquares += filtered * filtered
        }
        val rms = sqrt(sumOfSquares / frame.size).toFloat()
        return rms.isFinite() && rms >= minRms
    }

    fun reset() {
        highPassFilter.reset()
    }

    companion object {
        const val DEFAULT_MIN_RMS = 0.0035f
        const val DEFAULT_HIGH_PASS_CUTOFF_HZ = 25.0
    }
}

private class OnePoleHighPassFilter(cutoffHz: Double, sampleRateHz: Int) {
    private val smoothingFactor: Float
    private var previousInput = 0f
    private var previousOutput = 0f

    init {
        val timeStep = 1.0 / sampleRateHz
        val timeConstant = 1.0 / (2.0 * PI * cutoffHz)
        smoothingFactor = (timeConstant / (timeConstant + timeStep)).toFloat()
    }

    fun process(input: Float): Float {
        val output = smoothingFactor * (previousOutput + input - previousInput)
        previousInput = input
        previousOutput = output
        return output
    }

    fun reset() {
        previousInput = 0f
        previousOutput = 0f
    }
}
