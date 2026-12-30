package de.fff.ccgt.ui.tuner

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import de.fff.ccgt.R
import de.fff.ccgt.audio.SpectrumFrame
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LegacyTuningScreen(
    state: TunerUiState,
    onEvent: (TunerUiEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = !state.isSettingsOpen) {
        onEvent(TunerUiEvent.ToggleLegacyMode)
    }
    LegacySystemBars()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Black,
        topBar = {
            LegacyTopBar(
                onExit = { onEvent(TunerUiEvent.ToggleLegacyMode) },
                onOpenSettings = { onEvent(TunerUiEvent.OpenSettings) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color.Black)
        ) {
            LegacyHeader(
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
            )
            LegacyConsole(
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            )
            LegacyCalibrationControls(
                referenceA4Hz = state.referenceA4Hz,
                onReferenceChanged = { frequencyHz ->
                    onEvent(TunerUiEvent.ReferenceFrequencyChanged(frequencyHz))
                }
            )
        }
    }
}

@Composable
private fun LegacySystemBars() {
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LegacyTopBar(
    onExit: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val exitLabel = stringResource(R.string.action_exit_legacy)
    Column(modifier = Modifier.background(LegacyStatusBarColor)) {
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(LegacyStatusBarColor)
        )
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.legacy_title),
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    modifier = Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = onExit,
                        onLongClickLabel = exitLabel
                    )
                )
            },
            modifier = Modifier.height(56.dp),
            actions = {
                LegacyOverflowButton(onClick = onOpenSettings)
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = LegacyAppBarColor,
                titleContentColor = Color.White,
                actionIconContentColor = Color.White
            ),
            windowInsets = WindowInsets(0, 0, 0, 0)
        )
    }
}

@Composable
private fun LegacyOverflowButton(onClick: () -> Unit) {
    val label = stringResource(R.string.settings_title)
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = label }
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val dotRadius = 1.8.dp.toPx()
            val centerX = size.width / 2f
            val step = size.height / 4f
            for (index in 1..3) {
                drawCircle(
                    color = Color.White,
                    radius = dotRadius,
                    center = Offset(centerX, step * index)
                )
            }
        }
    }
}

