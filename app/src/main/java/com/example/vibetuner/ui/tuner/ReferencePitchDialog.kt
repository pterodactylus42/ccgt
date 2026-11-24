package com.example.vibetuner.ui.tuner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vibetuner.domain.model.TuningTarget
import kotlin.math.roundToInt

@Composable
fun ReferencePitchDialog(
    referenceA4Hz: Double,
    onReferenceChanged: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    var sliderValue by remember(referenceA4Hz) {
        mutableStateOf(referenceA4Hz.toFloat())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reference pitch") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Set the frequency of A4. Orchestras commonly use 440 Hz or 442 Hz.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "A4 = ${sliderValue.roundToInt()} Hz",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                Slider(
                    value = sliderValue,
                    onValueChange = { value -> sliderValue = value },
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
                    ReferencePresetButton(
                        label = "440 Hz",
                        selected = referenceA4Hz == 440.0,
                        onClick = {
                            sliderValue = 440f
                            onReferenceChanged(440.0)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ReferencePresetButton(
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
                    text = "Range ${TuningTarget.MIN_REFERENCE_A4_HZ.roundToInt()}\u2013" +
                        "${TuningTarget.MAX_REFERENCE_A4_HZ.roundToInt()} Hz",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun ReferencePresetButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selected) {
        Button(onClick = onClick, modifier = modifier) {
            Text(label)
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) {
            Text(label)
        }
    }
}

private const val REFERENCE_SLIDER_STEPS = 50
