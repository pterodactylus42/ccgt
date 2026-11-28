package de.fff.ccgt.domain.tuning

import de.fff.ccgt.domain.model.Note
import de.fff.ccgt.domain.model.NoteName
import de.fff.ccgt.domain.tuning.CentCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CentCalculatorTest {

    private val a4 = Note(NoteName.A, 4)

    @Test
    fun returnsZeroForMatchingFrequencies() {
        assertEquals(0.0, CentCalculator.centsBetween(440.0, 440.0), 1e-9)
    }

    @Test
    fun usesLogarithmicCentScale() {
        assertEquals(1200.0, CentCalculator.centsBetween(880.0, 440.0), 1e-9)
        assertEquals(-1200.0, CentCalculator.centsBetween(220.0, 440.0), 1e-9)
        assertEquals(100.0, CentCalculator.centsBetween(466.163761518, 440.0), 1e-6)
        assertEquals(50.0, CentCalculator.centsBetween(452.892984, 440.0), 1e-6)
    }

    @Test
    fun matchesDocumentedReferenceExample() {
        assertEquals(-7.85, CentCalculator.centsBetween(440.0, 442.0), 0.01)
        assertEquals(7.85, CentCalculator.centsBetween(442.0, 440.0), 0.01)
    }

    @Test
    fun calculatesCentsFromTargetNote() {
        assertEquals(0.0, CentCalculator.centsFromTarget(440.0, a4, 440.0), 1e-9)
        assertEquals(7.85, CentCalculator.centsFromTarget(442.0, a4, 440.0), 0.01)
        assertEquals(-7.85, CentCalculator.centsFromTarget(440.0, a4, 442.0), 0.01)
    }

    @Test
    fun rejectsInvalidFrequencies() {
        assertThrows(IllegalArgumentException::class.java) {
            CentCalculator.centsBetween(0.0, 440.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CentCalculator.centsBetween(440.0, -1.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CentCalculator.centsBetween(Double.NaN, 440.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CentCalculator.centsBetween(440.0, Double.POSITIVE_INFINITY)
        }
    }
}
