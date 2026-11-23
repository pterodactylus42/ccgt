package com.example.vibetuner.domain.model

data class TuningTarget(
    val referenceA4Hz: Double = DEFAULT_REFERENCE_A4_HZ
) {
    init {
        require(
            referenceA4Hz.isFinite() &&
                referenceA4Hz >= MIN_REFERENCE_A4_HZ &&
                referenceA4Hz <= MAX_REFERENCE_A4_HZ
        ) {
            "referenceA4Hz must be between $MIN_REFERENCE_A4_HZ and $MAX_REFERENCE_A4_HZ"
        }
    }

    companion object {
        const val DEFAULT_REFERENCE_A4_HZ = 440.0
        const val MIN_REFERENCE_A4_HZ = 415.0
        const val MAX_REFERENCE_A4_HZ = 466.0
    }
}
