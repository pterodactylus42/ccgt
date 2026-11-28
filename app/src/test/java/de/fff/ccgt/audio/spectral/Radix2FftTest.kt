package de.fff.ccgt.audio.spectral

import de.fff.ccgt.audio.spectral.Radix2Fft
import de.fff.ccgt.audio.spectral.nextPowerOfTwo
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

class Radix2FftTest {

    @Test
    fun transformsDcSignalToFirstBin() {
        val fft = Radix2Fft(8)
        val real = DoubleArray(8) { 1.0 }
        val imaginary = DoubleArray(8)

        fft.forward(real, imaginary)

        assertEquals(8.0, real[0], 1e-9)
        assertEquals(0.0, imaginary[0], 1e-9)
    }

    @Test
    fun detectsSingleFrequencyBin() {
        val size = 16
        val fft = Radix2Fft(size)
        val real = DoubleArray(size) { index -> sin(2.0 * PI * 3 * index / size) }
        val imaginary = DoubleArray(size)

        fft.forward(real, imaginary)

        assertEquals(size / 2.0, hypot(real[3], imaginary[3]), 1e-9)
        assertEquals(size / 2.0, hypot(real[size - 3], imaginary[size - 3]), 1e-9)
    }

    @Test
    fun forwardAndInverseRoundTripSignal() {
        val fft = Radix2Fft(16)
        val original = DoubleArray(16) { index -> (index * 0.37).coerceAtMost(1.0) - 0.25 }
        val real = original.copyOf()
        val imaginary = DoubleArray(16)

        fft.forward(real, imaginary)
        fft.inverse(real, imaginary)

        assertArrayEquals(original, real, 1e-9)
        assertArrayEquals(DoubleArray(16), imaginary, 1e-9)
    }

    @Test
    fun rejectsNonPowerOfTwoSize() {
        assertThrows(IllegalArgumentException::class.java) {
            Radix2Fft(12)
        }
    }

    @Test
    fun computesNextPowerOfTwo() {
        assertEquals(1, nextPowerOfTwo(1))
        assertEquals(16, nextPowerOfTwo(9))
        assertEquals(4096, nextPowerOfTwo(4096))
    }
}
