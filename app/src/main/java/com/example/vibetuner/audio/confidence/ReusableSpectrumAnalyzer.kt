package com.example.vibetuner.audio.confidence

import com.example.vibetuner.audio.spectral.Radix2Fft
import kotlin.math.hypot

internal class ReusableSpectrumAnalyzer(private val fftSize: Int) {

    init {
        require(fftSize >= 2 && fftSize and (fftSize - 1) == 0) {
            "fftSize must be a power of two of at least 2"
        }
    }

    val binCount: Int = fftSize / 2 + 1

    private val fft = Radix2Fft(fftSize)
    private val real = DoubleArray(fftSize)
    private val imaginary = DoubleArray(fftSize)

    fun analyze(samples: FloatArray, magnitude: FloatArray, power: FloatArray) {
        require(samples.size == fftSize) { "samples must contain $fftSize values" }
        require(magnitude.size == binCount) { "magnitude must contain $binCount bins" }
        require(power.size == binCount) { "power must contain $binCount bins" }

        real.fill(0.0)
        imaginary.fill(0.0)
        for (index in 0 until fftSize) {
            real[index] = samples[index].toDouble()
        }
        fft.forward(real, imaginary)
        for (bin in 0 until binCount) {
            val value = hypot(real[bin], imaginary[bin]).toFloat()
            magnitude[bin] = value
            power[bin] = value * value
        }
    }
}
