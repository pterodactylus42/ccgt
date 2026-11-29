package de.fff.ccgt.ui.tuner

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.fff.ccgt.R
import de.fff.ccgt.settings.TunerViewMode
import de.fff.ccgt.domain.model.NoiseAttenuation
import de.fff.ccgt.domain.model.TuningTarget
import kotlin.math.roundToInt

@Composable
fun SettingsDialog(
    referenceA4Hz: Double,
    noiseAttenuationPercent: Float,
    viewMode: TunerViewMode,
    keepScreenOn: Boolean,
    onReferenceChanged: (Double) -> Unit,
    onNoiseAttenuationChanged: (Float) -> Unit,
    onViewModeChanged: (TunerViewMode) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    onResetSpectralProfiles: () -> Unit,
    onDismiss: () -> Unit
) {
    var sliderValue by remember(referenceA4Hz) {
        mutableStateOf(referenceA4Hz.toFloat())
    }
    var noiseAttenuationValue by remember(noiseAttenuationPercent) {
        mutableStateOf(NoiseAttenuation.sanitize(noiseAttenuationPercent))
    }
    val performHaptic = rememberSettingsHapticFeedback()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_display),
                    style = MaterialTheme.typography.titleMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceButton(
                        label = stringResource(R.string.view_needle),
                        selected = viewMode == TunerViewMode.NEEDLE,
                        onClick = { onViewModeChanged(TunerViewMode.NEEDLE) },
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceButton(
                        label = stringResource(R.string.view_histogram),
                        selected = viewMode == TunerViewMode.HISTOGRAM,
                        onClick = { onViewModeChanged(TunerViewMode.HISTOGRAM) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceButton(
                        label = stringResource(R.string.view_spectrum),
                        selected = viewMode == TunerViewMode.SPECTRUM,
                        onClick = { onViewModeChanged(TunerViewMode.SPECTRUM) },
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceButton(
                        label = stringResource(R.string.view_console),
                        selected = viewMode == TunerViewMode.CONSOLE,
                        onClick = { onViewModeChanged(TunerViewMode.CONSOLE) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_keep_screen_on),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = stringResource(R.string.settings_keep_screen_on_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = keepScreenOn,
                        onCheckedChange = { enabled ->
                            performHaptic()
                            onKeepScreenOnChanged(enabled)
                        }
                    )
                }
                Text(
                    text = stringResource(R.string.settings_reference_pitch),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.settings_reference_pitch_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(R.string.reference_a4_value, sliderValue.roundToInt()),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                Slider(
                    value = sliderValue,
                    onValueChange = { value ->
                        if (value.roundToInt() != sliderValue.roundToInt()) {
                            performHaptic()
                        }
                        sliderValue = value
                    },
                    valueRange = TuningTarget.MIN_REFERENCE_A4_HZ.toFloat()..TuningTarget.MAX_REFERENCE_A4_HZ.toFloat(),
                    steps = REFERENCE_SLIDER_STEPS,
                    onValueChangeFinished = {
                        onReferenceChanged(sliderValue.roundToInt().toDouble())
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceButton(
                        label = "440 Hz",
                        selected = referenceA4Hz == 440.0,
                        onClick = {
                            sliderValue = 440f
                            onReferenceChanged(440.0)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceButton(
                        label = "442 Hz",
                        selected = referenceA4Hz == 442.0,
                        onClick = {
                            sliderValue = 442f
                            onReferenceChanged(442.0)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = stringResource(
                        R.string.reference_range,
                        TuningTarget.MIN_REFERENCE_A4_HZ.roundToInt(),
                        TuningTarget.MAX_REFERENCE_A4_HZ.roundToInt()
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.settings_noise_attenuation),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.settings_noise_attenuation_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(
                        R.string.noise_attenuation_value,
                        noiseAttenuationValue.roundToInt()
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                Slider(
                    value = noiseAttenuationValue,
                    onValueChange = { value ->
                        val stepped = NoiseAttenuation.sanitize(value)
                        if (stepped != noiseAttenuationValue) {
                            performHaptic()
                            noiseAttenuationValue = stepped
                            onNoiseAttenuationChanged(stepped)
                        }
                    },
                    valueRange = NoiseAttenuation.MIN_PERCENT..NoiseAttenuation.MAX_PERCENT,
                    steps = NOISE_ATTENUATION_SLIDER_STEPS
                )
                Text(
                    text = stringResource(R.string.settings_spectra),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.settings_spectra_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(
                    onClick = {
                        performHaptic()
                        onResetSpectralProfiles()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.action_reset_spectra))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_done))
            }
        }
    )
}

@Composable
private fun ChoiceButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val performHaptic = rememberSettingsHapticFeedback()
    val handleClick = {
        performHaptic()
        onClick()
    }
    if (selected) {
        Button(onClick = handleClick, modifier = modifier) {
            Text(label)
        }
    } else {
        OutlinedButton(onClick = handleClick, modifier = modifier) {
            Text(label)
        }
    }
}

@Composable
private fun rememberSettingsHapticFeedback(): () -> Unit {
    val context = LocalContext.current
    return remember(context) {
        val vibrator = context.settingsVibrator()?.takeIf { it.hasVibrator() }
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        } else {
            VibrationEffect.createOneShot(
                SETTINGS_HAPTIC_DURATION_MS,
                VibrationEffect.DEFAULT_AMPLITUDE
            )
        }
        val performHaptic: () -> Unit = { vibrator?.vibrate(effect) }
        performHaptic
    }
}

private fun Context.settingsVibrator(): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
            ?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

private const val REFERENCE_SLIDER_STEPS = 50
private val NOISE_ATTENUATION_SLIDER_STEPS =
    ((NoiseAttenuation.MAX_PERCENT - NoiseAttenuation.MIN_PERCENT) / NoiseAttenuation.STEP_PERCENT)
        .roundToInt() - 1
private const val SETTINGS_HAPTIC_DURATION_MS = 8L
