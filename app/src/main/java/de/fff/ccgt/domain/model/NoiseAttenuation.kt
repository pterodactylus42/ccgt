package de.fff.ccgt.domain.model

import kotlin.math.roundToInt

object NoiseAttenuation {
    const val MIN_PERCENT = 5f
    const val MAX_PERCENT = 30f
    const val STEP_PERCENT = 5f
    const val DEFAULT_PERCENT = 10f

    fun sanitize(percent: Float): Float {
        if (percent.isNaN()) return DEFAULT_PERCENT
        val clamped = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)
        return (clamped / STEP_PERCENT).roundToInt() * STEP_PERCENT
    }
}
