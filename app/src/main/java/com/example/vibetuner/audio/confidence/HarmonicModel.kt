package com.example.vibetuner.audio.confidence

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

internal object HarmonicModel {

    const val DEFAULT_PEAK_WIDTH_BINS = 1.5
    const val DEFAULT_MAX_HARMONICS = 24

    fun analyze(
        magnitude: FloatArray,
        f0Hz: Double,
        sampleRateHz: Int,
        fftSize: Int,
        maxHarmonics: Int = DEFAULT_MAX_HARMONICS
    ): FloatArray {
        val amplitudes = FloatArray(maxHarmonics)
        if (!f0Hz.isFinite() || f0Hz <= 0.0 || magnitude.isEmpty()) return amplitudes

        val binWidthHz = sampleRateHz.toDouble() / fftSize
        val nyquistHz = sampleRateHz / 2.0
        var peak = 0f
        for (harmonic in 1..maxHarmonics) {
            val frequencyHz = harmonic * f0Hz
            if (frequencyHz >= nyquistHz) break
            val centerBin = (frequencyHz / binWidthHz).roundToInt()
            var amplitude = 0f
            val firstBin = (centerBin - HARMONIC_SEARCH_BINS).coerceAtLeast(1)
            val lastBin = (centerBin + HARMONIC_SEARCH_BINS).coerceAtMost(magnitude.size - 1)
            for (bin in firstBin..lastBin) {
                if (magnitude[bin] > amplitude) {
                    amplitude = magnitude[bin]
                }
            }
            amplitudes[harmonic - 1] = amplitude
            if (amplitude > peak) {
                peak = amplitude
            }
        }
        if (peak <= 0f) return amplitudes
        for (index in amplitudes.indices) {
            amplitudes[index] /= peak
        }
        return amplitudes
    }

    fun renderShape(
        harmonicAmplitudes: FloatArray,
        fundamentalHz: Double,
        sampleRateHz: Int,
        fftSize: Int,
        binCount: Int,
        peakWidthBins: Double = DEFAULT_PEAK_WIDTH_BINS
    ): FloatArray {
        val shape = FloatArray(binCount)
        if (!fundamentalHz.isFinite() || fundamentalHz <= 0.0 || binCount == 0) return shape
        if (!peakWidthBins.isFinite() || peakWidthBins <= 0.0) return shape

        val binWidthHz = sampleRateHz.toDouble() / fftSize
        val nyquistHz = sampleRateHz / 2.0
        for (index in harmonicAmplitudes.indices) {
            val amplitude = harmonicAmplitudes[index]
            if (!amplitude.isFinite() || amplitude <= 0f) continue
            val frequencyHz = (index + 1) * fundamentalHz
            if (frequencyHz >= nyquistHz) break

            val centerBin = frequencyHz / binWidthHz
            val radius = ceil(peakWidthBins * PEAK_RADIUS_SIGMAS).toInt()
            val center = floor(centerBin).toInt()
            val firstBin = (center - radius).coerceAtLeast(0)
            val lastBin = (center + radius).coerceAtMost(binCount - 1)
            for (bin in firstBin..lastBin) {
                val delta = (bin - centerBin) / peakWidthBins
                shape[bin] += (amplitude * exp(-0.5 * delta * delta)).toFloat()
            }
        }

        var peak = 0f
        for (value in shape) {
            if (value > peak) peak = value
        }
        if (peak <= 0f) return shape
        for (index in shape.indices) {
            shape[index] /= peak
        }
        return shape
    }

    fun fitGain(magnitude: FloatArray, shape: FloatArray): Float {
        var numerator = 0.0
        var denominator = 0.0
        val size = min(magnitude.size, shape.size)
        for (index in 0 until size) {
            val shapeValue = shape[index].toDouble()
            if (shapeValue <= 0.0) continue
            numerator += magnitude[index] * shapeValue
            denominator += shapeValue * shapeValue
        }
        if (denominator <= 1e-12) return 0f
        val gain = numerator / denominator
        return if (gain.isFinite() && gain > 0.0) gain.toFloat() else 0f
    }

    fun estimateNoiseFloor(magnitude: FloatArray): Float {
        if (magnitude.isEmpty()) return 0f
        var sum = 0.0
        for (value in magnitude) {
            sum += value
        }
        val mean = sum / magnitude.size
        var lowSum = 0.0
        var lowCount = 0
        for (value in magnitude) {
            if (value <= mean) {
                lowSum += value
                lowCount++
            }
        }
        if (lowCount == 0) return 0f
        return (lowSum / lowCount).toFloat()
    }

    private const val HARMONIC_SEARCH_BINS = 2
    private const val PEAK_RADIUS_SIGMAS = 3.0
}
