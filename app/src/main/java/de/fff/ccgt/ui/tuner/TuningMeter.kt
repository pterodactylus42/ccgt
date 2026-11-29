package de.fff.ccgt.ui.tuner

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.fff.ccgt.R
import de.fff.ccgt.domain.model.TuningState
import de.fff.ccgt.domain.model.TuningStatus
import de.fff.ccgt.ui.theme.TunerGreen
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun TuningMeter(
    tuning: TuningState?,
    isListening: Boolean,
    modifier: Modifier = Modifier,
    detectedFrequencyHz: Double? = null
) {
    val cents = tuning
        ?.let { state -> displayCents(state.cents).coerceIn(-50.0, 50.0).toFloat() }
        ?: 0f
    val needleCents = animateFloatAsState(
        targetValue = cents,
        animationSpec = spring(
            dampingRatio = NEEDLE_DAMPING_RATIO,
            stiffness = NEEDLE_STIFFNESS
        ),
        label = "tuningNeedle"
    ).value

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant
    val errorColor = MaterialTheme.colorScheme.error
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val needleColor = if (
        tuning != null &&
        isListening &&
        tuning.confidence >= LOW_CONFIDENCE_THRESHOLD
    ) {
        tuningStatusColor(tuning.status)
    } else {
        mutedColor.copy(alpha = 0.55f)
    }
    val frequencyLabel = detectedFrequencyHz
        ?.let { hz -> stringResource(R.string.frequency_value, formatFrequency(hz)) }
        ?: stringResource(R.string.value_unknown)
    val accessibilityDescription = tuning?.let { value ->
        stringResource(
            R.string.tuning_meter_description,
            frequencyLabel,
            stringResource(R.string.cents_value, formatCentsValue(value.cents)),
            tuningStatusLabel(value.status)
        )
    } ?: stringResource(R.string.tuning_meter_no_pitch)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(modifier = modifier) {
        Text(
            text = frequencyLabel,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
            color = if (detectedFrequencyHz != null) {
                MaterialTheme.colorScheme.onSurface
            } else {
                labelColor
            }
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp)
                .semantics { contentDescription = accessibilityDescription }
        ) {
            val trackWidth = 14.dp.toPx()
            val tickWidth = 2.dp.toPx()
            val center = Offset(size.width / 2f, size.height - 16.dp.toPx())
            val radius = min(
                size.width / 2f,
                size.height - 32.dp.toPx()
            ) * 0.86f
            val arcTopLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            fun pointAt(angleDegrees: Float, pointRadius: Float): Offset {
                val radians = Math.toRadians(angleDegrees.toDouble())
                return Offset(
                    x = center.x + pointRadius * cos(radians).toFloat(),
                    y = center.y + pointRadius * sin(radians).toFloat()
                )
            }

            drawArc(
                color = trackColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = trackWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = errorColor.copy(alpha = 0.16f),
                startAngle = 180f,
                sweepAngle = 81f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = trackWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = errorColor.copy(alpha = 0.16f),
                startAngle = 279f,
                sweepAngle = 81f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = trackWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = TunerGreen.copy(alpha = 0.3f),
                startAngle = 261f,
                sweepAngle = 18f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = trackWidth, cap = StrokeCap.Round)
            )

            for (tick in -50..50 step 10) {
                val angle = 270f + tick * 1.8f
                val outer = pointAt(angle, radius + trackWidth / 2f)
                val inner = pointAt(
                    angle,
                    radius - if (tick == 0) 22.dp.toPx() else 10.dp.toPx()
                )
                drawLine(
                    color = tickColor.copy(alpha = if (tick == 0) 0.9f else 0.45f),
                    start = inner,
                    end = outer,
                    strokeWidth = if (tick == 0) 3.dp.toPx() else tickWidth,
                    cap = StrokeCap.Round
                )
            }

            val needleAngle = 270f + needleCents * 1.8f
            val tip = pointAt(needleAngle, radius - 26.dp.toPx())
            drawLine(
                color = needleColor,
                start = center,
                end = tip,
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = needleColor,
                radius = 7.dp.toPx(),
                center = center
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
                color = labelColor
            )
            Text(
                text = stringResource(R.string.cents_center),
                style = MaterialTheme.typography.labelSmall,
                color = labelColor
            )
            Text(
                text = stringResource(R.string.cents_positive_max),
                style = MaterialTheme.typography.labelSmall,
                color = labelColor
            )
        }
    }
}

@Composable
private fun tuningStatusLabel(status: TuningStatus): String = when (status) {
    TuningStatus.IN_TUNE -> stringResource(R.string.status_in_tune)
    TuningStatus.FLAT -> stringResource(R.string.status_too_flat)
    TuningStatus.SHARP -> stringResource(R.string.status_too_sharp)
}

private const val LOW_CONFIDENCE_THRESHOLD = 0.8f
private const val NEEDLE_DAMPING_RATIO = 1f
private const val NEEDLE_STIFFNESS = 400f
