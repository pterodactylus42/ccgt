package com.example.vibetuner.audio

import com.example.vibetuner.domain.model.PitchReading

fun interface PitchDetector {
    fun detect(samples: FloatArray, sampleRateHz: Int): PitchReading?
}
