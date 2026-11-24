package com.example.vibetuner.ui.tuner

sealed interface TunerUiEvent {
    data object ToggleListening : TunerUiEvent

    data object OpenSettings : TunerUiEvent

    data object DismissSettings : TunerUiEvent

    data class ReferenceFrequencyChanged(val referenceA4Hz: Double) : TunerUiEvent
}
