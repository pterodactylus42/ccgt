package com.example.vibetuner.audio

import kotlin.math.PI
import kotlin.math.log2
import kotlin.math.sin

internal object TestSignals {

    fun sine(
        frequencyHz: Double,
        sampleCount: Int,
        sampleRateHz: Int = 44_100,
        amplitude: Float = 0.5f,
        harmonics: List<Pair<Double, Float>> = emptyList()
    ): FloatArray = FloatArray(sampleCount) { index ->
        val time = index.toDouble() / sampleRateHz
        var value = amplitude * sin(2.0 * PI * frequencyHz * time)
        for ((multiplier, harmonicAmplitude) in harmonics) {
            value += amplitude * harmonicAmplitude * sin(2.0 * PI * frequencyHz * multiplier * time)
        }
        value.toFloat()
    }

    fun silence(sampleCount: Int): FloatArray = FloatArray(sampleCount)

    fun centsBetween(frequencyHz: Double, referenceHz: Double): Double =
        1200.0 * log2(frequencyHz / referenceHz)
}
