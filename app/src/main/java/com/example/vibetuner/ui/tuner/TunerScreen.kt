package com.example.vibetuner.ui.tuner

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vibetuner.R
import com.example.vibetuner.domain.model.Note
import com.example.vibetuner.domain.model.NoteName
import com.example.vibetuner.domain.model.TuningState
import com.example.vibetuner.domain.model.TuningStatus
import com.example.vibetuner.ui.theme.TunerGreen
import com.example.vibetuner.ui.theme.VibeTunerTheme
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
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    TextButton(onClick = { onEvent(TunerUiEvent.OpenSettings) }) {
                        Text("A4 ${formatReference(state.referenceA4Hz)} Hz")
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

    if (state.isSettingsOpen) {
        ReferencePitchDialog(
            referenceA4Hz = state.referenceA4Hz,
            onReferenceChanged = { referenceA4Hz ->
                onEvent(TunerUiEvent.ReferenceFrequencyChanged(referenceA4Hz))
            },
            onDismiss = { onEvent(TunerUiEvent.DismissSettings) }
        )
    }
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
        NoteDisplay(state)
        Spacer(Modifier.height(8.dp))
        TuningMeter(
            tuning = state.tuning,
            isListening = state.isListening,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = state.tuning?.let { tuning -> formatCents(tuning.cents) } ?: "--",
            style = MaterialTheme.typography.headlineMedium,
            color = tuningStatusColor(state.tuning?.status)
        )
        val confidence = state.tuning?.confidence
        if (confidence != null && confidence < LOW_CONFIDENCE_THRESHOLD) {
            Text(
                text = "Low signal",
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
            text = "Play one note at a time near the microphone.",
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
            text = tuning?.note?.displayName ?: "--",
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
                        text = "Microphone access",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Vibe Tuner listens to one note at a time to show how far it is from the target pitch. Audio is processed on this device and is never recorded.",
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
                                "Allow microphone"
                            } else {
                                "Request again"
                            }
                        )
                    }
                    if (permission == MicrophonePermission.DENIED) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "If the system no longer shows a prompt, enable Microphone in app settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open app settings")
                        }
                    }
                }
            }
        }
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

private fun listeningButtonLabel(state: TunerUiState): String = when {
    state.isListening -> "Pause"
    state.errorMessage != null -> "Try again"
    state.isPaused -> "Resume"
    else -> "Start"
}

private fun tuningLabel(state: TunerUiState): String {
    val tuning = state.tuning
    return when {
        tuning != null -> when (tuning.status) {
            TuningStatus.IN_TUNE -> "In tune"
            TuningStatus.FLAT -> "Too flat"
            TuningStatus.SHARP -> "Too sharp"
        }

        state.isListening -> "Listening for a note"
        state.isPaused -> "Paused"
        else -> "Ready"
    }
}

@Composable
internal fun tuningStatusColor(status: TuningStatus?): Color = when (status) {
    TuningStatus.IN_TUNE -> TunerGreen
    TuningStatus.FLAT,
    TuningStatus.SHARP -> MaterialTheme.colorScheme.error

    null -> MaterialTheme.colorScheme.onSurfaceVariant
}

internal fun formatCents(cents: Double): String {
    val rounded = if (abs(cents) < 0.05) 0.0 else cents
    val sign = if (rounded > 0.0) "+" else ""
    return "$sign${String.format(Locale.US, "%.1f", rounded)} cents"
}

internal fun formatReference(referenceA4Hz: Double): String {
    val rounded = referenceA4Hz.roundToInt()
    return if (abs(referenceA4Hz - rounded) < 0.05) {
        rounded.toString()
    } else {
        String.format(Locale.US, "%.1f", referenceA4Hz)
    }
}

private const val LOW_CONFIDENCE_THRESHOLD = 0.8f

@Preview(showBackground = true)
@Composable
private fun TunerScreenPreview() {
    VibeTunerTheme(dynamicColor = false) {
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
    VibeTunerTheme(dynamicColor = false) {
        TunerScreen(
            state = TunerUiState(permission = MicrophonePermission.DENIED),
            onEvent = {},
            onRequestMicrophonePermission = {},
            onOpenAppSettings = {}
        )
    }
}
