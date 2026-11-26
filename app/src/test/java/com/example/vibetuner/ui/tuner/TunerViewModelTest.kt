package com.example.vibetuner.ui.tuner

import com.example.vibetuner.audio.AudioFocusChange
import com.example.vibetuner.audio.AudioFocusController
import com.example.vibetuner.audio.PitchSource
import com.example.vibetuner.audio.spectral.SpectralProfile
import com.example.vibetuner.audio.spectral.SpectralProfiler
import com.example.vibetuner.data.settings.SettingsRepository
import com.example.vibetuner.data.settings.TunerViewMode
import com.example.vibetuner.domain.model.Note
import com.example.vibetuner.domain.model.NoteName
import com.example.vibetuner.domain.model.PitchReading
import com.example.vibetuner.domain.model.TuningStatus
import com.example.vibetuner.domain.tuning.TuningEvaluator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    override val readings: Flow<PitchReading?> = readingsFlow.asSharedFlow()
    override val errors: Flow<Throwable> = errorsFlow.asSharedFlow()

    var started = false
        private set

    override fun start() {
        started = true
    }

    override fun stop() {
        started = false
    }

    fun emitReading(reading: PitchReading?) {
        readingsFlow.tryEmit(reading)
    }

    fun emitError(throwable: Throwable) {
        errorsFlow.tryEmit(throwable)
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

    override val referenceA4Hz: Flow<Double> = referenceFlow.asStateFlow()
    override val viewMode: Flow<TunerViewMode> = viewModeFlow.asStateFlow()
    override val keepScreenOn: Flow<Boolean> = keepScreenOnFlow.asStateFlow()
    val savedValues = mutableListOf<Double>()
    val savedViewModes = mutableListOf<TunerViewMode>()
    val savedKeepScreenOn = mutableListOf<Boolean>()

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

    fun setInitialReference(referenceA4Hz: Double) {
        referenceFlow.value = referenceA4Hz
    }

    fun setInitialViewMode(viewMode: TunerViewMode) {
        viewModeFlow.value = viewMode
    }

    fun setInitialKeepScreenOn(enabled: Boolean) {
        keepScreenOnFlow.value = enabled
    }
}
