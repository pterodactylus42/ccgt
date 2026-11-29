package de.fff.ccgt.ui.tuner

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
internal fun AsciiTuningFork(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.tuning_fork_logo)
    Text(
        text = TUNING_FORK_ASCII,
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        color = MaterialTheme.colorScheme.onSurface,
        style = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp
        )
    )
}
