package de.fff.ccgt.ui.tuner

import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val description = stringResource(R.string.tuning_fork_logo)
    Text(
        text = TUNING_FORK_ASCII,
        modifier = modifier
            .combinedClickable(
                onClick = {},
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel
            )
            .semantics { contentDescription = description },
        color = color,
        style = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp
        )
    )
}
