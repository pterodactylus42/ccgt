package de.fff.ccgt.domain.model

import de.fff.ccgt.domain.model.TuningTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TuningTargetTest {

    @Test
    fun defaultsToStandardConcertPitch() {
        assertEquals(440.0, TuningTarget().referenceA4Hz, 0.0)
    }

    @Test
    fun acceptsReferenceRangeBoundaries() {
        assertEquals(415.0, TuningTarget(415.0).referenceA4Hz, 0.0)
        assertEquals(466.0, TuningTarget(466.0).referenceA4Hz, 0.0)
    }

    @Test
    fun rejectsReferenceOutsideSupportedRange() {
        assertThrows(IllegalArgumentException::class.java) { TuningTarget(414.99) }
        assertThrows(IllegalArgumentException::class.java) { TuningTarget(466.01) }
    }

    @Test
    fun rejectsNonFiniteReference() {
        assertThrows(IllegalArgumentException::class.java) { TuningTarget(Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) {
            TuningTarget(Double.POSITIVE_INFINITY)
        }
    }
}
