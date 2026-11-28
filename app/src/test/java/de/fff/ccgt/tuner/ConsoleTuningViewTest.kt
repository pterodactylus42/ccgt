package de.fff.ccgt.tuner

import de.fff.ccgt.ui.tuner.buildFigletText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleTuningViewTest {

    @Test
    fun `figlet text has five equal width rows`() {
        val rows = buildFigletText("A#4").lines()

        assertEquals(5, rows.size)
        assertTrue(rows.all { row -> row.length == rows.first().length })
    }

    @Test
    fun `figlet text supports note names and statuses`() {
        val art = buildFigletText("IN TUNE")

        assertEquals(5, art.lines().size)
        assertTrue(art.contains('#'))
    }

    @Test
    fun `figlet text falls back for unsupported characters`() {
        assertEquals(buildFigletText("A 4"), buildFigletText("A?4"))
    }
}
