package de.fff.ccgt.di

import android.content.Context
import android.media.AudioManager
import com.rikorose.deepfilternet.NativeDeepFilterNet
import de.fff.ccgt.audio.AndroidAudioFocusController
import de.fff.ccgt.audio.AudioCaptureProfile
import de.fff.ccgt.audio.AudioEngine
import de.fff.ccgt.audio.AudioFocusController
import de.fff.ccgt.audio.AudioRecordSource
import de.fff.ccgt.audio.PitchSource
import de.fff.ccgt.audio.noise.DeepFilterNetNoiseFilter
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
        val deviceProfile = AudioCaptureProfile.fromDeviceValues(
            nativeSampleRateHz = audioManager
                ?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
                ?.toIntOrNull(),
            nativeFramesPerBuffer = audioManager
                ?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)
                ?.toIntOrNull()
        )
        val captureProfile = deviceProfile.copy(
            sampleRatesHz = listOf(DeepFilterNetNoiseFilter.SAMPLE_RATE_HZ) +
                deviceProfile.sampleRatesHz.filterNot {
                    it == DeepFilterNetNoiseFilter.SAMPLE_RATE_HZ
                }
        )
        AudioEngine(
            audioSourceFactory = { AudioRecordSource(profile = captureProfile) },
            spectralProfiler = spectralProfiler,
            noiseFilterFactory = { sampleRateHz ->
                if (sampleRateHz == DeepFilterNetNoiseFilter.SAMPLE_RATE_HZ) {
                    DeepFilterNetNoiseFilter(
                        engine = NativeDeepFilterNet(
                            appContext,
                            DeepFilterNetNoiseFilter.DEFAULT_ATTENUATION_LIMIT_PERCENT
                        ),
                        sampleRateHz = sampleRateHz
                    )
                } else {
                    null
                }
            }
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
