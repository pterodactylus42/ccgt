package de.fff.ccgt.domain.tuning

import de.fff.ccgt.domain.model.PitchReading
import de.fff.ccgt.domain.model.TuningStatus
import de.fff.ccgt.domain.model.TuningTarget
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TuningStabilizerTest {

    private val target = TuningTarget()
    private var timestampNanos = 0L

    @Test
    fun keepsNoteNearSemitoneBoundaryUntilConfirmed() {
        val stabilizer = TuningStabilizer()

        val initial = stabilizer.stabilize(PitchReading(440.0, 0.95f), target, nextTimestamp())
        val firstBoundaryCrossing = stabilizer.stabilize(
            PitchReading(454.0, 0.95f),
            target,
            nextTimestamp()
        )
        val backInside = stabilizer.stabilize(
            PitchReading(451.0, 0.95f),
            target,
            nextTimestamp()
        )

        assertEquals("A4", requireNotNull(initial).note.displayName)
        assertEquals("A4", requireNotNull(firstBoundaryCrossing).note.displayName)
        assertEquals("A4", requireNotNull(backInside).note.displayName)

        stabilizer.stabilize(PitchReading(454.0, 0.95f), target, nextTimestamp())
        val confirmed = stabilizer.stabilize(
            PitchReading(454.0, 0.95f),
            target,
            nextTimestamp()
        )

        assertEquals("A#4", requireNotNull(confirmed).note.displayName)
    }

    @Test
    fun switchesImmediatelyOnLargeNoteJump() {
        val stabilizer = TuningStabilizer()
        stabilizer.stabilize(PitchReading(440.0, 0.95f), target, nextTimestamp())

        val result = stabilizer.stabilize(
            PitchReading(880.0, 0.95f),
            target,
            nextTimestamp()
        )

        assertEquals("A5", requireNotNull(result).note.displayName)
    }

    @Test
    fun holdsLastTuningForLowConfidenceReadings() {
        val stabilizer = TuningStabilizer()
        stabilizer.stabilize(PitchReading(440.0, 0.95f), target, 0L)

        val held = stabilizer.stabilize(
            PitchReading(442.0, 0.75f),
            target,
            100_000_000L
        )

        val tuning = requireNotNull(held)
        assertEquals("A4", tuning.note.displayName)
        assertEquals(0.0, tuning.cents, 1e-9)
        assertEquals(0.75f, tuning.confidence, 0.0f)
        assertTrue(tuning.isHeld)
    }

    @Test
    fun clearsLowConfidenceHoldAfterTimeout() {
        val stabilizer = TuningStabilizer()
        stabilizer.stabilize(PitchReading(440.0, 0.95f), target, 0L)
        stabilizer.stabilize(PitchReading(442.0, 0.75f), target, 100_000_000L)

        val expired = stabilizer.stabilize(
            PitchReading(442.0, 0.75f),
            target,
            500_000_000L
        )

        assertNull(expired)
    }

    @Test
    fun doesNotHoldLowConfidenceReadingWithoutStableTuning() {
        val stabilizer = TuningStabilizer()

        val result = stabilizer.stabilize(
            PitchReading(442.0, 0.75f),
            target,
            nextTimestamp()
        )

        assertNull(result)
    }

    @Test
    fun appliesInTuneStatusHysteresis() {
        val stabilizer = TuningStabilizer()

        val inTune = stabilizer.stabilize(
            PitchReading(frequencyAtCents(0.0), 0.95f),
            target,
            nextTimestamp()
        )
        val justOutsideEnterThreshold = stabilizer.stabilize(
            PitchReading(frequencyAtCents(7.0), 0.95f),
            target,
            nextTimestamp()
        )
        val beyondExitThreshold = stabilizer.stabilize(
            PitchReading(frequencyAtCents(9.0), 0.95f),
            target,
            nextTimestamp()
        )
        val backInTune = stabilizer.stabilize(
            PitchReading(frequencyAtCents(3.0), 0.95f),
            target,
            nextTimestamp()
        )

        assertEquals(TuningStatus.IN_TUNE, requireNotNull(inTune).status)
        assertEquals(TuningStatus.IN_TUNE, requireNotNull(justOutsideEnterThreshold).status)
        assertEquals(TuningStatus.SHARP, requireNotNull(beyondExitThreshold).status)
        assertEquals(TuningStatus.IN_TUNE, requireNotNull(backInTune).status)
    }

    @Test
    fun resetClearsNoteLockAndLowConfidenceHold() {
        val stabilizer = TuningStabilizer()
        stabilizer.stabilize(PitchReading(440.0, 0.95f), target, 0L)

        stabilizer.reset()

        assertNull(stabilizer.stabilize(PitchReading(442.0, 0.75f), target, 1L))
        val newNote = stabilizer.stabilize(PitchReading(454.0, 0.95f), target, 2L)
        assertEquals("A#4", requireNotNull(newNote).note.displayName)
    }

    private fun frequencyAtCents(cents: Double): Double =
        440.0 * 2.0.pow(cents / 1200.0)

    private fun nextTimestamp(): Long {
        timestampNanos += 40_000_000L
        return timestampNanos
    }
}
