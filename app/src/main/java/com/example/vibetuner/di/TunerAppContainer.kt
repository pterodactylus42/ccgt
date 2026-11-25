package com.example.vibetuner.di

import android.content.Context
import android.media.AudioManager
import com.example.vibetuner.audio.AndroidAudioFocusController
import com.example.vibetuner.audio.AudioCaptureProfile
import com.example.vibetuner.audio.AudioEngine
import com.example.vibetuner.audio.AudioFocusController
import com.example.vibetuner.audio.AudioRecordSource
import com.example.vibetuner.audio.PitchSource
import com.example.vibetuner.audio.spectral.InMemorySpectralProfileStore
import com.example.vibetuner.audio.spectral.SpectralProfiler
import com.example.vibetuner.data.settings.DataStoreSettingsRepository
import com.example.vibetuner.data.settings.SettingsRepository
import com.example.vibetuner.domain.tuning.TuningEvaluator

class TunerAppContainer(context: Context) {

    private val appContext = context.applicationContext

    val spectralProfiler: SpectralProfiler by lazy {
        InMemorySpectralProfileStore()
    }

    val pitchSource: PitchSource by lazy {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val captureProfile = AudioCaptureProfile.fromDeviceValues(
            nativeSampleRateHz = audioManager
                ?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
                ?.toIntOrNull(),
            nativeFramesPerBuffer = audioManager
                ?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)
                ?.toIntOrNull()
        )
        AudioEngine(
            audioSourceFactory = { AudioRecordSource(profile = captureProfile) },
            spectralProfiler = spectralProfiler
        )
    }

    val audioFocusController: AudioFocusController by lazy {
        AndroidAudioFocusController(appContext)
    }

    val settingsRepository: SettingsRepository by lazy {
        DataStoreSettingsRepository(appContext)
    }

    val tuningEvaluator: TuningEvaluator by lazy {
        TuningEvaluator()
    }
}
