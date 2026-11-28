package de.fff.ccgt.domain.tuning

import de.fff.ccgt.domain.model.PitchReading
import de.fff.ccgt.domain.model.TuningStatus
import de.fff.ccgt.domain.model.TuningTarget
import de.fff.ccgt.domain.tuning.TuningEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TuningEvaluatorTest {

    private val evaluator = TuningEvaluator()

    @Test
    fun evaluatesConcertAAsInTune() {
        val state = evaluator.evaluate(PitchReading(440.0, 0.93f))

        assertEquals("A4", state.note.displayName)
        assertEquals(0.0, state.cents, 1e-9)
        assertEquals(TuningStatus.IN_TUNE, state.status)
        assertEquals(0.93f, state.confidence, 0.0f)
    }

    @Test
    fun detectsFlatPitch() {
        val state = evaluator.evaluate(PitchReading(438.0, 0.9f))

        assertEquals("A4", state.note.displayName)
        assertEquals(-7.89, state.cents, 0.1)
        assertEquals(TuningStatus.FLAT, state.status)
    }

    @Test
    fun detectsSharpPitch() {
        val state = evaluator.evaluate(PitchReading(442.0, 0.9f))

        assertEquals("A4", state.note.displayName)
        assertEquals(7.85, state.cents, 0.1)
        assertEquals(TuningStatus.SHARP, state.status)
    }

    @Test
    fun mapsToNearestChromaticNoteBeforeEvaluating() {
        val state = evaluator.evaluate(PitchReading(455.0, 0.9f))

        assertEquals("A#4", state.note.displayName)
        assertEquals(-41.96, state.cents, 0.1)
        assertEquals(TuningStatus.FLAT, state.status)
    }

    @Test
    fun appliesConfiguredInTuneTolerance() {
        val reading = PitchReading(435.0, 0.9f)

        assertEquals(TuningStatus.FLAT, evaluator.evaluate(reading).status)
        assertEquals(TuningStatus.IN_TUNE, TuningEvaluator(20.0).evaluate(reading).status)
    }

    @Test
    fun honorsReferencePitch() {
        val baroque = TuningTarget(415.0)
        val standard = TuningTarget(442.0)

        val exact = evaluator.evaluate(PitchReading(415.0, 0.9f), baroque)
        assertEquals("A4", exact.note.displayName)
        assertEquals(0.0, exact.cents, 1e-9)
        assertEquals(TuningStatus.IN_TUNE, exact.status)

        val flat = evaluator.evaluate(PitchReading(440.0, 0.9f), standard)
        assertEquals("A4", flat.note.displayName)
        assertTrue(flat.cents < 0.0)
        assertEquals(TuningStatus.FLAT, flat.status)
    }

    @Test
    fun rejectsInvalidTolerance() {
        assertThrows(IllegalArgumentException::class.java) { TuningEvaluator(-0.1) }
        assertThrows(IllegalArgumentException::class.java) { TuningEvaluator(Double.NaN) }
    }

    @Test
    fun rejectsInvalidPitchReading() {
        assertThrows(IllegalArgumentException::class.java) {
            evaluator.evaluate(PitchReading(0.0, 1.0f))
        }
        assertThrows(IllegalArgumentException::class.java) {
            evaluator.evaluate(PitchReading(Double.NaN, 1.0f))
        }
    }
}
