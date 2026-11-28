package com.example.vibetuner.ui.tuner

import com.example.vibetuner.audio.spectral.SpectralProfile
import com.example.vibetuner.data.settings.TunerViewMode
import com.example.vibetuner.domain.model.TuningState
import com.example.vibetuner.domain.model.TuningTarget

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
