package com.example.vibetuner.domain.tuning

import com.example.vibetuner.domain.model.Note
import com.example.vibetuner.domain.model.PitchReading
import com.example.vibetuner.domain.model.TuningState
import com.example.vibetuner.domain.model.TuningStatus
import com.example.vibetuner.domain.model.TuningTarget
import kotlin.math.abs

class TuningEvaluator(
    private val inTuneToleranceCents: Double = DEFAULT_IN_TUNE_TOLERANCE_CENTS
) {
    init {
        require(inTuneToleranceCents.isFinite() && inTuneToleranceCents >= 0.0) {
            "inTuneToleranceCents must be finite and non-negative"
        }
    }

    fun evaluate(
        reading: PitchReading,
        target: TuningTarget = TuningTarget()
    ): TuningState {
        val note = Note.nearestTo(reading.frequencyHz, target.referenceA4Hz)
        val cents = CentCalculator.centsFromTarget(
            actualFrequencyHz = reading.frequencyHz,
            note = note,
            referenceA4Hz = target.referenceA4Hz
        )
        val status = when {
            abs(cents) <= inTuneToleranceCents -> TuningStatus.IN_TUNE
            cents < 0.0 -> TuningStatus.FLAT
            else -> TuningStatus.SHARP
        }
        return TuningState(
            note = note,
            cents = cents,
            status = status,
            confidence = reading.confidence
        )
    }

    companion object {
        const val DEFAULT_IN_TUNE_TOLERANCE_CENTS = 5.0
    }
}