@Composable
private fun LegacyHeader(
    state: TunerUiState,
    modifier: Modifier = Modifier
) {
    val pitchedTuning = legacyPitchedTuning(state)
    val noteText = pitchedTuning?.let { tuning -> legacyNoteName(tuning.note) } ?: "-"
    val octaveText = pitchedTuning?.note?.octave?.toString().orEmpty()
    val noteColor = legacyNoteColor(pitchedTuning?.cents)

    Layout(
        modifier = modifier,
        content = {
            LegacyFrequency(frequencyHz = state.detectedFrequencyHz)
            Text(
                text = noteText,
                color = noteColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 32.sp,
                lineHeight = 34.sp,
                maxLines = 1,
                softWrap = false
            )
            if (octaveText.isNotEmpty()) {
                Text(
                    text = octaveText,
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
            LegacySpectrum(
                frame = state.spectrumFrame,
                pitchFrequencyHz = state.detectedFrequencyHz
            )
        }
    ) { measurables, constraints ->
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val frequency = measurables[0].measure(looseConstraints)
        val note = measurables[1].measure(looseConstraints)
        val octave = if (octaveText.isNotEmpty()) {
            measurables[2].measure(looseConstraints)
        } else {
            null
        }
        val spectrumMeasurable = measurables[if (octave != null) 3 else 2]
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val noteX = ((width - note.width) / 2).coerceAtLeast(0)
        val noteY = ((height - note.height) / 2).coerceAtLeast(0)
        val octaveX = noteX + note.width + 8.dp.roundToPx()
        val spectrumX = octaveX + (octave?.width ?: 0) + 8.dp.roundToPx()
        val spectrumWidth = (width - spectrumX - 8.dp.roundToPx()).coerceAtLeast(1)
        val spectrumHeight = 20.dp.roundToPx().coerceAtMost(height)
        val spectrum = spectrumMeasurable.measure(
            Constraints.fixed(spectrumWidth, spectrumHeight)
        )
        layout(width, height) {
            frequency.place(
                x = 16.dp.roundToPx(),
                y = ((height - frequency.height) / 2).coerceAtLeast(0)
            )
            note.place(noteX, noteY)
            if (octave != null) {
                val noteBaseline = note[FirstBaseline]
                val octaveBaseline = octave[FirstBaseline]
                val octaveY = if (
                    noteBaseline != AlignmentLine.Unspecified &&
                    octaveBaseline != AlignmentLine.Unspecified
                ) {
                    noteY + noteBaseline - octaveBaseline
                } else {
                    noteY + note.height - octave.height
                }
                octave.place(octaveX, octaveY)
            }
            spectrum.place(
                x = spectrumX,
                y = ((height - spectrumHeight) / 2).coerceAtLeast(0)
            )
        }
    }
}

@Composable
private fun LegacyFrequency(
    frequencyHz: Double?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = frequencyHz?.let { value -> formatLegacyFrequency(value) }
                ?: stringResource(R.string.value_unknown),
            modifier = Modifier.width(88.dp),
            color = Color.White,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.legacy_hertz),
            color = Color.White,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun LegacySpectrum(
    frame: SpectrumFrame?,
    pitchFrequencyHz: Double?,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (frame == null || frame.magnitudes.isEmpty()) return@Canvas

        val columns = size.width.roundToInt().coerceAtLeast(1)
        val amplitudes = FloatArray(columns)
        val minFrequency = LEGACY_SPECTRUM_MIN_FREQUENCY_HZ
        val maxFrequency = frame.sampleRateHz / 2.0
        if (maxFrequency <= minFrequency) return@Canvas

        // The v1.53 reference display uses its logarithmic spectrogram mode.
        val logFrequencyRange = ln(maxFrequency / minFrequency)
        val fftSize = frame.fftSize.toDouble()
        var peak = 0f
        for (bin in 1 until frame.magnitudes.size) {
            val frequency = bin * frame.sampleRateHz / fftSize
            if (frequency <= minFrequency || frequency >= maxFrequency) continue
            val normalized = (ln(frequency / minFrequency) / logFrequencyRange).toFloat()
            val column = ((1f - normalized) * (columns - 1))
                .roundToInt()
                .coerceIn(0, columns - 1)
            val amplitude = amplitudes[column] + frame.magnitudes[bin]
            amplitudes[column] = amplitude
            if (amplitude > peak) peak = amplitude
        }

        if (peak > 0f) {
            val logDenominator = ln(2.0)
            for (column in 0 until columns) {
                if (amplitudes[column] <= 0f) continue
                val ratio = amplitudes[column] / peak
                val grey = (ln(1.0 + ratio) / logDenominator * 255.0)
                    .roundToInt()
                    .coerceIn(0, 255)
                drawRect(
                    color = Color(grey, grey, grey),
                    topLeft = Offset(column.toFloat(), 0f),
                    size = Size(1f, size.height)
                )
            }
        }

        val pitch = pitchFrequencyHz
        if (pitch != null && pitch > minFrequency && pitch < maxFrequency) {
            val normalized = (ln(pitch / minFrequency) / logFrequencyRange).toFloat()
            val column = ((1f - normalized) * (columns - 1)).coerceIn(0f, columns - 1f)
            drawLine(
                color = Color.Red,
                start = Offset(column, size.height / 2f),
                end = Offset(column, size.height),
                strokeWidth = 2f
            )
        }
    }
}

@Composable
private fun LegacyConsole(
    state: TunerUiState,
    modifier: Modifier = Modifier
) {
    val rows = remember {
        mutableStateListOf<String>().apply {
            addAll(LEGACY_CONSOLE_INTRO_ROWS)
        }
    }
    val latestState by rememberUpdatedState(state)
    LaunchedEffect(Unit) {
        while (true) {
            val cents = legacyConsoleCents(latestState)
            rows.add(0, legacyConsoleRow(cents))
            while (rows.size > LEGACY_CONSOLE_ROWS) {
                rows.removeAt(rows.lastIndex)
            }
            delay(LEGACY_CONSOLE_UPDATE_INTERVAL_MS)
        }
    }

    val consoleText = legacyConsoleText(rows)
    val description = stringResource(R.string.legacy_console_description)
    BoxWithConstraints(modifier = modifier) {
        val lineHeight = (maxHeight / LEGACY_CONSOLE_LINE_COUNT.toFloat())
            .coerceAtLeast(10.dp) * 0.95f
        val lineHeightSp = with(LocalDensity.current) { lineHeight.toSp() }
        Text(
            text = consoleText,
            modifier = Modifier
                .fillMaxSize()
                .clearAndSetSemantics { contentDescription = description },
            color = Color.White,
            style = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                lineHeight = lineHeightSp,
                textAlign = TextAlign.Center,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            softWrap = false,
            overflow = TextOverflow.Clip,
            maxLines = LEGACY_CONSOLE_LINE_COUNT
        )
    }
}

@Composable
private fun LegacyCalibrationControls(
    referenceA4Hz: Double,
    onReferenceChanged: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = legacyCalibrationIndex(referenceA4Hz)
    Column(modifier = modifier.fillMaxWidth()) {
        LegacyCalibrationSlider(
            value = selectedIndex.toFloat(),
            onValueChange = { value ->
                val index = value.roundToInt()
                    .coerceIn(LEGACY_CALIBRATION_FREQUENCIES_HZ.indices)
                val frequencyHz = LEGACY_CALIBRATION_FREQUENCIES_HZ[index]
                if (abs(frequencyHz - referenceA4Hz) > 0.0001) {
                    onReferenceChanged(frequencyHz)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
        )
        LegacyCalibrationRow(
            referenceA4Hz = referenceA4Hz,
            onReferenceChanged = onReferenceChanged
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LegacyCalibrationSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        valueRange = 0f..(LEGACY_CALIBRATION_FREQUENCIES_HZ.size - 1).toFloat(),
        steps = LEGACY_CALIBRATION_FREQUENCIES_HZ.size - 2,
        thumb = {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(LegacyCyan)
            )
        },
        track = { state ->
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            ) {
                val inset = 7.dp.toPx()
                val startX = inset
                val endX = size.width - inset
                val centerY = size.height / 2f
                drawLine(
                    color = LegacyTrackColor,
                    start = Offset(startX, centerY),
                    end = Offset(endX, centerY),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round
                )
                val fraction = state.coercedValueAsFraction
                if (fraction > 0f) {
                    drawLine(
                        color = LegacyCyan,
                        start = Offset(startX, centerY),
                        end = Offset(
                            startX + (endX - startX) * fraction,
                            centerY
                        ),
                        strokeWidth = size.height,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    )
}

@Composable
private fun LegacyCalibrationRow(
    referenceA4Hz: Double,
    onReferenceChanged: (Double) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.legacy_calibration),
            modifier = Modifier.weight(0.45f),
            color = LegacyCalibrationLabelColor,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.End,
            maxLines = 1
        )
        Box(modifier = Modifier.weight(0.55f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = true }
                    .padding(start = 40.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        R.string.legacy_frequency_option,
                        formatReference(referenceA4Hz)
                    ),
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    maxLines = 1
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "\u25BC",
                    color = LegacyDropdownArrowColor,
                    fontSize = 12.sp,
                    lineHeight = 15.sp
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = LegacyMenuColor
            ) {
                LEGACY_CALIBRATION_FREQUENCIES_HZ.forEach { frequencyHz ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(
                                    R.string.legacy_frequency_option,
                                    frequencyHz.roundToInt().toString()
                                ),
                                color = Color.White,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                                lineHeight = 17.sp
                            )
                        },
                        onClick = {
                            expanded = false
                            onReferenceChanged(frequencyHz)
                        }
                    )
                }
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private const val LEGACY_SPECTRUM_MIN_FREQUENCY_HZ = 20.0
private val LegacyStatusBarColor = Color(0xFF3700B3)
private val LegacyAppBarColor = Color(0xFF121212)
private val LegacyCyan = Color(0xFF03DAC5)
private val LegacyTrackColor = Color(0xFF363636)
private val LegacyCalibrationLabelColor = Color(0xCCFFFFFF)
private val LegacyDropdownArrowColor = Color(0xFF9E9E9E)
private val LegacyMenuColor = Color(0xFF2B2B2B)
