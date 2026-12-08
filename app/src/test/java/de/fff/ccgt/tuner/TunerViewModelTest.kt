package de.fff.ccgt.tuner

import de.fff.ccgt.audio.AudioFocusChange
import de.fff.ccgt.audio.AudioFocusController
import de.fff.ccgt.audio.PitchSource
import de.fff.ccgt.audio.SpectrumFrame
import de.fff.ccgt.audio.spectral.SpectralProfile
import de.fff.ccgt.audio.spectral.SpectralProfiler
import de.fff.ccgt.settings.SettingsRepository
import de.fff.ccgt.settings.TerminalStyle
import de.fff.ccgt.settings.TunerViewMode
import de.fff.ccgt.domain.model.Note
import de.fff.ccgt.domain.model.NoteName
import de.fff.ccgt.domain.model.NoiseAttenuation
import de.fff.ccgt.domain.model.PitchReading
import de.fff.ccgt.domain.model.TuningStatus
import de.fff.ccgt.domain.tuning.TuningEvaluator
import de.fff.ccgt.ui.tuner.MicrophonePermission
import de.fff.ccgt.ui.tuner.TunerUiEvent
import de.fff.ccgt.ui.tuner.TunerViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TunerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val pitchSource = FakePitchSource()
    private val focusController = FakeAudioFocusController()
    private val settingsRepository = FakeSettingsRepository()
    private val spectralProfiler = FakeSpectralProfiler()

    @Test
    fun `granted permission starts listening`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()

        viewModel.onHostStarted(true)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(MicrophonePermission.GRANTED, state.permission)
        assertTrue(state.isListening)
        assertTrue(pitchSource.started)
        assertEquals(1, focusController.requestCount)
    }

    @Test
    fun `missing permission does not start audio`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()

        viewModel.onHostStarted(false)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(MicrophonePermission.UNKNOWN, state.permission)
        assertFalse(state.isListening)
        assertFalse(pitchSource.started)
        assertEquals(0, focusController.requestCount)
    }

    @Test
    fun `revoked permission is marked denied on next host start`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            viewModel.onHostStarted(true)
            advanceUntilIdle()

            viewModel.onHostStopped()
            viewModel.onHostStarted(false)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(MicrophonePermission.DENIED, state.permission)
            assertFalse(state.isListening)
            assertFalse(pitchSource.started)
        }

    @Test
    fun `denied audio focus shows error and does not start source`() =
        runTest(mainDispatcherRule.dispatcher) {
            focusController.requestResult = false
            val viewModel = createViewModel()

            viewModel.onHostStarted(true)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isListening)
            assertTrue(state.isPaused)
            assertFalse(pitchSource.started)
            assertTrue(state.errorMessage != null)
        }

    @Test
    fun `pitch reading is mapped to note cents and status`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            viewModel.onHostStarted(true)
            advanceUntilIdle()

            pitchSource.emitReading(PitchReading(frequencyHz = 440.0, confidence = 0.95f))
            advanceUntilIdle()

            val tuning = requireNotNull(viewModel.uiState.value.tuning)
            assertEquals(Note(NoteName.A, 4), tuning.note)
            assertEquals(0.0, tuning.cents, 0.01)
            assertEquals(TuningStatus.IN_TUNE, tuning.status)
        }

    @Test
    fun `repaired reading shows feedback briefly`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            viewModel.onHostStarted(true)
            advanceUntilIdle()

            pitchSource.emitReading(PitchReading(frequencyHz = 440.0, confidence = 0.95f))
            runCurrent()
            assertFalse(viewModel.uiState.value.isNoiseRepairFeedbackVisible)

            pitchSource.emitReading(
                PitchReading(
                    frequencyHz = 440.0,
                    confidence = 0.95f,
                    isRepaired = true
                )
            )
            runCurrent()
            assertTrue(viewModel.uiState.value.isNoiseRepairFeedbackVisible)

            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isNoiseRepairFeedbackVisible)
        }

    @Test
    fun `low confidence reading holds the last stable tuning`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            viewModel.onHostStarted(true)
            advanceUntilIdle()

            pitchSource.emitReading(PitchReading(frequencyHz = 440.0, confidence = 0.95f))
            advanceUntilIdle()
            pitchSource.emitReading(PitchReading(frequencyHz = 442.0, confidence = 0.75f))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            val tuning = requireNotNull(state.tuning)
            assertEquals(0.0, tuning.cents, 0.01)
            assertEquals(0.75f, tuning.confidence, 0.0f)
            assertTrue(tuning.isHeld)
            assertEquals(440.0, requireNotNull(state.detectedFrequencyHz), 0.01)
            assertEquals(1, state.pitchHistory.size)
            assertEquals(440.0, state.pitchHistory.single().frequencyHz, 0.01)
        }

    @Test
    fun `stopping clears repair feedback`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            viewModel.onHostStarted(true)
            advanceUntilIdle()

            pitchSource.emitReading(
                PitchReading(
                    frequencyHz = 440.0,
                    confidence = 0.95f,
                    isRepaired = true
                )
            )
            runCurrent()
            assertTrue(viewModel.uiState.value.isNoiseRepairFeedbackVisible)

            viewModel.onHostStopped()
            assertFalse(viewModel.uiState.value.isNoiseRepairFeedbackVisible)
        }

    @Test
    fun `reference change retunes the last reading and persists`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            viewModel.onHostStarted(true)
            advanceUntilIdle()
            pitchSource.emitReading(PitchReading(frequencyHz = 442.0, confidence = 0.95f))
            advanceUntilIdle()

            assertEquals(TuningStatus.SHARP, viewModel.uiState.value.tuning?.status)

            viewModel.onEvent(TunerUiEvent.ReferenceFrequencyChanged(442.0))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(442.0, state.referenceA4Hz, 0.0)
            val tuning = requireNotNull(state.tuning)
            assertEquals(0.0, tuning.cents, 0.1)
            assertEquals(TuningStatus.IN_TUNE, tuning.status)
            assertEquals(listOf(442.0), settingsRepository.savedValues)
        }

    @Test
    fun `toggle pauses and resumes listening`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        viewModel.onHostStarted(true)
        advanceUntilIdle()
        pitchSource.emitReading(PitchReading(frequencyHz = 440.0, confidence = 0.95f))
        advanceUntilIdle()

        viewModel.onEvent(TunerUiEvent.ToggleListening)
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertFalse(state.isListening)
        assertTrue(state.isPaused)
        assertEquals(null, state.tuning)
        assertFalse(pitchSource.started)
        assertTrue(focusController.abandonCount > 0)

        viewModel.onEvent(TunerUiEvent.ToggleListening)
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertTrue(state.isListening)
        assertFalse(state.isPaused)
        assertTrue(pitchSource.started)
    }

    @Test
    fun `transient focus loss pauses and focus gain resumes`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            viewModel.onHostStarted(true)
            advanceUntilIdle()

            focusController.deliver(AudioFocusChange.LOSS_TRANSIENT)
            advanceUntilIdle()

            var state = viewModel.uiState.value
            assertFalse(state.isListening)
            assertTrue(state.isPaused)
            assertFalse(pitchSource.started)
            assertEquals(0, focusController.abandonCount)

            focusController.deliver(AudioFocusChange.GAIN)
            advanceUntilIdle()

            state = viewModel.uiState.value
            assertTrue(state.isListening)
            assertFalse(state.isPaused)
            assertTrue(pitchSource.started)
        }

    @Test
    fun `audio error stops listening and exposes message`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            viewModel.onHostStarted(true)
            advanceUntilIdle()

            pitchSource.emitError(IllegalStateException("Microphone unavailable"))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isListening)
            assertTrue(state.isPaused)
            assertEquals("Microphone unavailable", state.errorMessage)
            assertEquals(null, state.tuning)
            assertTrue(focusController.abandonCount > 0)
        }

    @Test
    fun `permission revocation stops listening`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        viewModel.onHostStarted(true)
        advanceUntilIdle()

        viewModel.onPermissionChanged(false)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(MicrophonePermission.DENIED, state.permission)
        assertFalse(state.isListening)
        assertFalse(pitchSource.started)
        assertTrue(focusController.abandonCount > 0)
    }

    @Test
    fun `stored reference is loaded on initialization`() =
        runTest(mainDispatcherRule.dispatcher) {
            settingsRepository.setInitialReference(442.0)

            val viewModel = createViewModel()
            advanceUntilIdle()

            assertEquals(442.0, viewModel.uiState.value.referenceA4Hz, 0.0)
        }

    @Test
    fun `pitch reading exposes detected frequency and history`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            viewModel.onHostStarted(true)
            advanceUntilIdle()

            pitchSource.emitReading(PitchReading(frequencyHz = 440.0, confidence = 0.95f))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(440.0, requireNotNull(state.detectedFrequencyHz), 0.0)
            assertEquals(1, state.pitchHistory.size)
            val sample = state.pitchHistory.single()
            assertEquals(440.0, sample.frequencyHz, 0.0)
            assertEquals(0.0, sample.cents, 0.1)
            assertEquals(0.95f, sample.confidence, 0.0f)
        }

    @Test
    fun `stopping listening clears detected frequency and history`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            viewModel.onHostStarted(true)
            advanceUntilIdle()
            pitchSource.emitReading(PitchReading(frequencyHz = 440.0, confidence = 0.95f))
            advanceUntilIdle()

            viewModel.onEvent(TunerUiEvent.ToggleListening)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(null, state.detectedFrequencyHz)
            assertTrue(state.pitchHistory.isEmpty())
        }

    @Test
    fun `pitch history is capped`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        viewModel.onHostStarted(true)
        advanceUntilIdle()

        repeat(TunerViewModel.MAX_PITCH_HISTORY + 10) { index ->
            pitchSource.emitReading(
                PitchReading(frequencyHz = 440.0 + index * 0.01, confidence = 0.95f)
            )
        }
        advanceUntilIdle()

        val history = viewModel.uiState.value.pitchHistory
        assertEquals(TunerViewModel.MAX_PITCH_HISTORY, history.size)
        assertEquals(
            440.0 + (TunerViewModel.MAX_PITCH_HISTORY + 10 - 1) * 0.01,
            history.last().frequencyHz,
            1e-9
        )
    }

    @Test
    fun `legacy mode toggles, closes settings, and controls the spectrum`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()
            assertFalse(pitchSource.spectrumEnabled)

            viewModel.onEvent(TunerUiEvent.OpenSettings)
            viewModel.onEvent(TunerUiEvent.ToggleLegacyMode)

            assertTrue(viewModel.uiState.value.isLegacyMode)
            assertFalse(viewModel.uiState.value.isSettingsOpen)
            assertTrue(pitchSource.spectrumEnabled)

            val frame = SpectrumFrame(
                sampleRateHz = 48_000,
                magnitudes = floatArrayOf(0f, 1f, 0.5f)
            )
            pitchSource.emitSpectrum(frame)
            advanceUntilIdle()

            assertSame(frame, viewModel.uiState.value.spectrumFrame)

            viewModel.onEvent(TunerUiEvent.ToggleLegacyMode)

            assertFalse(viewModel.uiState.value.isLegacyMode)
            assertFalse(pitchSource.spectrumEnabled)
            assertNull(viewModel.uiState.value.spectrumFrame)
        }

    @Test
    fun `spectrum frames are ignored outside legacy mode`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            pitchSource.emitSpectrum(
                SpectrumFrame(sampleRateHz = 48_000, magnitudes = floatArrayOf(0f, 1f))
            )
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.spectrumFrame)
        }

    @Test
    fun `view mode change updates state and persists`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onEvent(TunerUiEvent.ViewModeChanged(TunerViewMode.HISTOGRAM))
            advanceUntilIdle()

            assertEquals(TunerViewMode.HISTOGRAM, viewModel.uiState.value.viewMode)
            assertEquals(listOf(TunerViewMode.HISTOGRAM), settingsRepository.savedViewModes)
        }

    @Test
    fun `stored view mode is loaded on initialization`() =
        runTest(mainDispatcherRule.dispatcher) {
            settingsRepository.setInitialViewMode(TunerViewMode.HISTOGRAM)

            val viewModel = createViewModel()
            advanceUntilIdle()

            assertEquals(TunerViewMode.HISTOGRAM, viewModel.uiState.value.viewMode)
        }

    @Test
    fun `histogram scroll speed toggles between normal and slow`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isHistogramSlowScroll)

            viewModel.onEvent(TunerUiEvent.ToggleHistogramScrollSpeed)
            assertTrue(viewModel.uiState.value.isHistogramSlowScroll)

            viewModel.onEvent(TunerUiEvent.ToggleHistogramScrollSpeed)
            assertFalse(viewModel.uiState.value.isHistogramSlowScroll)
        }

    @Test
    fun `collected spectra are sorted and default to the lowest frequency`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()

            spectralProfiler.emitProfiles(
                listOf(spectrumProfile(440.0), spectrumProfile(220.0))
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(listOf(220.0, 440.0), state.spectralProfiles.map { it.frequencyHz })
            assertEquals(220.0, requireNotNull(state.selectedSpectrumFrequencyHz), 0.0)
        }

    @Test
    fun `spectrum selection uses the nearest recorded frequency`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            spectralProfiler.emitProfiles(
                listOf(spectrumProfile(220.0), spectrumProfile(440.0))
            )
            advanceUntilIdle()

            viewModel.onEvent(TunerUiEvent.SpectrumFrequencySelected(430.0))
            advanceUntilIdle()

            assertEquals(
                440.0,
                requireNotNull(viewModel.uiState.value.selectedSpectrumFrequencyHz),
                0.0
            )
        }

    @Test
    fun `spectrum selection follows merged profiles`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            spectralProfiler.emitProfiles(
                listOf(spectrumProfile(220.0), spectrumProfile(440.0))
            )
            advanceUntilIdle()
            viewModel.onEvent(TunerUiEvent.SpectrumFrequencySelected(440.0))
            advanceUntilIdle()

            spectralProfiler.emitProfiles(
                listOf(spectrumProfile(220.0), spectrumProfile(441.0))
            )
            advanceUntilIdle()

            assertEquals(
                441.0,
                requireNotNull(viewModel.uiState.value.selectedSpectrumFrequencyHz),
                0.0
            )
        }

    @Test
    fun `spectrum scale toggles between linear and log`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            assertFalse(viewModel.uiState.value.isSpectrumLogScale)

            viewModel.onEvent(TunerUiEvent.ToggleSpectrumScale)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isSpectrumLogScale)

            viewModel.onEvent(TunerUiEvent.ToggleSpectrumScale)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isSpectrumLogScale)
        }

    @Test
    fun `keep screen on change updates state and persists`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onEvent(TunerUiEvent.KeepScreenOnChanged(true))
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.keepScreenOn)
            assertEquals(listOf(true), settingsRepository.savedKeepScreenOn)
        }

    @Test
    fun `stored keep screen on is loaded on initialization`() =
        runTest(mainDispatcherRule.dispatcher) {
            settingsRepository.setInitialKeepScreenOn(true)

            val viewModel = createViewModel()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.keepScreenOn)
        }

    @Test
    fun `terminal font color change updates state and persists`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()
            val color = 0xFFFFC857.toInt()

            viewModel.onEvent(TunerUiEvent.TerminalFontColorChanged(color))
            advanceUntilIdle()

            assertEquals(color, viewModel.uiState.value.terminalFontColor)
            assertEquals(listOf(color), settingsRepository.savedTerminalFontColors)
        }

    @Test
    fun `stored terminal font color is loaded on initialization`() =
        runTest(mainDispatcherRule.dispatcher) {
            val color = 0xFF66D9FF.toInt()
            settingsRepository.setInitialTerminalFontColor(color)

            val viewModel = createViewModel()
            advanceUntilIdle()

            assertEquals(color, viewModel.uiState.value.terminalFontColor)
        }

    @Test
    fun `noise attenuation change updates state, applies to audio, and persists`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onEvent(TunerUiEvent.NoiseAttenuationChanged(15f))
            advanceUntilIdle()

            assertEquals(15f, viewModel.uiState.value.noiseAttenuationPercent, 0f)
            assertEquals(15f, pitchSource.attenuationPercents.last(), 0f)
            assertEquals(listOf(15f), settingsRepository.savedNoiseAttenuation)
        }

    @Test
    fun `stored noise attenuation is loaded and applied on initialization`() =
        runTest(mainDispatcherRule.dispatcher) {
            settingsRepository.setInitialNoiseAttenuation(20f)

            val viewModel = createViewModel()
            advanceUntilIdle()

            assertEquals(20f, viewModel.uiState.value.noiseAttenuationPercent, 0f)
            assertEquals(20f, pitchSource.attenuationPercents.last(), 0f)
        }

    @Test
    fun `noise attenuation is sanitized to the supported range`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onEvent(TunerUiEvent.NoiseAttenuationChanged(100f))
            advanceUntilIdle()

            assertEquals(NoiseAttenuation.MAX_PERCENT, viewModel.uiState.value.noiseAttenuationPercent, 0f)
            assertEquals(NoiseAttenuation.MAX_PERCENT, pitchSource.attenuationPercents.last(), 0f)
        }

    @Test
    fun `reset spectra clears profiler and state`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = createViewModel()
            spectralProfiler.emitProfiles(listOf(spectrumProfile(440.0)))
            advanceUntilIdle()
            assertEquals(1, viewModel.uiState.value.spectralProfiles.size)

            viewModel.onEvent(TunerUiEvent.ResetSpectralProfiles)
            advanceUntilIdle()

            assertEquals(1, spectralProfiler.resetCount)
            val state = viewModel.uiState.value
            assertTrue(state.spectralProfiles.isEmpty())
            assertEquals(null, state.selectedSpectrumFrequencyHz)
        }

    private fun spectrumProfile(
        frequencyHz: Double,
        sampleCount: Int = 1
    ): SpectralProfile = SpectralProfile(
        frequencyHz = frequencyHz,
        sampleRateHz = 44_100,
        fftSize = 8,
        magnitudes = FloatArray(5) { 1f },
        sampleCount = sampleCount
    )

    private fun TestScope.createViewModel(): TunerViewModel {
        val viewModel = TunerViewModel(
            pitchSource = pitchSource,
            audioFocusController = focusController,
            settingsRepository = settingsRepository,
            spectralProfiler = spectralProfiler,
            tuningEvaluator = TuningEvaluator()
        )
        advanceUntilIdle()
        return viewModel
    }
}

