package de.fff.ccgt.ui.tuner

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class CentsDisplayTest {

    @Test
    fun deadbandsAndRoundsCents() {
        assertEquals(0.0, displayCents(0.49), 0.0)
        assertEquals(0.0, displayCents(-0.49), 0.0)
        assertEquals(1.0, displayCents(0.5), 0.0)
        assertEquals(-1.0, displayCents(-0.6), 0.0)
        assertEquals(2.0, displayCents(2.4), 0.0)
        assertEquals(3.0, displayCents(2.6), 0.0)
        assertEquals(0.0, displayCents(Double.NaN), 0.0)
    }

    @Test
    fun formatsWholeCentsWithSign() {
        withLocale(Locale.US) {
            assertEquals("0", formatCentsValue(0.0))
            assertEquals("0", formatCentsValue(0.49))
            assertEquals("+2", formatCentsValue(1.6))
            assertEquals("-3", formatCentsValue(-2.6))
            assertEquals("+50", formatCentsValue(50.4))
        }
    }

    private fun withLocale(locale: Locale, block: () -> Unit) {
        val previous = Locale.getDefault()
        Locale.setDefault(locale)
        try {
            block()
        } finally {
            Locale.setDefault(previous)
        }
    }
}
