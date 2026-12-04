package de.fff.ccgt.ui.tuner

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.fff.ccgt.R
import kotlin.random.Random
import kotlinx.coroutines.delay

internal val TUNING_FORK_ASCII = listOf(
    "   __   __",
    "  /  \\ /  \\",
    "  |   |   |",
    "   \\_____/",
    "      |",
    "     / \\"
).joinToString(separator = "\n")

@Composable
internal fun AsciiTuningFork(
    onLongClick: () -> Unit,
    longClickLabel: String,
    blink: Boolean = false,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val description = stringResource(R.string.tuning_fork_logo)
    val blinkAlpha = remember { Animatable(1f) }

    LaunchedEffect(blink) {
        if (!blink) {
            blinkAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        while (true) {
            delay(Random.nextLong(BLINK_MIN_INTERVAL_MS, BLINK_MAX_INTERVAL_MS))
            repeat(2) {
                blinkAlpha.animateTo(BLINK_DIM_ALPHA, tween(BLINK_FADE_MS))
                blinkAlpha.animateTo(1f, tween(BLINK_FADE_MS))
                delay(BLINK_PAUSE_MS)
            }
        }
    }

    Text(
        text = TUNING_FORK_ASCII,
        modifier = modifier
            .combinedClickable(
                onClick = {},
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel
            )
            .semantics { contentDescription = description },
        color = color.copy(alpha = color.alpha * blinkAlpha.value),
        style = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp
        )
    )
}

private const val BLINK_MIN_INTERVAL_MS = 10_000L
private const val BLINK_MAX_INTERVAL_MS = 22_000L
private const val BLINK_FADE_MS = 140
private const val BLINK_PAUSE_MS = 100L
private const val BLINK_DIM_ALPHA = 0.2f
