package de.fff.ccgt.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalStyleTest {

    @Test
    fun defaultColorIsAvailableInThePalette() {
        assertTrue(
            TerminalStyle.FONT_COLOR_OPTIONS.contains(TerminalStyle.DEFAULT_FONT_COLOR_ARGB)
        )
    }

    @Test
    fun normalizesTransparentColorsToOpaque() {
        assertEquals(
            0xFF66D9FF.toInt(),
            TerminalStyle.normalizeFontColor(0x0066D9FF)
        )
    }
}
