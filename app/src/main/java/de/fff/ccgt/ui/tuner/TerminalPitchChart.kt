package de.fff.ccgt.ui.tuner

import de.fff.ccgt.domain.tuning.TuningEvaluator
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val TERMINAL_HISTOGRAM_ROWS = 18
internal const val TERMINAL_HISTOGRAM_WIDTH = 35

internal fun terminalHistogramLines(
    samples: List<PitchSample>,
    maxRows: Int = TERMINAL_HISTOGRAM_ROWS,
    width: Int = TERMINAL_HISTOGRAM_WIDTH,
    sampleSpacing: Int = 1
): List<String> {
    require(maxRows > 0) { "maxRows must be positive" }
    require(width >= 3) { "width must be at least 3" }
    require(sampleSpacing >= 1) { "sampleSpacing must be at least 1" }
    if (samples.isEmpty()) return emptyList()

    val window = samples.takeLast(maxRows * sampleSpacing)
    val selected = window
        .filterIndexed { index, _ -> (window.lastIndex - index) % sampleSpacing == 0 }
        .takeLast(maxRows)

    return selected.map { sample ->
        val cents = displayCents(sample.cents)
        val clamped = cents.coerceIn(-50.0, 50.0)
        val markerIndex = (((clamped + 50.0) / 100.0) * (width - 1))
            .roundToInt()
            .coerceIn(0, width - 1)
        val bar = CharArray(width) { '.' }
        bar[width / 2] = '|'
        val marker = if (abs(cents) <= TuningEvaluator.DEFAULT_IN_TUNE_TOLERANCE_CENTS) {
            '#'
        } else {
            '*'
        }
        bar[markerIndex] = marker

        val frequency = String.format(Locale.US, "%7.1f", sample.frequencyHz)
        val centsText = String.format(Locale.US, "%+4d", cents.roundToInt())
        "$frequency $centsText |${bar.concatToString()}|"
    }
}

internal fun terminalHistogramAxis(width: Int = TERMINAL_HISTOGRAM_WIDTH): String {
    require(width >= 3) { "width must be at least 3" }
    val prefix = " ".repeat(13)
    val axis = CharArray(width) { '-' }
    axis[width / 2] = '+'
    val labels = CharArray(width) { ' ' }
    putLabel(labels, "-50", 0)
    putLabel(labels, "0", width / 2)
    putLabel(labels, "+50", width - 3)
    return "$prefix|${axis.concatToString()}|\n" +
        "$prefix|${labels.concatToString()}|"
}

private fun putLabel(target: CharArray, text: String, start: Int) {
    for (index in text.indices) {
        val targetIndex = start + index
        if (targetIndex in target.indices) {
            target[targetIndex] = text[index]
        }
    }
}
