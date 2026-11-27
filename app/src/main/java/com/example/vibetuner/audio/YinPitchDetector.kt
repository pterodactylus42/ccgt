package com.example.vibetuner.audio

import com.example.vibetuner.domain.model.PitchReading
import kotlin.math.abs

class YinPitchDetector(
    private val threshold: Float = DEFAULT_THRESHOLD,
    private val minFrequencyHz: Double = DEFAULT_MIN_FREQUENCY_HZ,
    private val maxFrequencyHz: Double = DEFAULT_MAX_FREQUENCY_HZ,
    private val returnLowConfidenceEstimates: Boolean = false
) : PitchDetector {

    init {
        require(threshold > 0f && threshold < 1f) { "threshold must be between 0 and 1" }
        require(minFrequencyHz > 0.0) { "minFrequencyHz must be positive" }
        require(maxFrequencyHz > minFrequencyHz) { "maxFrequencyHz must exceed minFrequencyHz" }
    }

    private var difference = FloatArray(0)
    private var cumulativeMean = FloatArray(0)

    override fun detect(samples: FloatArray, sampleRateHz: Int): PitchReading? {
        if (sampleRateHz <= 0 || samples.size < MIN_SAMPLE_COUNT) return null

        val minTau = (sampleRateHz / maxFrequencyHz).toInt().coerceAtLeast(2)
        val integrationWindow = samples.size / 2
        val maxPossibleTau = samples.size - integrationWindow - 1
        val maxTau = (sampleRateHz / minFrequencyHz).toInt().coerceAtMost(maxPossibleTau)
        if (maxTau <= minTau) return null

        ensureCapacity(maxTau + 2)
        computeDifference(samples, integrationWindow, maxTau)
        computeCumulativeMean(maxTau)

        var tau = minTau
        while (tau <= maxTau) {
            if (cumulativeMean[tau] < threshold) {
                while (tau + 1 <= maxTau && cumulativeMean[tau + 1] < cumulativeMean[tau]) {
                    tau++
                }
                break
            }
            tau++
        }
        if (tau > maxTau) {
            if (!returnLowConfidenceEstimates) return null
            tau = findLowestDifferenceTau(minTau, maxTau)
            if (tau < 0) return null
        }

        var refinedTau = tau.toDouble()
        if (tau > 1 && tau < maxTau) {
            val previous = cumulativeMean[tau - 1].toDouble()
            val current = cumulativeMean[tau].toDouble()
            val next = cumulativeMean[tau + 1].toDouble()
            val denominator = previous - 2.0 * current + next
            if (abs(denominator) > 1e-9) {
                val shift = ((previous - next) / (2.0 * denominator)).coerceIn(-1.0, 1.0)
                refinedTau += shift
            }
        }
        if (refinedTau <= 0.0) return null

        val frequencyHz = sampleRateHz / refinedTau
        if (frequencyHz < minFrequencyHz || frequencyHz > maxFrequencyHz) return null

        val confidence = (1.0 - cumulativeMean[tau]).coerceIn(0.0, 1.0).toFloat()
        return PitchReading(frequencyHz = frequencyHz, confidence = confidence)
    }

    private fun findLowestDifferenceTau(minTau: Int, maxTau: Int): Int {
        var bestTau = -1
        var bestValue = Float.MAX_VALUE
        for (tau in minTau..maxTau) {
            val value = cumulativeMean[tau]
            if (value < bestValue) {
                bestValue = value
                bestTau = tau
            }
        }
        return bestTau
    }

    private fun computeDifference(samples: FloatArray, integrationWindow: Int, maxTau: Int) {
        for (tau in 1..maxTau) {
            var sum = 0.0
            var index = 0
            while (index < integrationWindow) {
                val delta = samples[index] - samples[index + tau]
                sum += delta * delta
                index++
            }
            difference[tau] = sum.toFloat()
        }
    }

    private fun computeCumulativeMean(maxTau: Int) {
        cumulativeMean[0] = 1f
        var runningSum = 0.0
        for (tau in 1..maxTau) {
            runningSum += difference[tau]
            cumulativeMean[tau] = if (runningSum > 0.0) {
                (difference[tau].toDouble() * tau / runningSum).toFloat().coerceIn(0f, 10f)
            } else {
                1f
            }
        }
    }

    private fun ensureCapacity(requiredSize: Int) {
        if (difference.size < requiredSize) {
            difference = FloatArray(requiredSize)
            cumulativeMean = FloatArray(requiredSize)
        }
    }

    companion object {
        const val DEFAULT_THRESHOLD = 0.15f
        const val DEFAULT_MIN_FREQUENCY_HZ = 35.0
        const val DEFAULT_MAX_FREQUENCY_HZ = 2000.0
        private const val MIN_SAMPLE_COUNT = 512
    }
}
