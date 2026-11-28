package de.fff.ccgt.audio

import de.fff.ccgt.audio.AudioCaptureProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AudioCaptureProfileTest {

    @Test
    fun prefersNativeSampleRateAndKeepsFallbacks() {
        val profile = AudioCaptureProfile.fromDeviceValues(
            nativeSampleRateHz = 96_000,
            nativeFramesPerBuffer = 192
        )

        assertEquals(listOf(96_000, 48_000, 44_100), profile.sampleRatesHz)
        assertEquals(192, profile.preferredBufferFrames)
    }

    @Test
    fun fallsBackToDefaultSampleRatesWhenDeviceValuesAreMissing() {
        val profile = AudioCaptureProfile.fromDeviceValues(
            nativeSampleRateHz = null,
            nativeFramesPerBuffer = null
        )

        assertEquals(AudioCaptureProfile.DEFAULT_SAMPLE_RATES, profile.sampleRatesHz)
        assertNull(profile.preferredBufferFrames)
    }

    @Test
    fun ignoresInvalidDeviceValues() {
        val profile = AudioCaptureProfile.fromDeviceValues(
            nativeSampleRateHz = -1,
            nativeFramesPerBuffer = 0
        )

        assertEquals(AudioCaptureProfile.DEFAULT_SAMPLE_RATES, profile.sampleRatesHz)
        assertNull(profile.preferredBufferFrames)
    }

    @Test
    fun removesDuplicateSampleRates() {
        val profile = AudioCaptureProfile.fromDeviceValues(
            nativeSampleRateHz = 44_100,
            nativeFramesPerBuffer = null
        )

        assertEquals(listOf(44_100, 48_000), profile.sampleRatesHz)
    }

    @Test
    fun rejectsEmptySampleRates() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioCaptureProfile(sampleRatesHz = emptyList(), preferredBufferFrames = null)
        }
    }

    @Test
    fun rejectsNonPositivePreferredBufferFrames() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioCaptureProfile(sampleRatesHz = listOf(44_100), preferredBufferFrames = 0)
        }
    }
}