private class FakePitchSource : PitchSource {

    private val readingsFlow = MutableSharedFlow<PitchReading?>(extraBufferCapacity = 128)
    private val errorsFlow = MutableSharedFlow<Throwable>(extraBufferCapacity = 4)
    private val spectrumFlow = MutableSharedFlow<SpectrumFrame>(extraBufferCapacity = 8)

    override val readings: Flow<PitchReading?> = readingsFlow.asSharedFlow()
    override val errors: Flow<Throwable> = errorsFlow.asSharedFlow()
    override val spectrumFrames: Flow<SpectrumFrame> = spectrumFlow.asSharedFlow()

    var started = false
        private set

    var spectrumEnabled = false
        private set

    val attenuationPercents = mutableListOf<Float>()

    override fun start() {
        started = true
    }

    override fun stop() {
        started = false
    }

    override fun setNoiseAttenuationPercent(percent: Float) {
        attenuationPercents += percent
    }

    override fun setSpectrumEnabled(enabled: Boolean) {
        spectrumEnabled = enabled
    }

    fun emitReading(reading: PitchReading?) {
        readingsFlow.tryEmit(reading)
    }

    fun emitError(throwable: Throwable) {
        errorsFlow.tryEmit(throwable)
    }

    fun emitSpectrum(frame: SpectrumFrame) {
        spectrumFlow.tryEmit(frame)
    }
}

