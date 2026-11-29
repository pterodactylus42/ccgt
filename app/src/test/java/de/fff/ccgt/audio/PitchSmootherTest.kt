package de.fff.ccgt.audio

import de.fff.ccgt.domain.model.PitchReading
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PitchSmootherTest {

    private var timestampNanos = 0L

    @Test
    fun returnsStableReadingForStableInput() {
        val smoother = PitchSmoother()
        var result: PitchReading? = null

        repeat(6) {
            result = smoother.smooth(PitchReading(440.0, 0.95f), nextTimestamp())
        }

        val reading = requireNotNull(result)
        assertEquals(440.0, reading.frequencyHz, 0.001)
        assertEquals(0.95f, reading.confidence, 0.001f)
    }

    @Test
    fun rejectsSingleOutlier() {
        val smoother = PitchSmoother()
        repeat(5) {
            smoother.smooth(PitchReading(440.0, 0.95f), nextTimestamp())
        }

        val spike = smoother.smooth(PitchReading(453.0, 0.9f), nextTimestamp())
        val recovered = smoother.smooth(PitchReading(440.0, 0.95f), nextTimestamp())

        assertNotNull(spike)
        assertTrue(abs(TestSignals.centsBetween(requireNotNull(spike).frequencyHz, 440.0)) < 5.0)
        assertTrue(abs(TestSignals.centsBetween(requireNotNull(recovered).frequencyHz, 440.0)) < 1.0)
    }

    @Test
    fun followsConfirmedPitchChange() {
        val smoother = PitchSmoother()
        repeat(5) {
            smoother.smooth(PitchReading(440.0, 0.95f), nextTimestamp())
        }

        val first = smoother.smooth(PitchReading(453.0, 0.9f), nextTimestamp())
        val second = smoother.smooth(PitchReading(453.0, 0.9f), nextTimestamp())

        assertTrue(abs(TestSignals.centsBetween(requireNotNull(first).frequencyHz, 440.0)) < 5.0)
        assertEquals(453.0, requireNotNull(second).frequencyHz, 0.001)
    }

    @Test
    fun switchesImmediatelyOnLargeConfidentChange() {
        val smoother = PitchSmoother()
        repeat(5) {
            smoother.smooth(PitchReading(440.0, 0.95f), nextTimestamp())
        }

        val result = smoother.smooth(PitchReading(880.0, 0.95f), nextTimestamp())

        assertEquals(880.0, requireNotNull(result).frequencyHz, 0.001)
    }

    @Test
    fun holdsLastStableReadingDuringShortGap() {
        val smoother = PitchSmoother()
        smoother.smooth(PitchReading(440.0, 0.95f), 0L)

        val held = smoother.smooth(null, 100_000_000L)
        val expired = smoother.smooth(null, 400_000_000L)

        assertEquals(440.0, requireNotNull(held).frequencyHz, 0.001)
        assertNull(expired)
    }

    @Test
    fun resetsAfterLongGapAndStartsNewBaseline() {
        val smoother = PitchSmoother()
        smoother.smooth(PitchReading(440.0, 0.95f), 0L)

        assertNull(smoother.smooth(null, 500_000_000L))
        val result = smoother.smooth(PitchReading(330.0, 0.95f), 600_000_000L)

        assertEquals(330.0, requireNotNull(result).frequencyHz, 0.001)
    }

    @Test
    fun smoothsConfidenceChanges() {
        val smoother = PitchSmoother()
        repeat(6) {
            smoother.smooth(PitchReading(440.0, 0.95f), nextTimestamp())
        }

        val result = smoother.smooth(PitchReading(440.0, 0.7f), nextTimestamp())

        val confidence = requireNotNull(result).confidence
        assertTrue(confidence > 0.7f)
        assertTrue(confidence < 0.95f)
    }

    @Test
    fun propagatesRepairFlagFromLatestAcceptedReading() {
        val smoother = PitchSmoother()
        repeat(5) {
            smoother.smooth(PitchReading(440.0, 0.95f), nextTimestamp())
        }

        val repaired = smoother.smooth(
            PitchReading(440.0, 0.95f, isRepaired = true),
            nextTimestamp()
        )
        val normal = smoother.smooth(PitchReading(440.0, 0.95f), nextTimestamp())

        assertTrue(requireNotNull(repaired).isRepaired)
        assertFalse(requireNotNull(normal).isRepaired)
    }

    @Test
    fun resetClearsHistoryAndHoldState() {
        val smoother = PitchSmoother()
        smoother.smooth(PitchReading(440.0, 0.95f), 0L)

        smoother.reset()

        assertNull(smoother.smooth(null, 1L))
        assertEquals(
            330.0,
            requireNotNull(smoother.smooth(PitchReading(330.0, 0.95f), 2L)).frequencyHz,
            0.001
        )
    }

    @Test
    fun reducesJitterOfNoisyReadings() {
        val smoother = PitchSmoother()
        val inputCents = listOf(0.0, 3.0, -2.0, 4.0, -3.0, 2.0, -1.0, 3.0, -2.0, 1.0)
        val outputCents = inputCents.map { cents ->
            val frequencyHz = 440.0 * 2.0.pow(cents / 1200.0)
            val reading = smoother.smooth(PitchReading(frequencyHz, 0.9f), nextTimestamp())
            TestSignals.centsBetween(requireNotNull(reading).frequencyHz, 440.0)
        }

        assertTrue(standardDeviation(outputCents) < standardDeviation(inputCents))
    }

    @Test
    fun singleHistoryEntryBypassesSmoothingAndHold() {
        val smoother = PitchSmoother(historySize = 1)

        val result = smoother.smooth(PitchReading(440.0, 0.9f), 0L)

        assertEquals(440.0, requireNotNull(result).frequencyHz, 0.001)
        assertNull(smoother.smooth(null, 1L))
    }

    private fun nextTimestamp(): Long {
        timestampNanos += 40_000_000L
        return timestampNanos
    }

    private fun standardDeviation(values: List<Double>): Double {
        val mean = values.average()
        return sqrt(values.sumOf { value -> (value - mean) * (value - mean) } / values.size)
    }
}
