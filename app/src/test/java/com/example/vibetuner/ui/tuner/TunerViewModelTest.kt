package com.example.vibetuner.ui.tuner

import com.example.vibetuner.audio.AudioFocusChange
import com.example.vibetuner.audio.AudioFocusController
import com.example.vibetuner.audio.PitchSource
import com.example.vibetuner.data.settings.SettingsRepository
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

    private fun TestScope.createViewModel(): TunerViewModel {
        val viewModel = TunerViewModel(
            pitchSource = pitchSource,
            audioFocusController = focusController,
            settingsRepository = settingsRepository,
            tuningEvaluator = TuningEvaluator()
        )
        advanceUntilIdle()
        return viewModel
    }
}

private class FakePitchSource : PitchSource {

    private val readingsFlow = MutableSharedFlow<PitchReading?>(extraBufferCapacity = 16)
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

private class FakeSettingsRepository(
    initialReferenceA4Hz: Double = 440.0
) : SettingsRepository {

    private val referenceFlow = MutableStateFlow(initialReferenceA4Hz)

    override val referenceA4Hz: Flow<Double> = referenceFlow.asStateFlow()
    val savedValues = mutableListOf<Double>()

    override suspend fun setReferenceA4Hz(referenceA4Hz: Double) {
        savedValues += referenceA4Hz
        referenceFlow.value = referenceA4Hz
    }

    fun setInitialReference(referenceA4Hz: Double) {
        referenceFlow.value = referenceA4Hz
    }
}
