package de.fff.ccgt.tuner

import de.fff.ccgt.ui.tuner.AudioFrameRateMeter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AudioFrameRateMeterTest {

    @Test
    fun `returns null until the minimum number of samples is reached`() {
        val meter = AudioFrameRateMeter()

        assertNull(meter.record(0L))
        assertNull(meter.record(10_000_000L))
        assertEquals(100f, meter.record(20_000_000L)!!, 0.001f)
    }

    @Test
    fun `calculates the rate from the sample timestamps`() {
        val meter = AudioFrameRateMeter(minimumSamples = 2)

        assertNull(meter.record(0L))
        assertEquals(60f, meter.record(16_666_667L)!!, 0.01f)
    }

    @Test
    fun `discards samples outside the rolling window`() {
        val meter = AudioFrameRateMeter(
            windowNanos = 25_000_000L,
            minimumSamples = 2
        )

        meter.record(0L)
        meter.record(10_000_000L)
        meter.record(20_000_000L)
        assertEquals(100f, meter.record(30_000_000L)!!, 0.001f)
        assertEquals(100f / 3f, meter.record(60_000_000L)!!, 0.001f)
    }

    @Test
    fun `reset clears collected samples`() {
        val meter = AudioFrameRateMeter(minimumSamples = 2)
        meter.record(0L)
        assertEquals(100f, meter.record(10_000_000L)!!, 0.001f)

        meter.reset()

        assertNull(meter.record(20_000_000L))
        assertEquals(100f, meter.record(30_000_000L)!!, 0.001f)
    }

    @Test
    fun `non increasing timestamp restarts the measurement`() {
        val meter = AudioFrameRateMeter(minimumSamples = 2)
        meter.record(0L)
        meter.record(10_000_000L)
        assertEquals(100f, meter.record(20_000_000L)!!, 0.001f)

        assertNull(meter.record(20_000_000L))
        assertEquals(100f, meter.record(30_000_000L)!!, 0.001f)
    }

    @Test
    fun `rejects invalid configuration`() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioFrameRateMeter(windowNanos = 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AudioFrameRateMeter(minimumSamples = 1)
        }
    }
}
