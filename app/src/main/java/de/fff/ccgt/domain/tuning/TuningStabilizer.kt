package de.fff.ccgt.domain.tuning

import de.fff.ccgt.domain.model.Note
import de.fff.ccgt.domain.model.PitchReading
import de.fff.ccgt.domain.model.TuningState
import de.fff.ccgt.domain.model.TuningStatus
import de.fff.ccgt.domain.model.TuningTarget
import kotlin.math.abs

class TuningStabilizer(
    private val evaluator: TuningEvaluator = TuningEvaluator(),
    private val lowConfidenceThreshold: Float = DEFAULT_LOW_CONFIDENCE_THRESHOLD,
    private val holdDurationNanos: Long = DEFAULT_HOLD_DURATION_NANOS,
    private val noteSwitchConfirmations: Int = DEFAULT_NOTE_SWITCH_CONFIRMATIONS,
    private val noteSwitchThresholdCents: Double = DEFAULT_NOTE_SWITCH_THRESHOLD_CENTS,
    private val inTuneExitCents: Double =
        evaluator.inTuneToleranceCents + DEFAULT_IN_TUNE_HYSTERESIS_CENTS
) {

    init {
        require(lowConfidenceThreshold.isFinite() && lowConfidenceThreshold in 0f..1f) {
            "lowConfidenceThreshold must be within 0..1"
        }
        require(holdDurationNanos >= 0L) { "holdDurationNanos must not be negative" }
        require(noteSwitchConfirmations >= 1) {
            "noteSwitchConfirmations must be at least 1"
        }
        require(noteSwitchThresholdCents.isFinite() && noteSwitchThresholdCents > 0.0) {
            "noteSwitchThresholdCents must be positive and finite"
        }
        require(inTuneExitCents.isFinite() && inTuneExitCents >= evaluator.inTuneToleranceCents) {
            "inTuneExitCents must be at least ${evaluator.inTuneToleranceCents}"
        }
    }

    private var heldNote: Note? = null
    private var pendingNote: Note? = null
    private var pendingNoteCount = 0
    private var previousStatus: TuningStatus? = null
    private var lastStableTuning: TuningState? = null
    private var lastAcceptedTimestampNanos: Long? = null

    fun stabilize(
        reading: PitchReading?,
        target: TuningTarget,
        timestampNanos: Long
    ): TuningState? {
        if (reading == null || !reading.frequencyHz.isFinite() || reading.frequencyHz <= 0.0) {
            reset()
            return null
        }

        val confidence = sanitizeConfidence(reading.confidence)
        if (confidence < lowConfidenceThreshold) {
            return holdLastStable(confidence, timestampNanos)
        }

        val raw = evaluator.evaluate(reading, target)
        val selectedNote = selectNote(raw.note, reading.frequencyHz, target)
        if (heldNote != null && heldNote != selectedNote) {
            previousStatus = null
        }
        heldNote = selectedNote

        val cents = CentCalculator.centsFromTarget(
            actualFrequencyHz = reading.frequencyHz,
            note = selectedNote,
            referenceA4Hz = target.referenceA4Hz
        )
        val status = statusFor(cents, previousStatus)
        previousStatus = status
        lastAcceptedTimestampNanos = timestampNanos
        return TuningState(
            note = selectedNote,
            cents = cents,
            status = status,
            confidence = confidence,
            isHeld = false
        ).also { lastStableTuning = it }
    }

    fun reset() {
        heldNote = null
        pendingNote = null
        pendingNoteCount = 0
        previousStatus = null
        lastStableTuning = null
        lastAcceptedTimestampNanos = null
    }

    private fun holdLastStable(confidence: Float, timestampNanos: Long): TuningState? {
        val stable = lastStableTuning ?: return null
        val lastAccepted = lastAcceptedTimestampNanos ?: return null
        if (timestampNanos < lastAccepted ||
            timestampNanos - lastAccepted > holdDurationNanos
        ) {
            reset()
            return null
        }
        return stable.copy(confidence = confidence, isHeld = true)
    }

    private fun selectNote(
        nearest: Note,
        frequencyHz: Double,
        target: TuningTarget
    ): Note {
        val held = heldNote ?: run {
            clearPendingNote()
            return nearest
        }
        if (nearest == held) {
            clearPendingNote()
            return held
        }

        val centsFromHeld = CentCalculator.centsFromTarget(
            actualFrequencyHz = frequencyHz,
            note = held,
            referenceA4Hz = target.referenceA4Hz
        )
        if (abs(centsFromHeld) >= noteSwitchThresholdCents) {
            clearPendingNote()
            return nearest
        }

        if (pendingNote == nearest) {
            pendingNoteCount++
        } else {
            pendingNote = nearest
            pendingNoteCount = 1
        }
        return if (pendingNoteCount >= noteSwitchConfirmations) {
            clearPendingNote()
            nearest
        } else {
            held
        }
    }

    private fun statusFor(cents: Double, previous: TuningStatus?): TuningStatus {
        val enter = evaluator.inTuneToleranceCents
        val exit = maxOf(inTuneExitCents, enter)
        return when {
            previous == TuningStatus.IN_TUNE && abs(cents) <= exit ->
                TuningStatus.IN_TUNE
            abs(cents) <= enter -> TuningStatus.IN_TUNE
            cents < 0.0 -> TuningStatus.FLAT
            else -> TuningStatus.SHARP
        }
    }

    private fun clearPendingNote() {
        pendingNote = null
        pendingNoteCount = 0
    }

    private fun sanitizeConfidence(confidence: Float): Float =
        if (confidence.isFinite()) confidence.coerceIn(0f, 1f) else 0f

    companion object {
        const val DEFAULT_LOW_CONFIDENCE_THRESHOLD = 0.8f
        const val DEFAULT_HOLD_DURATION_NANOS = 400_000_000L
        const val DEFAULT_NOTE_SWITCH_CONFIRMATIONS = 2
        const val DEFAULT_NOTE_SWITCH_THRESHOLD_CENTS = 60.0
        const val DEFAULT_IN_TUNE_HYSTERESIS_CENTS = 3.0
    }
}
