package de.fff.ccgt.ui.tuner

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.widget.TextView
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.fff.ccgt.R
import de.fff.ccgt.settings.TunerViewMode
import de.fff.ccgt.domain.model.Note
import de.fff.ccgt.domain.model.NoteName
import de.fff.ccgt.domain.model.TuningState
import de.fff.ccgt.domain.model.TuningStatus
import de.fff.ccgt.ui.theme.TunerGreen
import de.fff.ccgt.ui.theme.TunerTheme
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TunerScreen(
    state: TunerUiState,
    onEvent: (TunerUiEvent) -> Unit,
    onRequestMicrophonePermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.isLegacyMode) {
        LegacyTuningScreen(
            state = state,
            onEvent = onEvent,
            modifier = modifier
        )
    } else {
        ModernTunerScreen(
            state = state,
            onEvent = onEvent,
            onRequestMicrophonePermission = onRequestMicrophonePermission,
            onOpenAppSettings = onOpenAppSettings,
            modifier = modifier
        )
    }

    if (state.isSettingsOpen) {
        SettingsDialogHost(state = state, onEvent = onEvent)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModernTunerScreen(
    state: TunerUiState,
    onEvent: (TunerUiEvent) -> Unit,
    onRequestMicrophonePermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    AsciiTuningFork(
                        onLongClick = { onEvent(TunerUiEvent.ToggleLegacyMode) },
                        longClickLabel = stringResource(R.string.action_open_legacy),
                        blink = true
                    )
                },
                actions = {
                    TextButton(onClick = { onEvent(TunerUiEvent.OpenSettings) }) {
                        Text(
                            stringResource(
                                R.string.reference_frequency_button,
                                formatReference(state.referenceA4Hz)
                            )
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        when (state.permission) {
            MicrophonePermission.GRANTED -> TuningContent(
                state = state,
                onEvent = onEvent,
                modifier = Modifier.padding(innerPadding)
            )

            MicrophonePermission.UNKNOWN,
            MicrophonePermission.DENIED -> PermissionContent(
                permission = state.permission,
                onRequestPermission = onRequestMicrophonePermission,
                onOpenSettings = onOpenAppSettings,
                modifier = Modifier.padding(innerPadding)
            )
        }
    }
}

@Composable
private fun SettingsDialogHost(
    state: TunerUiState,
    onEvent: (TunerUiEvent) -> Unit
) {
    val context = LocalContext.current
    SettingsDialog(
        referenceA4Hz = state.referenceA4Hz,
        noiseAttenuationPercent = state.noiseAttenuationPercent,
        viewMode = state.viewMode,
        keepScreenOn = state.keepScreenOn,
        terminalFontColor = state.terminalFontColor,
        onReferenceChanged = { referenceA4Hz ->
            onEvent(TunerUiEvent.ReferenceFrequencyChanged(referenceA4Hz))
        },
        onNoiseAttenuationChanged = { percent ->
            onEvent(TunerUiEvent.NoiseAttenuationChanged(percent))
        },
        onViewModeChanged = { viewMode ->
            onEvent(TunerUiEvent.ViewModeChanged(viewMode))
        },
        onKeepScreenOnChanged = { enabled ->
            onEvent(TunerUiEvent.KeepScreenOnChanged(enabled))
        },
        onTerminalFontColorChanged = { colorArgb ->
            onEvent(TunerUiEvent.TerminalFontColorChanged(colorArgb))
        },
        onResetSpectralProfiles = {
            onEvent(TunerUiEvent.ResetSpectralProfiles)
            showSpectraResetToast(context)
        },
        onDismiss = { onEvent(TunerUiEvent.DismissSettings) }
    )
}

@Composable
private fun TuningContent(
    state: TunerUiState,
    onEvent: (TunerUiEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(16.dp))
        val isConsoleView = state.viewMode == TunerViewMode.CONSOLE
        if (!isConsoleView) {
            NoteDisplay(state)
            Spacer(Modifier.height(8.dp))
        }
        when (state.viewMode) {
            TunerViewMode.NEEDLE -> TuningMeter(
                tuning = state.tuning,
                isListening = state.isListening,
                modifier = Modifier.fillMaxWidth(),
                detectedFrequencyHz = state.detectedFrequencyHz
            )

            TunerViewMode.HISTOGRAM -> PitchHistogram(
                samples = state.pitchHistory,
                isListening = state.isListening,
                isSlowScroll = state.isHistogramSlowScroll,
                onToggleScrollSpeed = {
                    onEvent(TunerUiEvent.ToggleHistogramScrollSpeed)
                },
                modifier = Modifier.fillMaxWidth()
            )

            TunerViewMode.SPECTRUM -> SpectralViewer(
                profiles = state.spectralProfiles,
                selectedFrequencyHz = state.selectedSpectrumFrequencyHz,
                isLogScale = state.isSpectrumLogScale,
                onFrequencySelected = { frequencyHz ->
                    onEvent(TunerUiEvent.SpectrumFrequencySelected(frequencyHz))
                },
                onToggleScale = { onEvent(TunerUiEvent.ToggleSpectrumScale) },
                modifier = Modifier.fillMaxWidth()
            )

            TunerViewMode.CONSOLE -> ConsoleTuningView(
                tuning = state.tuning,
                isListening = state.isListening,
                isPaused = state.isPaused,
                detectedFrequencyHz = state.detectedFrequencyHz,
                referenceA4Hz = state.referenceA4Hz,
                fontColor = Color(state.terminalFontColor),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(8.dp))
        if (state.isNoiseRepairFeedbackVisible) {
            NoiseRepairBadge()
            Spacer(Modifier.height(8.dp))
        }
        if (!isConsoleView) {
            Text(
                text = state.tuning?.let { tuning ->
                    stringResource(R.string.cents_value, formatCentsValue(tuning.cents))
                } ?: stringResource(R.string.value_unknown),
                style = MaterialTheme.typography.headlineMedium,
                color = tuningStatusColor(state.tuning?.status)
            )
        }
        val confidence = state.tuning?.confidence
        if (confidence != null && confidence < LOW_CONFIDENCE_THRESHOLD) {
            Text(
                text = stringResource(R.string.low_signal),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        state.audioFrameRate?.let { frameRate ->
            Text(
                text = stringResource(R.string.audio_frame_rate, frameRate.roundToInt()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        state.errorMessage?.let { message ->
            Spacer(Modifier.height(16.dp))
            ErrorCard(message)
        }

        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.play_note_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { onEvent(TunerUiEvent.ToggleListening) },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(listeningButtonLabel(state))
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun NoteDisplay(
    state: TunerUiState,
    modifier: Modifier = Modifier
) {
    val tuning = state.tuning
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = tuning?.note?.displayName ?: stringResource(R.string.value_unknown),
            fontSize = 104.sp,
            lineHeight = 108.sp,
            fontWeight = FontWeight.Bold,
            color = if (tuning == null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onBackground
            }
        )
        Text(
            text = tuningLabel(state),
            style = MaterialTheme.typography.titleMedium,
            color = tuningStatusColor(tuning?.status)
        )
    }
}

@Composable
private fun PermissionContent(
    permission: MicrophonePermission,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.permission_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.permission_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = onRequestPermission,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (permission == MicrophonePermission.UNKNOWN) {
                                stringResource(R.string.permission_allow)
                            } else {
                                stringResource(R.string.permission_request_again)
                            }
                        )
                    }
                    if (permission == MicrophonePermission.DENIED) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.permission_denied_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.permission_open_settings))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoiseRepairBadge() {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = stringResource(R.string.noise_repaired),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ErrorCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer
        )
    }
}

@Composable
private fun listeningButtonLabel(state: TunerUiState): String = when {
    state.isListening -> stringResource(R.string.action_pause)
    state.errorMessage != null -> stringResource(R.string.action_try_again)
    state.isPaused -> stringResource(R.string.action_resume)
    else -> stringResource(R.string.action_start)
}

@Composable
private fun tuningLabel(state: TunerUiState): String {
    val tuning = state.tuning
    return when {
        tuning != null -> when (tuning.status) {
            TuningStatus.IN_TUNE -> stringResource(R.string.status_in_tune)
            TuningStatus.FLAT -> stringResource(R.string.status_too_flat)
            TuningStatus.SHARP -> stringResource(R.string.status_too_sharp)
        }

        state.isListening -> stringResource(R.string.status_listening)
        state.isPaused -> stringResource(R.string.status_paused)
        else -> stringResource(R.string.status_ready)
    }
}

@Composable
internal fun tuningStatusColor(status: TuningStatus?): Color = when (status) {
    TuningStatus.IN_TUNE -> TunerGreen
    TuningStatus.FLAT,
    TuningStatus.SHARP -> MaterialTheme.colorScheme.error

    null -> MaterialTheme.colorScheme.onSurfaceVariant
}

internal fun formatFrequency(frequencyHz: Double): String {
    val format = NumberFormat.getNumberInstance(Locale.getDefault())
    format.minimumFractionDigits = 1
    format.maximumFractionDigits = 1
    return format.format(frequencyHz)
}

internal fun formatReference(referenceA4Hz: Double): String {
    val rounded = referenceA4Hz.roundToInt()
    val format = NumberFormat.getNumberInstance(Locale.getDefault())
    return if (abs(referenceA4Hz - rounded) < 0.05) {
        format.maximumFractionDigits = 0
        format.format(rounded)
    } else {
        format.minimumFractionDigits = 1
        format.maximumFractionDigits = 1
        format.format(referenceA4Hz)
    }
}

@Suppress("DEPRECATION")
private fun showSpectraResetToast(context: Context) {
    val density = context.resources.displayMetrics.density
    val textView = TextView(context).apply {
        text = context.getString(R.string.spectra_reset_confirmation)
        setTextColor(android.graphics.Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        val horizontalPadding = (16 * density).roundToInt()
        val verticalPadding = (12 * density).roundToInt()
        setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding)
        background = GradientDrawable().apply {
            setColor(TOAST_BACKGROUND_COLOR)
            cornerRadius = 20 * density
        }
    }
    Toast(context.applicationContext).apply {
        duration = Toast.LENGTH_SHORT
        view = textView
        show()
    }
}

private const val LOW_CONFIDENCE_THRESHOLD = 0.8f
private val TOAST_BACKGROUND_COLOR = 0xE6323232.toInt()

@Preview(showBackground = true)
@Composable
private fun TunerScreenPreview() {
    TunerTheme(dynamicColor = false) {
        TunerScreen(
            state = TunerUiState(
                permission = MicrophonePermission.GRANTED,
                referenceA4Hz = 440.0,
                tuning = TuningState(
                    note = Note(NoteName.A, 4),
                    cents = 2.4,
                    status = TuningStatus.IN_TUNE,
                    confidence = 0.91f
                ),
                detectedFrequencyHz = 440.6,
                audioFrameRate = 46.9f,
                isListening = true
            ),
            onEvent = {},
            onRequestMicrophonePermission = {},
            onOpenAppSettings = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HistogramScreenPreview() {
    TunerTheme(dynamicColor = false) {
        TunerScreen(
            state = TunerUiState(
                permission = MicrophonePermission.GRANTED,
                referenceA4Hz = 440.0,
                tuning = TuningState(
                    note = Note(NoteName.A, 4),
                    cents = 1.2,
                    status = TuningStatus.IN_TUNE,
                    confidence = 0.93f
                ),
                detectedFrequencyHz = 440.3,
                pitchHistory = List(24) { index ->
                    PitchSample(
                        timestampNanos = System.nanoTime() - index * 46_000_000L,
                        frequencyHz = 440.0 + index * 0.1,
                        cents = (index - 12) * 1.5,
                        confidence = 0.9f
                    )
                },
                viewMode = TunerViewMode.HISTOGRAM,
                isListening = true
            ),
            onEvent = {},
            onRequestMicrophonePermission = {},
            onOpenAppSettings = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ConsoleScreenPreview() {
    TunerTheme(dynamicColor = false) {
        TunerScreen(
            state = TunerUiState(
                permission = MicrophonePermission.GRANTED,
                referenceA4Hz = 440.0,
                tuning = TuningState(
                    note = Note(NoteName.A, 4),
                    cents = 2.4,
                    status = TuningStatus.IN_TUNE,
                    confidence = 0.91f
                ),
                detectedFrequencyHz = 440.6,
                viewMode = TunerViewMode.CONSOLE,
                isListening = true
            ),
            onEvent = {},
            onRequestMicrophonePermission = {},
            onOpenAppSettings = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PermissionScreenPreview() {
    TunerTheme(dynamicColor = false) {
        TunerScreen(
            state = TunerUiState(permission = MicrophonePermission.DENIED),
            onEvent = {},
            onRequestMicrophonePermission = {},
            onOpenAppSettings = {}
        )
    }
}
