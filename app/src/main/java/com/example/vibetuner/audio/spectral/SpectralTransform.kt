package com.example.vibetuner.audio.spectral

import kotlin.math.hypot

internal class SpectralFrame(
    val fftSize: Int,
    val real: DoubleArray,
    val imaginary: DoubleArray
) {
    val binCount: Int = fftSize / 2 + 1

    fun magnitudes(): FloatArray = FloatArray(binCount) { bin ->
        magnitudeAt(bin)
    }

    fun magnitudeAt(bin: Int): Float = hypot(real[bin], imaginary[bin]).toFloat()
}

internal class SpectralTransform(val fftSize: Int) {

    init {
        require(fftSize >= 2 && fftSize and (fftSize - 1) == 0) {
            "fftSize must be a power of two of at least 2"
        }
    }

    private val fft = Radix2Fft(fftSize)

    fun analyze(samples: FloatArray): SpectralFrame {
        require(samples.size <= fftSize) { "samples must not exceed fftSize" }
        val real = DoubleArray(fftSize)
        for (index in samples.indices) {
            real[index] = samples[index].toDouble()
        }
        val imaginary = DoubleArray(fftSize)
        fft.forward(real, imaginary)
        return SpectralFrame(fftSize = fftSize, real = real, imaginary = imaginary)
    }

    fun synthesize(frame: SpectralFrame): FloatArray {
        require(frame.fftSize == fftSize) { "frame fftSize must match transform fftSize" }
        val real = frame.real.copyOf()
        val imaginary = frame.imaginary.copyOf()
        fft.inverse(real, imaginary)
        return FloatArray(fftSize) { index -> real[index].toFloat() }
    }
}
