package de.fff.ccgt.ui.tuner

import de.fff.ccgt.audio.spectral.SpectralProfile
import de.fff.ccgt.settings.TunerViewMode
import de.fff.ccgt.domain.model.TuningState
import de.fff.ccgt.domain.model.TuningTarget

enum class MicrophonePermission {
    UNKNOWN,
    GRANTED,
    DENIED
}

data class TunerUiState(
    val permission: MicrophonePermission = MicrophonePermission.UNKNOWN,
    val referenceA4Hz: Double = TuningTarget.DEFAULT_REFERENCE_A4_HZ,
    val tuning: TuningState? = null,
    val detectedFrequencyHz: Double? = null,
    val audioFrameRate: Float? = null,
    val pitchHistory: List<PitchSample> = emptyList(),
    val spectralProfiles: List<SpectralProfile> = emptyList(),
    val selectedSpectrumFrequencyHz: Double? = null,
    val isSpectrumLogScale: Boolean = false,
    val isHistogramSlowScroll: Boolean = false,
    val viewMode: TunerViewMode = TunerViewMode.NEEDLE,
    val keepScreenOn: Boolean = false,
    val isListening: Boolean = false,
    val isPaused: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val errorMessage: String? = null
) {
    val isPermissionGranted: Boolean
        get() = permission == MicrophonePermission.GRANTED
}