private class FakeAudioFocusController : AudioFocusController {

    var requestResult = true
    var requestCount = 0
        private set
    var abandonCount = 0
        private set

    private var onChange: ((AudioFocusChange) -> Unit)? = null

    override fun requestFocus(onChange: (AudioFocusChange) -> Unit): Boolean {
        requestCount++
        this.onChange = onChange
        return requestResult
    }

    override fun abandonFocus() {
        abandonCount++
        onChange = null
    }

    fun deliver(change: AudioFocusChange) {
        onChange?.invoke(change)
    }
}

private class FakeSpectralProfiler : SpectralProfiler {

    override val goodSampleMinConfidence = 0.9f

    private val profilesFlow = MutableStateFlow<List<SpectralProfile>>(emptyList())

    override val collectedProfiles: StateFlow<List<SpectralProfile>> =
        profilesFlow.asStateFlow()

    override fun record(
        samples: FloatArray,
        sampleRateHz: Int,
        frequencyHz: Double,
        confidence: Float
    ) = Unit

    override fun findProfile(frequencyHz: Double): SpectralProfile? = null

    var resetCount = 0
        private set

    override fun reset() {
        resetCount++
        profilesFlow.value = emptyList()
    }

    fun emitProfiles(profiles: List<SpectralProfile>) {
        profilesFlow.value = profiles
    }
}

