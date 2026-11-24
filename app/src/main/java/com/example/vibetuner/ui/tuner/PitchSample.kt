package com.example.vibetuner.ui.tuner

data class PitchSample(
    val timestampNanos: Long,
    val frequencyHz: Double,
    val cents: Double,
    val confidence: Float
)
