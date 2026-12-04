package de.fff.ccgt.ui.tuner

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import de.fff.ccgt.R
import de.fff.ccgt.domain.model.TuningStatus
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun TerminalTuningScreen(
    state: TunerUiState,
    onEvent: (TunerUiEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onEvent(TunerUiEvent.ToggleTerminalMode) }

    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(view) {
        val controller = context.findActivity()
            ?.window
            ?.let { window -> WindowCompat.getInsetsController(window, view) }
        val previousStatus = controller?.isAppearanceLightStatusBars
        val previousNavigation = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            if (controller != null && previousStatus != null) {
                controller.isAppearanceLightStatusBars = previousStatus
            }
            if (controller != null && previousNavigation != null) {
                controller.isAppearanceLightNavigationBars = previousNavigation
            }
        }
    }

    val inTune = state.isListening &&
        state.tuning?.isHeld == false &&
        state.tuning?.status == TuningStatus.IN_TUNE
    val figlet = remember { buildFigletText("OK") }
    val figletProgress = remember { Animatable(0f) }
    var showFiglet by remember { mutableStateOf(false) }
    var wasInTune by remember { mutableStateOf(false) }

    LaunchedEffect(inTune) {
        if (!inTune) {
            wasInTune = false
            showFiglet = false
            return@LaunchedEffect
        }
        if (!wasInTune) {
            wasInTune = true
            showFiglet = true
            figletProgress.snapTo(0f)
            figletProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = FIGLET_TRAVERSAL_MILLIS,
                    easing = LinearEasing
                )
            )
            showFiglet = false
        }
    }

    val terminalColor = Color(state.terminalFontColor)
    CompositionLocalProvider(LocalTerminalColor provides terminalColor) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(TerminalBackground)
                .systemBarsPadding()
                .padding(12.dp)
                .clipToBounds()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    AsciiTuningFork(
                        onLongClick = { onEvent(TunerUiEvent.ToggleTerminalMode) },
                        longClickLabel = stringResource(R.string.action_exit_terminal),
                        color = terminalColor
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        TerminalLine(stringResource(R.string.terminal_prompt))
                        TerminalLine(terminalStatusLine(state))
                        TerminalLine(terminalReadingLine(state))
                    }
                }
                Spacer(Modifier.height(8.dp))
                TerminalLine("-".repeat(TERMINAL_DIVIDER_WIDTH))
                val slowScroll = state.isHistogramSlowScroll
                val speedLabel = if (slowScroll) "0.5x" else "1x"
                val toggleSpeedLabel = stringResource(
                    if (slowScroll) {
                        R.string.histogram_switch_to_normal_speed
                    } else {
                        R.string.histogram_switch_to_slow_speed
                    }
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = toggleSpeedLabel) {
                            onEvent(TunerUiEvent.ToggleHistogramScrollSpeed)
                        }
                ) {
                    TerminalLine(stringResource(R.string.terminal_speed, speedLabel))
                    TerminalLine(terminalHistogramAxis())
                    TerminalLine(stringResource(R.string.terminal_legend))
                    val rows = remember(state.pitchHistory, slowScroll) {
                        terminalHistogramLines(
                            samples = state.pitchHistory,
                            sampleSpacing = if (slowScroll) 2 else 1
                        )
                    }
                    if (rows.isEmpty()) {
                        TerminalLine(stringResource(R.string.terminal_waiting))
                    } else {
                        TerminalLine(rows.joinToString(separator = "\n"))
                    }
                }
                Spacer(Modifier.weight(1f))
                TerminalLine(stringResource(R.string.terminal_exit_hint))
            }

            if (showFiglet) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val figletHeight = 54.dp
                    val offsetY = maxHeight - (maxHeight + figletHeight) * figletProgress.value
                    Text(
                        text = figlet,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = offsetY),
                        color = terminalColor,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun TerminalLine(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = LocalTerminalColor.current,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        lineHeight = 11.sp,
        softWrap = false
    )
}

@Composable
private fun terminalStatusLine(state: TunerUiState): String {
    val status = when {
        state.tuning != null -> when (state.tuning.status) {
            TuningStatus.IN_TUNE -> stringResource(R.string.status_in_tune)
            TuningStatus.FLAT -> stringResource(R.string.status_too_flat)
            TuningStatus.SHARP -> stringResource(R.string.status_too_sharp)
        }

        state.isListening -> stringResource(R.string.status_listening)
        state.isPaused -> stringResource(R.string.status_paused)
        else -> stringResource(R.string.status_ready)
    }
    val fps = state.audioFrameRate?.roundToInt()?.toString() ?: "--"
    val confidence = state.tuning
        ?.confidence
        ?.let { value -> String.format(Locale.US, "%.2f", value) }
        ?: "--"
    return "status: $status  fps: $fps\nconf: $confidence"
}

private fun terminalReadingLine(state: TunerUiState): String {
    val note = state.tuning?.note?.displayName ?: "--"
    val cents = state.tuning?.let { tuning -> formatCentsValue(tuning.cents) } ?: "--"
    val frequency = state.detectedFrequencyHz?.let { hz -> formatFrequency(hz) } ?: "--"
    return "note: $note  cents: $cents  freq: $frequency Hz"
}

private val TerminalBackground = Color(0xFF050805)
private val TerminalGreen = Color(0xFF4CFF7A)
private val LocalTerminalColor = compositionLocalOf { TerminalGreen }
private const val FIGLET_TRAVERSAL_MILLIS = 1_600
private const val TERMINAL_DIVIDER_WIDTH = 48

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
