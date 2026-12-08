package de.fff.ccgt.ui.tuner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.fff.ccgt.R
import de.fff.ccgt.domain.model.TuningState
import de.fff.ccgt.domain.model.TuningStatus

@Composable
fun ConsoleTuningView(
    tuning: TuningState?,
    isListening: Boolean,
    isPaused: Boolean,
    detectedFrequencyHz: Double?,
    referenceA4Hz: Double,
    fontColor: Color,
    modifier: Modifier = Modifier
) {
    val noteText = tuning?.note?.displayName ?: stringResource(R.string.value_unknown)
    val frequencyText = detectedFrequencyHz?.let { frequencyHz ->
        stringResource(R.string.frequency_value, formatFrequency(frequencyHz))
    } ?: stringResource(R.string.value_unknown)
    val centsText = tuning?.let { state -> formatCentsValue(state.cents) }
        ?: stringResource(R.string.value_unknown)
    val statusText = consoleStatusText(tuning, isListening, isPaused)
    val statusDescription = consoleStatusDescription(tuning, isListening, isPaused)
    val dimColor = fontColor.copy(alpha = 0.55f)
    val statusColor = when (tuning?.status) {
        TuningStatus.IN_TUNE -> fontColor
        TuningStatus.FLAT,
        TuningStatus.SHARP -> fontColor.copy(alpha = 0.8f)

        null -> dimColor
    }
    val accessibilityDescription = stringResource(
        R.string.console_description,
        noteText,
        frequencyText,
        centsText,
        statusDescription
    )
    val noteFontSize = if (noteText.length > 2) 18.sp else 21.sp
    val shape = RoundedCornerShape(6.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ConsoleBackground, shape)
            .border(1.dp, fontColor.copy(alpha = 0.45f), shape)
            .padding(16.dp)
            .clearAndSetSemantics { contentDescription = accessibilityDescription },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.console_header),
            color = fontColor,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(fontColor.copy(alpha = 0.45f))
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ConsoleLine(
                text = stringResource(R.string.console_signal, frequencyText),
                color = dimColor
            )
            ConsoleLine(
                text = stringResource(R.string.console_reference, formatReference(referenceA4Hz)),
                color = dimColor
            )
        }
        Spacer(Modifier.height(4.dp))
        FigletText(
            text = noteText,
            color = fontColor,
            fontSize = noteFontSize,
            modifier = Modifier.fillMaxWidth()
        )
        FigletText(
            text = statusText,
            color = statusColor,
            fontSize = 8.sp,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ConsoleLine(
                text = stringResource(R.string.console_cents, centsText),
                color = dimColor
            )
            ConsoleLine(
                text = stringResource(
                    if (isListening) R.string.console_live else R.string.console_idle
                ),
                color = dimColor
            )
        }
    }
}

@Composable
private fun ConsoleLine(
    text: String,
    color: Color
) {
    Text(
        text = text,
        color = color,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        letterSpacing = 0.5.sp
    )
}

@Composable
private fun FigletText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier
) {
    val art = remember(text) { buildFigletText(text) }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = art,
            color = color,
            style = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = fontSize,
                lineHeight = fontSize,
                letterSpacing = 0.sp,
                shadow = Shadow(color = color.copy(alpha = 0.55f), blurRadius = 8f)
            ),
            softWrap = false,
            maxLines = CONSOLE_FIGLET_HEIGHT
        )
    }
}

@Composable
private fun consoleStatusText(
    tuning: TuningState?,
    isListening: Boolean,
    isPaused: Boolean
): String = when {
    tuning != null -> when (tuning.status) {
        TuningStatus.IN_TUNE -> stringResource(R.string.console_status_in_tune)
        TuningStatus.FLAT -> stringResource(R.string.console_status_flat)
        TuningStatus.SHARP -> stringResource(R.string.console_status_sharp)
    }

    isListening -> stringResource(R.string.console_status_listening)
    isPaused -> stringResource(R.string.console_status_paused)
    else -> stringResource(R.string.console_status_ready)
}

@Composable
private fun consoleStatusDescription(
    tuning: TuningState?,
    isListening: Boolean,
    isPaused: Boolean
): String = when {
    tuning != null -> when (tuning.status) {
        TuningStatus.IN_TUNE -> stringResource(R.string.status_in_tune)
        TuningStatus.FLAT -> stringResource(R.string.status_too_flat)
        TuningStatus.SHARP -> stringResource(R.string.status_too_sharp)
    }

    isListening -> stringResource(R.string.status_listening)
    isPaused -> stringResource(R.string.status_paused)
    else -> stringResource(R.string.status_ready)
}

private val ConsoleBackground = Color(0xFF07120A)
