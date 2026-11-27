package com.example.vibetuner.audio.confidence

class ConfidenceRouter(
    private val lowThreshold: Float = DEFAULT_LOW_THRESHOLD,
    private val highThreshold: Float = DEFAULT_HIGH_THRESHOLD,
    private val initialState: ConfidenceClass = ConfidenceClass.LOW
) {

    init {
        require(lowThreshold.isFinite() && lowThreshold in 0f..1f) {
            "lowThreshold must be within 0..1"
        }
        require(highThreshold.isFinite() && highThreshold in 0f..1f) {
            "highThreshold must be within 0..1"
        }
        require(lowThreshold < highThreshold) {
            "lowThreshold must be smaller than highThreshold"
        }
    }

    private var state = initialState

    val currentState: ConfidenceClass
        get() = state

    fun classify(confidence: Float): ConfidenceClass {
        val safeConfidence = if (confidence.isFinite()) {
            confidence.coerceIn(0f, 1f)
        } else {
            0f
        }
        return when {
            safeConfidence >= highThreshold -> {
                state = ConfidenceClass.HIGH
                ConfidenceClass.HIGH
            }

            safeConfidence <= lowThreshold -> {
                state = ConfidenceClass.LOW
                ConfidenceClass.LOW
            }

            else -> ConfidenceClass.UNCERTAIN
        }
    }

    fun reset() {
        state = initialState
    }

    companion object {
        const val DEFAULT_LOW_THRESHOLD = 0.55f
        const val DEFAULT_HIGH_THRESHOLD = 0.85f
    }
}
