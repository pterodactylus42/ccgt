package de.fff.ccgt.di

import android.content.Context
import android.media.AudioManager
import de.fff.ccgt.audio.AndroidAudioFocusController
import de.fff.ccgt.audio.AudioCaptureProfile
import de.fff.ccgt.audio.AudioEngine
import de.fff.ccgt.audio.AudioFocusController
import de.fff.ccgt.audio.AudioRecordSource
import de.fff.ccgt.audio.PitchSource
import de.fff.ccgt.audio.spectral.InMemorySpectralProfileStore
import de.fff.ccgt.audio.spectral.SpectralProfiler
import de.fff.ccgt.settings.DataStoreSettingsRepository
import de.fff.ccgt.settings.SettingsRepository
import de.fff.ccgt.domain.tuning.TuningEvaluator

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
