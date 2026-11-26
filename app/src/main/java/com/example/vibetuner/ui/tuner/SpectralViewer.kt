package com.example.vibetuner.ui.tuner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vibetuner.R
import com.example.vibetuner.audio.spectral.SpectralProfile
import com.example.vibetuner.ui.theme.TunerGreen
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.roundToInt

@Composable
fun SpectralViewer(
    profiles: List<SpectralProfile>,
    selectedFrequencyHz: Double?,
    isLogScale: Boolean,
    onFrequencySelected: (Double) -> Unit,
    onToggleScale: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedProfile = profiles.selectedProfile(selectedFrequencyHz)
    val selectedIndex = selectedProfile?.let { profile -> profiles.indexOf(profile) } ?: -1
    val listState = rememberLazyListState()
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0) {
            listState.animateScrollToItem(selectedIndex)
        }
    }

    Column(modifier = modifier) {
        if (selectedProfile == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SPECTRUM_HEIGHT),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.spectrum_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = mutedColor
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.spectrum_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedColor,
                        textAlign = TextAlign.Center
                    )
                }
            }
            return@Column
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = stringResource(
                    R.string.frequency_value,
                    formatFrequency(selectedProfile.frequencyHz)
                ),
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = pluralStringResource(
                    R.plurals.spectrum_sample_count,
                    selectedProfile.sampleCount,
                    selectedProfile.sampleCount
                ),
                style = MaterialTheme.typography.bodySmall,
                color = mutedColor
            )
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(profiles.size) { index ->
                val profile = profiles[index]
                FilterChip(
                    selected = profile === selectedProfile,
                    onClick = { onFrequencySelected(profile.frequencyHz) },
                    label = {
                        Text(
                            text = stringResource(
                                R.string.frequency_value,
                                formatFrequency(profile.frequencyHz)
                            )
                        )
                    }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        val description = pluralStringResource(
            R.plurals.spectrum_description,
            selectedProfile.sampleCount,
            formatFrequency(selectedProfile.frequencyHz),
            selectedProfile.sampleCount
        )
        val scaleLabel = stringResource(
            if (isLogScale) R.string.spectrum_scale_log else R.string.spectrum_scale_linear
        )
        val toggleLabel = stringResource(
            if (isLogScale) R.string.spectrum_switch_to_linear else R.string.spectrum_switch_to_log
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "$description, $scaleLabel" }
                .clickable(onClickLabel = toggleLabel, onClick = onToggleScale)
        ) {
            SpectrumPlot(profile = selectedProfile, isLogScale = isLogScale)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isLogScale) {
                        stringResource(
                            R.string.frequency_value,
                            formatFrequency(SPECTRUM_MIN_LOG_FREQUENCY_HZ)
                        )
                    } else {
                        stringResource(R.string.spectrum_axis_low)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedColor
                )
                Text(
                    text = scaleLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedColor
                )
                Text(
                    text = stringResource(
                        R.string.frequency_value,
                        formatFrequency(selectedProfile.sampleRateHz / 2.0)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedColor
                )
            }
        }
    }
}

@Composable
private fun SpectrumPlot(
    profile: SpectralProfile,
    isLogScale: Boolean,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val fillColor = lineColor.copy(alpha = 0.22f)
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(SPECTRUM_HEIGHT)
    ) {
        val horizontalPadding = 8.dp.toPx()
        val verticalPadding = 12.dp.toPx()
        val left = horizontalPadding
        val right = (size.width - horizontalPadding).coerceAtLeast(left + 1f)
        val top = verticalPadding
        val bottom = (size.height - verticalPadding).coerceAtLeast(top + 1f)
        val plotWidth = right - left
        val plotHeight = bottom - top

        for (step in 1..3) {
            val y = top + plotHeight * step / 4f
            drawLine(
                color = gridColor.copy(alpha = 0.12f),
                start = Offset(left, y),
                end = Offset(right, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        val magnitudes = profile.magnitudes
        val columns = plotWidth.roundToInt().coerceAtLeast(1)
        val nyquistHz = profile.sampleRateHz / 2.0
        val binWidthHz = profile.sampleRateHz.toDouble() / profile.fftSize
        val logRange = ln(nyquistHz / SPECTRUM_MIN_LOG_FREQUENCY_HZ)
        val fillPath = Path()
        val outlinePath = Path()

        for (column in 0..columns) {
            val startBin: Int
            val endBin: Int
            if (isLogScale) {
                val startFrequency = SPECTRUM_MIN_LOG_FREQUENCY_HZ *
                    exp(logRange * column.toDouble() / (columns + 1))
                val endFrequency = SPECTRUM_MIN_LOG_FREQUENCY_HZ *
                    exp(logRange * (column + 1).toDouble() / (columns + 1))
                startBin = (startFrequency / binWidthHz)
                    .toInt()
                    .coerceIn(0, magnitudes.lastIndex)
                endBin = ceil(endFrequency / binWidthHz)
                    .toInt()
                    .coerceIn(startBin + 1, magnitudes.size)
            } else {
                startBin = (column.toLong() * magnitudes.size / (columns + 1))
                    .toInt()
                    .coerceIn(0, magnitudes.lastIndex)
                endBin = (((column + 1).toLong() * magnitudes.size) / (columns + 1))
                    .toInt()
                    .coerceIn(startBin + 1, magnitudes.size)
            }
            var peak = 0f
            for (bin in startBin until endBin) {
                if (magnitudes[bin] > peak) peak = magnitudes[bin]
            }

            val decibels = 20f * log10(peak.coerceAtLeast(MIN_DISPLAY_MAGNITUDE))
            val level = ((decibels - MIN_DISPLAY_DECIBELS) / -MIN_DISPLAY_DECIBELS)
                .coerceIn(0f, 1f)
            val x = left + plotWidth * column / columns
            val y = bottom - plotHeight * level

            if (column == 0) {
                outlinePath.moveTo(x, y)
                fillPath.moveTo(x, bottom)
                fillPath.lineTo(x, y)
            } else {
                outlinePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(right, bottom)
        fillPath.close()

        drawPath(fillPath, fillColor)
        drawPath(outlinePath, lineColor, style = Stroke(width = 1.5.dp.toPx()))

        val fundamentalFraction = if (isLogScale) {
            (ln(profile.frequencyHz.coerceAtLeast(SPECTRUM_MIN_LOG_FREQUENCY_HZ) /
                SPECTRUM_MIN_LOG_FREQUENCY_HZ) / logRange)
                .toFloat()
                .coerceIn(0f, 1f)
        } else {
            (profile.frequencyHz / nyquistHz).toFloat().coerceIn(0f, 1f)
        }
        val fundamentalX = left + plotWidth * fundamentalFraction
        drawLine(
            color = TunerGreen.copy(alpha = 0.65f),
            start = Offset(fundamentalX, top),
            end = Offset(fundamentalX, bottom),
            strokeWidth = 1.dp.toPx()
        )
    }
}

private fun List<SpectralProfile>.selectedProfile(
    selectedFrequencyHz: Double?
): SpectralProfile? {
    if (isEmpty()) return null
    if (selectedFrequencyHz == null || !selectedFrequencyHz.isFinite()) return first()
    return minByOrNull { profile ->
        abs(profile.frequencyHz - selectedFrequencyHz)
    }
}

private val SPECTRUM_HEIGHT = 220.dp
private const val MIN_DISPLAY_MAGNITUDE = 1e-4f
private const val MIN_DISPLAY_DECIBELS = -70f
private const val SPECTRUM_MIN_LOG_FREQUENCY_HZ = 20.0