private class FakeSettingsRepository(
    initialReferenceA4Hz: Double = 440.0
) : SettingsRepository {

    private val referenceFlow = MutableStateFlow(initialReferenceA4Hz)
    private val viewModeFlow = MutableStateFlow(TunerViewMode.NEEDLE)
    private val keepScreenOnFlow = MutableStateFlow(false)
    private val noiseAttenuationFlow = MutableStateFlow(NoiseAttenuation.DEFAULT_PERCENT)
    private val terminalFontColorFlow = MutableStateFlow(TerminalStyle.DEFAULT_FONT_COLOR_ARGB)

    override val referenceA4Hz: Flow<Double> = referenceFlow.asStateFlow()
    override val viewMode: Flow<TunerViewMode> = viewModeFlow.asStateFlow()
    override val keepScreenOn: Flow<Boolean> = keepScreenOnFlow.asStateFlow()
    override val noiseAttenuationPercent: Flow<Float> = noiseAttenuationFlow.asStateFlow()
    override val terminalFontColor: Flow<Int> = terminalFontColorFlow.asStateFlow()
    val savedValues = mutableListOf<Double>()
    val savedViewModes = mutableListOf<TunerViewMode>()
    val savedKeepScreenOn = mutableListOf<Boolean>()
    val savedNoiseAttenuation = mutableListOf<Float>()
    val savedTerminalFontColors = mutableListOf<Int>()

    override suspend fun setReferenceA4Hz(referenceA4Hz: Double) {
        savedValues += referenceA4Hz
        referenceFlow.value = referenceA4Hz
    }

    override suspend fun setViewMode(viewMode: TunerViewMode) {
        savedViewModes += viewMode
        viewModeFlow.value = viewMode
    }

    override suspend fun setKeepScreenOn(enabled: Boolean) {
        savedKeepScreenOn += enabled
        keepScreenOnFlow.value = enabled
    }

    override suspend fun setNoiseAttenuationPercent(percent: Float) {
        savedNoiseAttenuation += percent
        noiseAttenuationFlow.value = percent
    }

    override suspend fun setTerminalFontColor(colorArgb: Int) {
        savedTerminalFontColors += colorArgb
        terminalFontColorFlow.value = colorArgb
    }

    fun setInitialReference(referenceA4Hz: Double) {
        referenceFlow.value = referenceA4Hz
    }

    fun setInitialViewMode(viewMode: TunerViewMode) {
        viewModeFlow.value = viewMode
    }

    fun setInitialKeepScreenOn(enabled: Boolean) {
        keepScreenOnFlow.value = enabled
    }

    fun setInitialNoiseAttenuation(percent: Float) {
        noiseAttenuationFlow.value = percent
    }

    fun setInitialTerminalFontColor(colorArgb: Int) {
        terminalFontColorFlow.value = colorArgb
    }
}
