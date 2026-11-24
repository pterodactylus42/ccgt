package com.example.vibetuner.audio

data class AudioCaptureProfile(
    val sampleRatesHz: List<Int>,
    val preferredBufferFrames: Int?
) {
    init {
        require(sampleRatesHz.isNotEmpty()) { "At least one sample rate is required" }
        require(sampleRatesHz.all { sampleRateHz -> sampleRateHz > 0 }) {
            "Sample rates must be positive"
        }
        require(preferredBufferFrames == null || preferredBufferFrames > 0) {
            "preferredBufferFrames must be positive"
        }
    }

    companion object {
        val DEFAULT_SAMPLE_RATES = listOf(48_000, 44_100)

        fun fromDeviceValues(
            nativeSampleRateHz: Int?,
            nativeFramesPerBuffer: Int?
        ): AudioCaptureProfile {
            val sampleRates = LinkedHashSet<Int>()
            if (nativeSampleRateHz != null && nativeSampleRateHz > 0) {
                sampleRates += nativeSampleRateHz
            }
            sampleRates.addAll(DEFAULT_SAMPLE_RATES)

            return AudioCaptureProfile(
                sampleRatesHz = sampleRates.toList(),
                preferredBufferFrames = nativeFramesPerBuffer?.takeIf { frames -> frames > 0 }
            )
        }
    }
}
