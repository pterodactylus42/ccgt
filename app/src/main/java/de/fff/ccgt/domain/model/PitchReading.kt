package de.fff.ccgt.domain.model

data class PitchReading(
    val frequencyHz: Double,
    val confidence: Float,
    val isRepaired: Boolean = false
)
