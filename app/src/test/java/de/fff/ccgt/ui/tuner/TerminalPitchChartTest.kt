package de.fff.ccgt.ui.tuner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalPitchChartTest {

    @Test
    fun returnsNoRowsWithoutSamples() {
        assertTrue(terminalHistogramLines(emptyList()).isEmpty())
    }

    @Test
    fun marksInTuneSampleAtCenter() {
        val line = terminalHistogramLines(
            listOf(PitchSample(timestampNanos = 0L, frequencyHz = 440.0, cents = 0.0, confidence = 0.95f)),
            maxRows = 1
        ).single()

        val bar = line.substringAfter('|').substringBeforeLast('|')
        assertEquals(bar.length / 2, bar.indexOf('#'))
        assertTrue(line.contains("440.0"))
        assertTrue(line.contains("+0"))
    }

    @Test
    fun marksOutOfTuneSampleOffCenter() {
        val line = terminalHistogramLines(
            listOf(PitchSample(timestampNanos = 0L, frequencyHz = 452.9, cents = 40.0, confidence = 0.9f)),
            maxRows = 1
        ).single()

        val bar = line.substringAfter('|').substringBeforeLast('|')
        assertTrue(bar.indexOf('*') > bar.length / 2)
        assertTrue(line.contains("+40"))
    }

    @Test
    fun keepsOnlyTheMostRecentRows() {
        val samples = (1..20).map { index ->
            PitchSample(
                timestampNanos = index.toLong(),
                frequencyHz = 440.0 + index,
                cents = 0.0,
                confidence = 0.95f
            )
        }

        val rows = terminalHistogramLines(samples, maxRows = 5)

        assertEquals(5, rows.size)
        assertTrue(rows.first().contains("456.0"))
        assertTrue(rows.last().contains("460.0"))
    }

    @Test
    fun slowSpacingShowsEveryOtherSample() {
        val samples = (1..20).map { index ->
            PitchSample(
                timestampNanos = index.toLong(),
                frequencyHz = 440.0 + index,
                cents = 0.0,
                confidence = 0.95f
            )
        }

        val rows = terminalHistogramLines(samples, maxRows = 5, sampleSpacing = 2)

        assertEquals(5, rows.size)
        assertTrue(rows.first().contains("452.0"))
        assertTrue(rows.last().contains("460.0"))
    }

    @Test
    fun axisShowsChartRange() {
        val axis = terminalHistogramAxis()

        assertTrue(axis.contains("-50"))
        assertTrue(axis.contains("+50"))
        assertTrue(axis.contains("|"))
    }
}
