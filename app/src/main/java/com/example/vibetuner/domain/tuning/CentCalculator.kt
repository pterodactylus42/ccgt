package com.example.vibetuner.domain.tuning

import com.example.vibetuner.domain.model.Note
import kotlin.math.log2

object CentCalculator {

    fun centsBetween(actualFrequencyHz: Double, targetFrequencyHz: Double): Double {
        require(actualFrequencyHz.isFinite() && actualFrequencyHz > 0.0) {
            "actualFrequencyHz must be positive and finite"
        }
        require(targetFrequencyHz.isFinite() && targetFrequencyHz > 0.0) {
            "targetFrequencyHz must be positive and finite"
        }
        return 1200.0 * log2(actualFrequencyHz / targetFrequencyHz)
    }

    fun centsFromTarget(
        actualFrequencyHz: Double,
        note: Note,
        referenceA4Hz: Double
    ): Double = centsBetween(actualFrequencyHz, note.frequencyHz(referenceA4Hz))
}
