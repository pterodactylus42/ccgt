package de.fff.ccgt.ui.tuner

import androidx.compose.ui.graphics.Color
import de.fff.ccgt.domain.model.Note
import de.fff.ccgt.domain.model.TuningState
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

internal const val LEGACY_CONSOLE_ROWS = 20
internal const val LEGACY_CONSOLE_WIDTH = 41
internal const val LEGACY_CONSOLE_CENTER_INDEX = 20
internal const val LEGACY_CONSOLE_LINE_COUNT = LEGACY_CONSOLE_ROWS * 2 + 1
internal const val LEGACY_CONSOLE_UPDATE_INTERVAL_MS = 127L
internal const val LEGACY_CONSOLE_HEADER = "-    .    .    .    *    .    .    .    +"
internal val LEGACY_CONSOLE_BLANK_ROW = " ".repeat(LEGACY_CONSOLE_WIDTH)
internal val LEGACY_CONSOLE_INTRO_ART = listOf(
    "                              _   ",
    "                             | |  ",
    "   ___      ___      __ _    | |_ ",
    "  / __|    / __|    / _` |   | __|",
    " | (__    | (__    | (_| |   | |_ ",
    "  \\___|    \\___|    \\__, |    \\__|",
    "                     __/ |        ",
    "                    |___/         "
)
internal val LEGACY_CONSOLE_INTRO_ROWS: List<String> =
    legacyConsoleCenteredRows(LEGACY_CONSOLE_INTRO_ART)

internal val LEGACY_CALIBRATION_FREQUENCIES_HZ = listOf(
    432.0,
    437.0,
    438.0,
    439.0,
    440.0,
    441.0,
    442.0,
    443.0
)

private val LEGACY_NOTE_NAMES = listOf(
    "C",
    "C#/Db",
    "D",
    "D#/Eb",
    "E",
    "F",
    "F#/Gb",
    "G",
    "G#/Ab",
    "A",
    "A#/Bb",
    "B"
)

internal fun legacyConsoleCenteredRows(lines: List<String>): List<String> =
    lines.map { line ->
        val padding = (LEGACY_CONSOLE_WIDTH - line.length).coerceAtLeast(0)
        val leftPadding = padding / 2
        " ".repeat(leftPadding) + line + " ".repeat(padding - leftPadding)
    }

internal fun legacyConsoleRow(cents: Double): String {
    val row = CharArray(LEGACY_CONSOLE_WIDTH) { ' ' }
    if (cents.isNaN()) {
        row[LEGACY_CONSOLE_CENTER_INDEX] = 'I'
        return row.concatToString()
    }

    val approximateCents = cents.toInt()
    when {
        cents < -3.0 -> {
            if (cents < -40.0) {
                row[0] = '|'
            } else {
                row[LEGACY_CONSOLE_CENTER_INDEX + approximateCents / 3] = '>'
            }
        }

        cents > 3.0 -> {
            if (cents > 40.0) {
                row[LEGACY_CONSOLE_WIDTH - 1] = '|'
            } else {
                row[LEGACY_CONSOLE_CENTER_INDEX + approximateCents / 3] = '<'
            }
        }

        else -> row[LEGACY_CONSOLE_CENTER_INDEX] = '|'
    }
    return row.concatToString()
}

internal fun legacyConsoleText(rows: List<String>): String = buildString {
    append(LEGACY_CONSOLE_HEADER)
    for (index in 0 until LEGACY_CONSOLE_ROWS) {
        // v1.53 appended a newline to every row and then another one in withHeader(),
        // so each row is followed by an empty line.
        append("\n\n")
        append(rows.getOrNull(index) ?: LEGACY_CONSOLE_BLANK_ROW)
    }
}

internal fun legacyConsoleCents(state: TunerUiState): Double {
    val tuning = legacyPitchedTuning(state) ?: return Double.NaN
    return tuning.cents
}

internal fun legacyPitchedTuning(state: TunerUiState): TuningState? {
    if (!state.isListening) return null
    return state.tuning?.takeIf { tuning ->
        !tuning.isHeld && tuning.confidence >= LOW_CONFIDENCE_THRESHOLD
    }
}

internal fun legacyNoteName(note: Note): String = LEGACY_NOTE_NAMES[note.name.semitone]

internal fun legacyNoteColor(cents: Double?): Color {
    if (cents == null) return Color.White
    val octet = (250.0 * abs(cents) / 100.0).toInt().coerceIn(0, 250)
    return Color(octet, 250 - octet, octet)
}

internal fun legacyCalibrationIndex(referenceA4Hz: Double): Int =
    LEGACY_CALIBRATION_FREQUENCIES_HZ.indices.minByOrNull { index ->
        abs(LEGACY_CALIBRATION_FREQUENCIES_HZ[index] - referenceA4Hz)
    } ?: LEGACY_CALIBRATION_FREQUENCIES_HZ.indexOf(440.0)

internal fun formatLegacyFrequency(frequencyHz: Double): String {
    val format = NumberFormat.getNumberInstance(Locale.getDefault())
    format.minimumFractionDigits = 2
    format.maximumFractionDigits = 2
    return format.format(frequencyHz)
}
