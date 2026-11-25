package com.example.vibetuner.audio.spectral

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal class Radix2Fft(val size: Int) {

    init {
        require(size >= 2) { "size must be at least 2" }
        require(size and (size - 1) == 0) { "size must be a power of two" }
    }

    private val cosTable = DoubleArray(size / 2) { index ->
        cos(2.0 * PI * index / size)
    }
    private val sinTable = DoubleArray(size / 2) { index ->
        sin(2.0 * PI * index / size)
    }

    fun forward(real: DoubleArray, imaginary: DoubleArray) {
        require(real.size == size) { "real must have size $size" }
        require(imaginary.size == size) { "imaginary must have size $size" }
        transform(real, imaginary, inverse = false)
    }

    fun inverse(real: DoubleArray, imaginary: DoubleArray) {
        require(real.size == size) { "real must have size $size" }
        require(imaginary.size == size) { "imaginary must have size $size" }
        transform(real, imaginary, inverse = true)
        val scale = 1.0 / size
        for (index in 0 until size) {
            real[index] *= scale
            imaginary[index] *= scale
        }
    }

    private fun transform(real: DoubleArray, imaginary: DoubleArray, inverse: Boolean) {
        var reversed = 0
        for (index in 1 until size) {
            var bit = size shr 1
            while (reversed and bit != 0) {
                reversed = reversed xor bit
                bit = bit shr 1
            }
            reversed = reversed or bit
            if (index < reversed) {
                val realValue = real[index]
                real[index] = real[reversed]
                real[reversed] = realValue
                val imaginaryValue = imaginary[index]
                imaginary[index] = imaginary[reversed]
                imaginary[reversed] = imaginaryValue
            }
        }

        var length = 2
        while (length <= size) {
            val halfLength = length / 2
            val tableStep = size / length
            var start = 0
            while (start < size) {
                var offset = 0
                while (offset < halfLength) {
                    val tableIndex = offset * tableStep
                    val cosine = cosTable[tableIndex]
                    val sine = if (inverse) sinTable[tableIndex] else -sinTable[tableIndex]
                    val evenIndex = start + offset
                    val oddIndex = evenIndex + halfLength
                    val oddReal = real[oddIndex] * cosine - imaginary[oddIndex] * sine
                    val oddImaginary = real[oddIndex] * sine + imaginary[oddIndex] * cosine
                    real[oddIndex] = real[evenIndex] - oddReal
                    imaginary[oddIndex] = imaginary[evenIndex] - oddImaginary
                    real[evenIndex] += oddReal
                    imaginary[evenIndex] += oddImaginary
                    offset++
                }
                start += length
            }
            length = length shl 1
        }
    }
}

internal fun nextPowerOfTwo(value: Int): Int {
    require(value > 0) { "value must be positive" }
    var result = 1
    while (result < value) {
        result = result shl 1
    }
    return result
}
