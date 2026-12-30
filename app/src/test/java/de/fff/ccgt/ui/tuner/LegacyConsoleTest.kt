package de.fff.ccgt.ui.tuner

import androidx.compose.ui.graphics.Color
import de.fff.ccgt.domain.model.Note
import de.fff.ccgt.domain.model.NoteName
import de.fff.ccgt.domain.model.TuningState
import de.fff.ccgt.domain.model.TuningStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyConsoleTest {

    @Test
    fun headerMatchesTheOriginalConsole() {
        assertEquals("-    .    .    .    *    .    .    .    +", LEGACY_CONSOLE_HEADER)
        assertEquals(41, LEGACY_CONSOLE_HEADER.length)
    }

    @Test
    fun noPitchMarksTheCenterWithI() {
        val row = legacyConsoleRow(Double.NaN)

        assertEquals(LEGACY_CONSOLE_WIDTH, row.length)
        assertEquals('I', row[LEGACY_CONSOLE_CENTER_INDEX])
        assertEquals(1, row.count { character -> character != ' ' })
    }

    @Test
    fun inTuneMarksTheCenter() {
        assertEquals(LEGACY_CONSOLE_CENTER_INDEX, legacyConsoleRow(0.0).indexOf('|'))
        assertEquals(LEGACY_CONSOLE_CENTER_INDEX, legacyConsoleRow(-3.0).indexOf('|'))
        assertEquals(LEGACY_CONSOLE_CENTER_INDEX, legacyConsoleRow(3.0).indexOf('|'))
    }

    @Test
    fun flatPitchMovesLeftOneColumnPerThreeCents() {
        assertEquals(19, legacyConsoleRow(-4.0).indexOf('>'))
        assertEquals(19, legacyConsoleRow(-5.0).indexOf('>'))
        assertEquals(18, legacyConsoleRow(-6.0).indexOf('>'))
        assertEquals(7, legacyConsoleRow(-40.0).indexOf('>'))
    }

    @Test
    fun flatPitchBeyondFortyCentsSticksToTheLeftEdge() {
        val row = legacyConsoleRow(-40.5)

        assertEquals('|', row[0])
        assertFalse(row.contains('>'))
    }

    @Test
    fun sharpPitchMovesRightOneColumnPerThreeCents() {
        assertEquals(21, legacyConsoleRow(4.0).indexOf('<'))
        assertEquals(21, legacyConsoleRow(5.0).indexOf('<'))
        assertEquals(22, legacyConsoleRow(6.0).indexOf('<'))
        assertEquals(33, legacyConsoleRow(40.0).indexOf('<'))
    }

    @Test
    fun sharpPitchBeyondFortyCentsSticksToTheRightEdge() {
        val row = legacyConsoleRow(40.5)

        assertEquals('|', row[LEGACY_CONSOLE_WIDTH - 1])
        assertFalse(row.contains('<'))
    }

    @Test
    fun ccgtIntroBigFigletIsCenteredInFullWidthConsoleRows() {
        assertEquals(
            listOf(
                "                              _   ",
                "                             | |  ",
                "   ___      ___      __ _    | |_ ",
                "  / __|    / __|    / _` |   | __|",
                " | (__    | (__    | (_| |   | |_ ",
                "  \\___|    \\___|    \\__, |    \\__|",
                "                     __/ |        ",
                "                    |___/         "
            ),
            LEGACY_CONSOLE_INTRO_ART
        )
        assertEquals(8, LEGACY_CONSOLE_INTRO_ART.size)
        assertEquals(34, LEGACY_CONSOLE_INTRO_ART.first().length)
        assertEquals(LEGACY_CONSOLE_INTRO_ART.size, LEGACY_CONSOLE_INTRO_ROWS.size)
        LEGACY_CONSOLE_INTRO_ROWS.zip(LEGACY_CONSOLE_INTRO_ART).forEach { (row, artRow) ->
            val padding = LEGACY_CONSOLE_WIDTH - artRow.length
            val leftPadding = padding / 2
            assertEquals(
                " ".repeat(leftPadding) + artRow + " ".repeat(padding - leftPadding),
                row
            )
        }
    }

    @Test
    fun consoleTextAlwaysPadsToTwentyRowsWithBlankLinesBetweenThem() {
        val row = legacyConsoleRow(0.0)
        val lines = legacyConsoleText(listOf(row)).split('\n')

        assertEquals(LEGACY_CONSOLE_LINE_COUNT, lines.size)
        assertEquals(LEGACY_CONSOLE_HEADER, lines[0])
        assertEquals("", lines[1])
        assertEquals(row, lines[2])
        for (index in 3 until LEGACY_CONSOLE_LINE_COUNT) {
            assertEquals(
                if (index % 2 == 0) LEGACY_CONSOLE_BLANK_ROW else "",
                lines[index]
            )
        }
    }

    @Test
    fun consoleTextKeepsOnlyTheTwentyNewestRows() {
        val rows = (0 until 25).map { index -> legacyConsoleRow(index.toDouble()) }
        val lines = legacyConsoleText(rows).split('\n')

        assertEquals(LEGACY_CONSOLE_LINE_COUNT, lines.size)
        assertEquals(rows[0], lines[2])
        assertEquals(rows[19], lines[40])
    }

    @Test
    fun consoleCentsRequiresALiveConfidentReading() {
        val tuning = TuningState(
            note = Note(NoteName.A, 4),
            cents = 2.0,
            status = TuningStatus.IN_TUNE,
            confidence = 0.95f
        )
        val state = TunerUiState(isListening = true, tuning = tuning)

        assertEquals(2.0, legacyConsoleCents(state), 0.0)
        assertEquals(
            2.0,
            legacyConsoleCents(
                state.copy(tuning = tuning.copy(confidence = LOW_CONFIDENCE_THRESHOLD))
            ),
            0.0
        )
        assertTrue(legacyConsoleCents(state.copy(tuning = tuning.copy(isHeld = true))).isNaN())
        assertTrue(legacyConsoleCents(state.copy(tuning = tuning.copy(confidence = 0.79f))).isNaN())
        assertTrue(legacyConsoleCents(state.copy(isListening = false)).isNaN())
        assertTrue(legacyConsoleCents(state.copy(tuning = null)).isNaN())
    }

    @Test
    fun pitchedTuningUsesTheAppConfidenceThreshold() {
        val tuning = TuningState(
            note = Note(NoteName.A, 4),
            cents = 1.0,
            status = TuningStatus.IN_TUNE,
            confidence = 0.95f
        )
        val state = TunerUiState(isListening = true, tuning = tuning)

        assertEquals(tuning, legacyPitchedTuning(state))
        assertEquals(
            tuning.copy(confidence = 0.85f),
            legacyPitchedTuning(state.copy(tuning = tuning.copy(confidence = 0.85f)))
        )
        assertNull(legacyPitchedTuning(state.copy(tuning = tuning.copy(confidence = 0.79f))))
        assertNull(legacyPitchedTuning(state.copy(isListening = false)))
    }

    @Test
    fun lowNoteAboveTheAppThresholdIsPitched() {
        val tuning = TuningState(
            note = Note(NoteName.E, 2),
            cents = 4.0,
            status = TuningStatus.FLAT,
            confidence = 0.85f
        )
        val state = TunerUiState(isListening = true, tuning = tuning)

        val pitched = legacyPitchedTuning(state)
        assertEquals(tuning, pitched)
        assertEquals("E", legacyNoteName(requireNotNull(pitched).note))
    }

    @Test
    fun noteNamesUseTheOriginalSlashSpelling() {
        assertEquals("C", legacyNoteName(Note(NoteName.C, 4)))
        assertEquals("C#/Db", legacyNoteName(Note(NoteName.C_SHARP, 4)))
        assertEquals("D#/Eb", legacyNoteName(Note(NoteName.D_SHARP, 4)))
        assertEquals("F#/Gb", legacyNoteName(Note(NoteName.F_SHARP, 4)))
        assertEquals("G#/Ab", legacyNoteName(Note(NoteName.G_SHARP, 4)))
        assertEquals("A#/Bb", legacyNoteName(Note(NoteName.A_SHARP, 4)))
        assertEquals("B", legacyNoteName(Note(NoteName.B, 4)))
    }

    @Test
    fun noteColorFollowsTheOriginalChromaticGradient() {
        assertEquals(Color.White, legacyNoteColor(null))
        assertEquals(Color(0, 250, 0), legacyNoteColor(0.0))
        assertEquals(Color(125, 125, 125), legacyNoteColor(50.0))
        assertEquals(Color(102, 148, 102), legacyNoteColor(-41.0))
    }

    @Test
    fun calibrationIndexUsesTheNearestOriginalPreset() {
        assertEquals(0, legacyCalibrationIndex(432.0))
        assertEquals(0, legacyCalibrationIndex(431.0))
        assertEquals(1, legacyCalibrationIndex(436.4))
        assertEquals(4, legacyCalibrationIndex(440.0))
        assertEquals(6, legacyCalibrationIndex(442.4))
        assertEquals(7, legacyCalibrationIndex(442.6))
        assertEquals(7, legacyCalibrationIndex(444.0))
    }
}
