package com.example.vibetuner.domain.model

import org.junit.Assert.assertThrows
import org.junit.Test

class TuningStateTest {

    private val note = Note(NoteName.A, 4)

    @Test
    fun rejectsNonFiniteCents() {
        assertThrows(IllegalArgumentException::class.java) {
            TuningState(note, Double.NaN, TuningStatus.IN_TUNE, 0.9f)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TuningState(note, Double.POSITIVE_INFINITY, TuningStatus.IN_TUNE, 0.9f)
        }
    }

    @Test
    fun rejectsConfidenceOutsideValidRange() {
        assertThrows(IllegalArgumentException::class.java) {
            TuningState(note, 0.0, TuningStatus.IN_TUNE, -0.1f)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TuningState(note, 0.0, TuningStatus.IN_TUNE, 1.1f)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TuningState(note, 0.0, TuningStatus.IN_TUNE, Float.NaN)
        }
    }
}
