package de.fff.ccgt.audio

import de.fff.ccgt.domain.model.PitchReading

fun interface PitchDetector {
    fun detect(samples: FloatArray, sampleRateHz: Int): PitchReading?
}
