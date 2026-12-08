package de.fff.ccgt.ui.tuner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import de.fff.ccgt.audio.AudioFocusChange
import de.fff.ccgt.audio.AudioFocusController
import de.fff.ccgt.audio.PitchSource
import de.fff.ccgt.audio.spectral.SpectralProfile
import de.fff.ccgt.audio.spectral.SpectralProfiler
import de.fff.ccgt.settings.SettingsRepository
import de.fff.ccgt.settings.TerminalStyle
import de.fff.ccgt.settings.TunerViewMode
import de.fff.ccgt.domain.model.NoiseAttenuation
import de.fff.ccgt.domain.model.PitchReading
import de.fff.ccgt.domain.model.TuningTarget
import de.fff.ccgt.domain.tuning.TuningEvaluator
import de.fff.ccgt.domain.tuning.TuningStabilizer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

class TunerViewModel(
    private val pitchSource: PitchSource,
    private val audioFocusController: AudioFocusController,
    private val settingsRepository: SettingsRepository,
    private val spectralProfiler: SpectralProfiler,
    private val tuningEvaluator: TuningEvaluator = TuningEvaluator()
) : ViewModel() {

    private val _uiState = MutableStateFlow(TunerUiState())
    val uiState: StateFlow<TunerUiState> = _uiState.asStateFlow()

    private var isForeground = false
    private var userPaused = false
    private var lastReading: PitchReading? = null
    private var tuningTarget = TuningTarget()
    private val audioFrameRateMeter = AudioFrameRateMeter()
    private val tuningStabilizer = TuningStabilizer(tuningEvaluator)
    private var noiseRepairFeedbackJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository.referenceA4Hz
                .catch { emit(TuningTarget.DEFAULT_REFERENCE_A4_HZ) }
                .collect { referenceA4Hz ->
                    applyReference(referenceA4Hz, persist = false)
                }
        }

        viewModelScope.launch {
            settingsRepository.viewMode
                .catch { emit(TunerViewMode.NEEDLE) }
                .collect { viewMode ->
                    applyViewMode(viewMode, persist = false)
                }
        }

        viewModelScope.launch {
            settingsRepository.keepScreenOn
                .catch { emit(false) }
                .collect { enabled ->
                    applyKeepScreenOn(enabled, persist = false)
                }
        }

        viewModelScope.launch {
            settingsRepository.noiseAttenuationPercent
                .catch { emit(NoiseAttenuation.DEFAULT_PERCENT) }
                .collect { percent ->
                    applyNoiseAttenuation(percent, persist = false)
                }
        }

        viewModelScope.launch {
            settingsRepository.terminalFontColor
                .catch { emit(TerminalStyle.DEFAULT_FONT_COLOR_ARGB) }
                .collect { colorArgb ->
                    applyTerminalFontColor(colorArgb, persist = false)
                }
        }

        viewModelScope.launch {
            spectralProfiler.collectedProfiles.collect { profiles ->
                applySpectralProfiles(profiles)
            }
        }

        viewModelScope.launch {
            pitchSource.spectrumFrames
                .catch { }
                .collect { frame ->
                    _uiState.update { state ->
                        if (state.isLegacyMode) {
                            state.copy(spectrumFrame = frame)
                        } else {
                            state
                        }
                    }
                }
        }

        viewModelScope.launch {
            pitchSource.readings
                .catch { throwable -> handleAudioError(throwable) }
                .collect { reading ->
                    val timestampNanos = System.nanoTime()
                    val audioFrameRate = audioFrameRateMeter.record(timestampNanos)
                    lastReading = reading
                    if (reading?.isRepaired == true) {
                        showNoiseRepairFeedback()
                    }
                    val tuning = tuningStabilizer.stabilize(reading, tuningTarget, timestampNanos)
                    val sample = if (reading != null && tuning != null && !tuning.isHeld) {
                        PitchSample(
                            timestampNanos = timestampNanos,
                            frequencyHz = reading.frequencyHz,
                            cents = tuning.cents,
                            confidence = tuning.confidence
                        )
                    } else {
                        null
                    }
                    _uiState.update { state ->
                        state.copy(
                            tuning = tuning,
                            detectedFrequencyHz = when {
                                tuning == null -> null
                                tuning.isHeld -> state.detectedFrequencyHz
                                else -> reading?.frequencyHz
                            },
                            audioFrameRate = audioFrameRate,
                            pitchHistory = if (sample != null) {
                                state.pitchHistory.plus(sample).takeLast(MAX_PITCH_HISTORY)
                            } else {
                                state.pitchHistory
                            }
                        )
                    }
                }
        }

        viewModelScope.launch {
            pitchSource.errors.collect { throwable -> handleAudioError(throwable) }
        }
    }

    fun onEvent(event: TunerUiEvent) {
        when (event) {
            TunerUiEvent.ToggleListening -> toggleListening()
            TunerUiEvent.OpenSettings -> _uiState.update { it.copy(isSettingsOpen = true) }
            TunerUiEvent.DismissSettings -> _uiState.update { it.copy(isSettingsOpen = false) }
            TunerUiEvent.ToggleLegacyMode -> toggleLegacyMode()
            is TunerUiEvent.ReferenceFrequencyChanged ->
                applyReference(event.referenceA4Hz, persist = true)
            is TunerUiEvent.NoiseAttenuationChanged ->
                applyNoiseAttenuation(event.percent, persist = true)
            is TunerUiEvent.ViewModeChanged -> applyViewMode(event.viewMode, persist = true)
            is TunerUiEvent.SpectrumFrequencySelected ->
                selectSpectrumFrequency(event.frequencyHz)
            is TunerUiEvent.KeepScreenOnChanged ->
                applyKeepScreenOn(event.enabled, persist = true)
            is TunerUiEvent.TerminalFontColorChanged ->
                applyTerminalFontColor(event.colorArgb, persist = true)
            TunerUiEvent.ResetSpectralProfiles -> spectralProfiler.reset()
            TunerUiEvent.ToggleSpectrumScale -> _uiState.update { state ->
                state.copy(isSpectrumLogScale = !state.isSpectrumLogScale)
            }
            TunerUiEvent.ToggleHistogramScrollSpeed -> _uiState.update { state ->
                state.copy(isHistogramSlowScroll = !state.isHistogramSlowScroll)
            }
        }
    }

    fun onHostStarted(hasMicrophonePermission: Boolean) {
        isForeground = true

        if (hasMicrophonePermission) {
            updatePermission(granted = true)
            if (userPaused) {
                _uiState.update { it.copy(isPaused = true) }
            } else {
                startListening()
            }
        } else {
            _uiState.update {
                it.copy(
                    permission = if (it.permission == MicrophonePermission.UNKNOWN) {
                        MicrophonePermission.UNKNOWN
                    } else {
                        MicrophonePermission.DENIED
                    }
                )
            }
            stopListening(abandonFocus = true, paused = false)
        }
    }

    fun onHostStopped() {
        isForeground = false
        stopListening(abandonFocus = true, paused = false)
    }

    fun onPermissionChanged(granted: Boolean) {
        updatePermission(granted)

        if (granted) {
            if (isForeground && !userPaused) {
                startListening()
            }
        } else {
            stopListening(abandonFocus = true, paused = false)
        }
    }

    override fun onCleared() {
        runCatching { pitchSource.setSpectrumEnabled(false) }
        runCatching { pitchSource.stop() }
        audioFocusController.abandonFocus()
        super.onCleared()
    }

    private fun showNoiseRepairFeedback() {
        noiseRepairFeedbackJob?.cancel()
        noiseRepairFeedbackJob = viewModelScope.launch {
            _uiState.update { it.copy(isNoiseRepairFeedbackVisible = true) }
            delay(NOISE_REPAIR_FEEDBACK_DURATION_MS)
            _uiState.update { it.copy(isNoiseRepairFeedbackVisible = false) }
            noiseRepairFeedbackJob = null
        }
    }

    private fun cancelNoiseRepairFeedback() {
        noiseRepairFeedbackJob?.cancel()
        noiseRepairFeedbackJob = null
    }

    private fun toggleLegacyMode() {
        val enabled = !_uiState.value.isLegacyMode
        runCatching { pitchSource.setSpectrumEnabled(enabled) }
        _uiState.update { state ->
            state.copy(
                isLegacyMode = enabled,
                isSettingsOpen = false,
                spectrumFrame = if (enabled) state.spectrumFrame else null
            )
        }
    }

    private fun toggleListening() {
        if (_uiState.value.permission != MicrophonePermission.GRANTED) return

        if (_uiState.value.isListening) {
            userPaused = true
            stopListening(abandonFocus = true, paused = true)
        } else {
            if (!isForeground) return
            userPaused = false
            startListening()
        }
    }

    private fun startListening() {
        if (!isForeground) return
        if (_uiState.value.permission != MicrophonePermission.GRANTED) return
        if (_uiState.value.isListening) return

        audioFrameRateMeter.reset()
        cancelNoiseRepairFeedback()
        tuningStabilizer.reset()
        val focusGranted = audioFocusController.requestFocus(::handleAudioFocusChange)
        if (!focusGranted) {
            _uiState.update {
                it.copy(
                    isListening = false,
                    isPaused = true,
                    tuning = null,
                    detectedFrequencyHz = null,
                    audioFrameRate = null,
                    pitchHistory = emptyList(),
                    spectrumFrame = null,
                    isNoiseRepairFeedbackVisible = false,
                    errorMessage = "Audio focus is unavailable. Stop other audio and try again."
                )
            }
            return
        }

        val started = runCatching { pitchSource.start() }
            .onFailure { throwable -> handleAudioError(throwable) }
            .isSuccess
        if (!started) return

        _uiState.update {
            it.copy(
                isListening = true,
                isPaused = false,
                tuning = null,
                detectedFrequencyHz = null,
                audioFrameRate = null,
                pitchHistory = emptyList(),
                spectrumFrame = null,
                isNoiseRepairFeedbackVisible = false,
                errorMessage = null
            )
        }
    }

    private fun stopListening(abandonFocus: Boolean, paused: Boolean) {
        audioFrameRateMeter.reset()
        cancelNoiseRepairFeedback()
        tuningStabilizer.reset()
        runCatching { pitchSource.stop() }
        lastReading = null
        if (abandonFocus) {
            audioFocusController.abandonFocus()
        }
        _uiState.update {
            it.copy(
                isListening = false,
                isPaused = paused,
                tuning = null,
                detectedFrequencyHz = null,
                audioFrameRate = null,
                pitchHistory = emptyList(),
                spectrumFrame = null,
                isNoiseRepairFeedbackVisible = false
            )
        }
    }

    private fun handleAudioFocusChange(change: AudioFocusChange) {
        when (change) {
            AudioFocusChange.GAIN -> {
                if (isForeground && !userPaused && _uiState.value.permission == MicrophonePermission.GRANTED) {
                    startListening()
                }
            }

            AudioFocusChange.LOSS -> {
                userPaused = true
                stopListening(abandonFocus = true, paused = true)
            }

            AudioFocusChange.LOSS_TRANSIENT,
            AudioFocusChange.LOSS_TRANSIENT_CAN_DUCK ->
                stopListening(abandonFocus = false, paused = true)
        }
    }

    private fun applyReference(referenceA4Hz: Double, persist: Boolean) {
        val target = runCatching { TuningTarget(referenceA4Hz) }.getOrNull() ?: return
        tuningTarget = target
        tuningStabilizer.reset()
        val tuning = lastReading?.let { reading ->
            tuningStabilizer.stabilize(reading, target, System.nanoTime())
        }

        _uiState.update { state ->
            state.copy(
                referenceA4Hz = target.referenceA4Hz,
                tuning = tuning,
                pitchHistory = state.pitchHistory.mapNotNull { sample ->
                    val reading = PitchReading(sample.frequencyHz, sample.confidence)
                    evaluate(reading)?.let { evaluated -> sample.copy(cents = evaluated.cents) }
                }
            )
        }

        if (persist) {
            viewModelScope.launch {
                runCatching { settingsRepository.setReferenceA4Hz(target.referenceA4Hz) }
            }
        }
    }

    private fun applyViewMode(viewMode: TunerViewMode, persist: Boolean) {
        _uiState.update { state ->
            state.copy(viewMode = viewMode)
        }

        if (persist) {
            viewModelScope.launch {
                runCatching { settingsRepository.setViewMode(viewMode) }
            }
        }
    }

    private fun applySpectralProfiles(profiles: List<SpectralProfile>) {
        val sortedProfiles = profiles.sortedBy { it.frequencyHz }
        _uiState.update { state ->
            state.copy(
                spectralProfiles = sortedProfiles,
                selectedSpectrumFrequencyHz = nearestProfileFrequency(
                    sortedProfiles,
                    state.selectedSpectrumFrequencyHz
                )
            )
        }
    }

    private fun selectSpectrumFrequency(frequencyHz: Double) {
        if (!frequencyHz.isFinite() || frequencyHz <= 0.0) return
        _uiState.update { state ->
            state.copy(
                selectedSpectrumFrequencyHz = nearestProfileFrequency(
                    state.spectralProfiles,
                    frequencyHz
                )
            )
        }
    }

    private fun nearestProfileFrequency(
        profiles: List<SpectralProfile>,
        frequencyHz: Double?
    ): Double? {
        if (profiles.isEmpty()) return null
        if (frequencyHz == null || !frequencyHz.isFinite()) {
            return profiles.first().frequencyHz
        }
        return profiles.minByOrNull { profile ->
            abs(profile.frequencyHz - frequencyHz)
        }?.frequencyHz
    }

    private fun applyKeepScreenOn(enabled: Boolean, persist: Boolean) {
        _uiState.update { state ->
            state.copy(keepScreenOn = enabled)
        }

        if (persist) {
            viewModelScope.launch {
                runCatching { settingsRepository.setKeepScreenOn(enabled) }
            }
        }
    }

    private fun applyTerminalFontColor(colorArgb: Int, persist: Boolean) {
        val normalized = TerminalStyle.normalizeFontColor(colorArgb)
        _uiState.update { state ->
            state.copy(terminalFontColor = normalized)
        }

        if (persist) {
            viewModelScope.launch {
                runCatching { settingsRepository.setTerminalFontColor(normalized) }
            }
        }
    }

    private fun applyNoiseAttenuation(percent: Float, persist: Boolean) {
        val sanitized = NoiseAttenuation.sanitize(percent)
        _uiState.update { state ->
            state.copy(noiseAttenuationPercent = sanitized)
        }
        runCatching { pitchSource.setNoiseAttenuationPercent(sanitized) }

        if (persist) {
            viewModelScope.launch {
                runCatching { settingsRepository.setNoiseAttenuationPercent(sanitized) }
            }
        }
    }

    private fun evaluate(reading: PitchReading) = runCatching {
        tuningEvaluator.evaluate(reading, tuningTarget)
    }.getOrNull()

    private fun updatePermission(granted: Boolean) {
        _uiState.update {
            it.copy(
                permission = if (granted) {
                    MicrophonePermission.GRANTED
                } else {
                    MicrophonePermission.DENIED
                }
            )
        }
    }

    private fun handleAudioError(throwable: Throwable) {
        audioFrameRateMeter.reset()
        cancelNoiseRepairFeedback()
        tuningStabilizer.reset()
        runCatching { pitchSource.stop() }
        audioFocusController.abandonFocus()
        lastReading = null

        _uiState.update {
            it.copy(
                permission = if (throwable is SecurityException) {
                    MicrophonePermission.DENIED
                } else {
                    it.permission
                },
                isListening = false,
                isPaused = true,
                tuning = null,
                detectedFrequencyHz = null,
                audioFrameRate = null,
                pitchHistory = emptyList(),
                spectrumFrame = null,
                isNoiseRepairFeedbackVisible = false,
                errorMessage = throwable.message
                    ?.takeIf { message -> message.isNotBlank() }
                    ?: "Microphone input failed."
            )
        }
    }

    companion object {
        const val MAX_PITCH_HISTORY = 64
        private const val NOISE_REPAIR_FEEDBACK_DURATION_MS = 1_200L

        fun factory(
            pitchSource: PitchSource,
            audioFocusController: AudioFocusController,
            settingsRepository: SettingsRepository,
            spectralProfiler: SpectralProfiler,
            tuningEvaluator: TuningEvaluator = TuningEvaluator()
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(TunerViewModel::class.java)) {
                    "Unsupported ViewModel class: ${modelClass.name}"
                }
                return TunerViewModel(
                    pitchSource = pitchSource,
                    audioFocusController = audioFocusController,
                    settingsRepository = settingsRepository,
                    spectralProfiler = spectralProfiler,
                    tuningEvaluator = tuningEvaluator
                ) as T
            }
        }
    }
}
