package com.example.vibetuner.ui.tuner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vibetuner.R
import com.example.vibetuner.domain.tuning.TuningEvaluator
import com.example.vibetuner.ui.theme.TunerGreen
import kotlin.math.abs

@Composable
fun PitchHistogram(
    samples: List<PitchSample>,
    isListening: Boolean,
    isSlowScroll: Boolean,
    onToggleScrollSpeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val rowHeight = with(density) { ROW_HEIGHT.toPx() }
    val horizontalPadding = with(density) { 8.dp.toPx() }
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant
    val errorColor = MaterialTheme.colorScheme.error
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val speedLabel = stringResource(
        if (isSlowScroll) R.string.histogram_speed_slow else R.string.histogram_speed_normal
    )
    val speedDescription = stringResource(
        if (isSlowScroll) {
            R.string.histogram_speed_slow_description
        } else {
            R.string.histogram_speed_normal_description
        }
    )
    val toggleSpeedLabel = stringResource(
        if (isSlowScroll) {
            R.string.histogram_switch_to_normal_speed
        } else {
            R.string.histogram_switch_to_slow_speed
        }
    )
    val accessibilityDescription = if (samples.isEmpty()) {
        stringResource(R.string.pitch_histogram_empty_description, speedDescription)
    } else {
        stringResource(R.string.pitch_histogram_description, samples.size, speedDescription)
    }

    var frameTimeNanos by remember { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(samples.isEmpty()) {
        if (samples.isEmpty()) return@LaunchedEffect
        while (true) {
            withFrameNanos { frameTimeNanos = it }
        }
    }

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(HISTOGRAM_HEIGHT)
                .semantics { contentDescription = accessibilityDescription }
                .clickable(
                    onClickLabel = toggleSpeedLabel,
                    onClick = onToggleScrollSpeed
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val plotTop = 6.dp.toPx()
                val plotBottom = size.height - 6.dp.toPx()
                val plotLeft = horizontalPadding
                val plotRight = size.width - horizontalPadding
                val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
                val barHeight = rowHeight * 0.62f
                val barWidth = (plotWidth / (CENTS_RANGE / BIN_WIDTH_CENTS))
                    .coerceAtLeast(3.dp.toPx()) * 0.72f
                val rowIntervalMillis = if (isSlowScroll) {
                    SLOW_ROW_INTERVAL_MILLIS
                } else {
                    ROW_INTERVAL_MILLIS
                }
                val pixelsPerMillisecond = rowHeight / rowIntervalMillis

                fun xForCents(cents: Float): Float {
                    val clamped = cents.coerceIn(-CENTS_RANGE / 2f, CENTS_RANGE / 2f)
                    val fraction = (clamped + CENTS_RANGE / 2f) / CENTS_RANGE
                    return plotLeft + fraction * plotWidth
                }

                for (tick in -50..50 step 25) {
                    val x = xForCents(tick.toFloat())
                    drawLine(
                        color = gridColor.copy(alpha = if (tick == 0) 0.35f else 0.14f),
                        start = Offset(x, plotTop),
                        end = Offset(x, plotBottom),
                        strokeWidth = if (tick == 0) 1.5.dp.toPx() else 1.dp.toPx()
                    )
                }

                for (sample in samples) {
                    val ageMillis = ((frameTimeNanos - sample.timestampNanos) / NANOS_PER_MILLI)
                        .coerceAtLeast(0f)
                    val centerY = plotTop + rowHeight / 2f + ageMillis * pixelsPerMillisecond
                    if (centerY < plotTop - rowHeight || centerY > plotBottom + rowHeight) continue

                    val bottomFade = ((plotBottom - centerY) / (plotBottom - plotTop))
                        .coerceIn(0f, 1f)
                    val confidenceAlpha = when {
                        !isListening -> 0.35f
                        sample.confidence < LOW_CONFIDENCE_THRESHOLD -> 0.3f
                        else -> 0.95f
                    }
                    val alpha = confidenceAlpha * (0.2f + 0.8f * bottomFade)
                    val color = when {
                        abs(sample.cents) <= TuningEvaluator.DEFAULT_IN_TUNE_TOLERANCE_CENTS ->
                            TunerGreen

                        else -> errorColor
                    }
                    val x = xForCents(sample.cents.toFloat())
                    drawRoundRect(
                        color = color.copy(alpha = alpha.coerceIn(0.05f, 1f)),
                        topLeft = Offset(x - barWidth / 2f, centerY - barHeight / 2f),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barHeight / 2f)
                    )
                }
            }

            if (samples.isEmpty()) {
                Text(
                    text = stringResource(R.string.pitch_histogram_empty),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clearAndSetSemantics { },
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    color = mutedColor
                )
            }

            Text(
                text = speedLabel,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(50)
                    )
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(50)
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .clearAndSetSemantics { },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.cents_negative_max),
                style = MaterialTheme.typography.labelSmall,
                color = mutedColor
            )
            Text(
                text = stringResource(R.string.cents_center),
                style = MaterialTheme.typography.labelSmall,
                color = mutedColor
            )
            Text(
                text = stringResource(R.string.cents_positive_max),
                style = MaterialTheme.typography.labelSmall,
                color = mutedColor
            )
        }
    }
}

private val HISTOGRAM_HEIGHT = 188.dp
private val ROW_HEIGHT = 9.dp
private const val CENTS_RANGE = 100f
private const val BIN_WIDTH_CENTS = 2f
private const val ROW_INTERVAL_MILLIS = 92f
private const val SLOW_ROW_INTERVAL_MILLIS = 146f
private const val NANOS_PER_MILLI = 1_000_000f
private const val LOW_CONFIDENCE_THRESHOLD = 0.8f
