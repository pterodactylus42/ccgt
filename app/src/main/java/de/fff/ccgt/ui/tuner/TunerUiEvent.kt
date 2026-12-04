package de.fff.ccgt.ui.tuner

import de.fff.ccgt.settings.TunerViewMode

sealed interface TunerUiEvent {
    data object ToggleListening : TunerUiEvent

    data object OpenSettings : TunerUiEvent

    data object DismissSettings : TunerUiEvent

    data object ToggleTerminalMode : TunerUiEvent

    data class ReferenceFrequencyChanged(val referenceA4Hz: Double) : TunerUiEvent

    data class NoiseAttenuationChanged(val percent: Float) : TunerUiEvent

    data class ViewModeChanged(val viewMode: TunerViewMode) : TunerUiEvent

    data class SpectrumFrequencySelected(val frequencyHz: Double) : TunerUiEvent

    data class KeepScreenOnChanged(val enabled: Boolean) : TunerUiEvent

    data class TerminalFontColorChanged(val colorArgb: Int) : TunerUiEvent

    data object ResetSpectralProfiles : TunerUiEvent

    data object ToggleSpectrumScale : TunerUiEvent

    data object ToggleHistogramScrollSpeed : TunerUiEvent
}
