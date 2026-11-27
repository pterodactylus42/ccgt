package com.example.vibetuner.audio.confidence

import kotlin.math.exp
import kotlin.math.roundToInt

internal object ConfidenceTestSignals {

    fun magnitudeSpectrum(
        f0Hz: Double,
        sampleRateHz: Int = 44_100,
        fftSize: Int = 2048,
        harmonicAmplitudes: List<Float> = listOf(1f),
        noiseFloor: Float = 0.0001f,
        peakWidthBins: Double = 1.5
    ): FloatArray {
        val binCount = fftSize / 2 + 1
        val magnitudes = FloatArray(binCount) { noiseFloor }
        val binWidthHz = sampleRateHz.toDouble() / fftSize
        val nyquistHz = sampleRateHz / 2.0

        harmonicAmplitudes.forEachIndexed { index, amplitude ->
            val frequencyHz = f0Hz * (index + 1)
            if (frequencyHz >= nyquistHz) return@forEachIndexed
            val centerBin = frequencyHz / binWidthHz
            val center = centerBin.roundToInt()
            val radius = 6
            val firstBin = (center - radius).coerceAtLeast(0)
            val lastBin = (center + radius).coerceAtMost(binCount - 1)
            for (bin in firstBin..lastBin) {
                val delta = (bin - centerBin) / peakWidthBins
                val value = (amplitude * exp(-0.5 * delta * delta)).toFloat()
                if (value > magnitudes[bin]) {
                    magnitudes[bin] = value
                }
            }
        }
        return magnitudes
    }

    fun powerSpectrum(magnitude: FloatArray): FloatArray =
        FloatArray(magnitude.size) { index -> magnitude[index] * magnitude[index] }

    fun binOf(frequencyHz: Double, sampleRateHz: Int = 44_100, fftSize: Int = 2048): Int =
        (frequencyHz * fftSize / sampleRateHz).roundToInt()
}
