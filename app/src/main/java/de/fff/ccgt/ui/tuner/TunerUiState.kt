package de.fff.ccgt.ui.tuner

import de.fff.ccgt.audio.SpectrumFrame
import de.fff.ccgt.audio.spectral.SpectralProfile
import de.fff.ccgt.settings.TerminalStyle
import de.fff.ccgt.settings.TunerViewMode
import de.fff.ccgt.domain.model.NoiseAttenuation
import de.fff.ccgt.domain.model.TuningState
import de.fff.ccgt.domain.model.TuningTarget
import de.fff.ccgt.domain.tuning.TuningStabilizer

internal const val LOW_CONFIDENCE_THRESHOLD = TuningStabilizer.DEFAULT_LOW_CONFIDENCE_THRESHOLD

enum class MicrophonePermission {
    UNKNOWN,
    GRANTED,
    DENIED
}

data class TunerUiState(
    val permission: MicrophonePermission = MicrophonePermission.UNKNOWN,
    val referenceA4Hz: Double = TuningTarget.DEFAULT_REFERENCE_A4_HZ,
    val noiseAttenuationPercent: Float = NoiseAttenuation.DEFAULT_PERCENT,
    val tuning: TuningState? = null,
    val detectedFrequencyHz: Double? = null,
    val audioFrameRate: Float? = null,
    val pitchHistory: List<PitchSample> = emptyList(),
    val spectrumFrame: SpectrumFrame? = null,
    val spectralProfiles: List<SpectralProfile> = emptyList(),
    val selectedSpectrumFrequencyHz: Double? = null,
    val isSpectrumLogScale: Boolean = false,
    val isHistogramSlowScroll: Boolean = false,
    val viewMode: TunerViewMode = TunerViewMode.NEEDLE,
    val keepScreenOn: Boolean = false,
    val terminalFontColor: Int = TerminalStyle.DEFAULT_FONT_COLOR_ARGB,
    val isListening: Boolean = false,
    val isPaused: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val isLegacyMode: Boolean = false,
    val isNoiseRepairFeedbackVisible: Boolean = false,
    val errorMessage: String? = null
) {
    val isPermissionGranted: Boolean
        get() = permission == MicrophonePermission.GRANTED
}
