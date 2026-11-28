package de.fff.ccgt.ui.tuner

data class PitchSample(
    val timestampNanos: Long,
    val frequencyHz: Double,
    val cents: Double,
    val confidence: Float
)
