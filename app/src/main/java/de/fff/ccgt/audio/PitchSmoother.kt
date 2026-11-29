package de.fff.ccgt.audio

import de.fff.ccgt.domain.model.PitchReading
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

class PitchSmoother(
    private val historySize: Int = DEFAULT_HISTORY_SIZE,
    private val outlierMadFactor: Float = DEFAULT_OUTLIER_MAD_FACTOR,
    private val minOutlierCents: Double = DEFAULT_MIN_OUTLIER_CENTS,
    private val largeChangeCents: Double = DEFAULT_LARGE_CHANGE_CENTS,
    private val fastSwitchConfidence: Float = DEFAULT_FAST_SWITCH_CONFIDENCE,
    private val baseAlpha: Float = DEFAULT_BASE_ALPHA,
    private val maxAlpha: Float = DEFAULT_MAX_ALPHA,
    private val confidenceAlpha: Float = DEFAULT_CONFIDENCE_ALPHA,
    private val holdDurationNanos: Long = DEFAULT_HOLD_DURATION_NANOS
) {

    init {
        require(historySize > 0) { "historySize must be positive" }
        require(outlierMadFactor.isFinite() && outlierMadFactor > 0f) {
            "outlierMadFactor must be positive and finite"
        }
        require(minOutlierCents.isFinite() && minOutlierCents >= 0.0) {
            "minOutlierCents must be finite and non-negative"
        }
        require(largeChangeCents.isFinite() && largeChangeCents > 0.0) {
            "largeChangeCents must be positive and finite"
        }
        require(fastSwitchConfidence.isFinite() && fastSwitchConfidence in 0f..1f) {
            "fastSwitchConfidence must be within 0..1"
        }
        require(baseAlpha.isFinite() && baseAlpha in 0f..1f) {
            "baseAlpha must be within 0..1"
        }
        require(maxAlpha.isFinite() && maxAlpha in baseAlpha..1f) {
            "maxAlpha must be within baseAlpha..1"
        }
        require(confidenceAlpha.isFinite() && confidenceAlpha in 0f..1f) {
            "confidenceAlpha must be within 0..1"
        }
        require(holdDurationNanos >= 0L) { "holdDurationNanos must not be negative" }
    }

    private data class Sample(
        val logFrequency: Double,
        val confidence: Float
    )

    private val history = ArrayDeque<Sample>(historySize)
    private var smoothedLogFrequency: Double? = null
    private var smoothedConfidence = 0f
    private var lastStableReading: PitchReading? = null
    private var lastAcceptedTimestampNanos: Long? = null
    private var pendingOutlierLogFrequency: Double? = null
    private var pendingOutlierCount = 0

    fun smooth(reading: PitchReading?, timestampNanos: Long = System.nanoTime()): PitchReading? {
        if (reading == null || !isUsable(reading)) {
            return handleMissing(timestampNanos)
        }
        if (historySize == 1) {
            resetState()
            return acceptAsNewStable(reading, timestampNanos)
        }

        val lastAccepted = lastAcceptedTimestampNanos
        if (lastAccepted != null &&
            (timestampNanos < lastAccepted || timestampNanos - lastAccepted > holdDurationNanos)
        ) {
            resetState()
        }

        val logFrequency = ln(reading.frequencyHz)
        val confidence = sanitizeConfidence(reading.confidence)
        if (history.isEmpty()) {
            return acceptAsNewStable(reading, timestampNanos)
        }

        val medianLog = medianLogFrequency()
        val deviationCents = (logFrequency - medianLog) * CENTS_PER_LOG
        if (abs(deviationCents) >= largeChangeCents && confidence >= fastSwitchConfidence) {
            return acceptAsNewStable(reading, timestampNanos)
        }

        if (history.size >= MIN_HISTORY_FOR_OUTLIER) {
            val madCents = medianAbsoluteDeviationCents(medianLog)
            val thresholdCents = maxOf(minOutlierCents, outlierMadFactor * madCents)
            if (abs(deviationCents) > thresholdCents) {
                if (confirmOutlier(logFrequency)) {
                    return acceptAsNewStable(reading, timestampNanos)
                }
                return currentStableReading()
            }
        }

        clearPendingOutlier()
        addToHistory(logFrequency, confidence)
        return applySmoothing(reading, timestampNanos)
    }

    fun reset() {
        resetState()
    }

    private fun handleMissing(timestampNanos: Long): PitchReading? {
        if (historySize == 1) {
            resetState()
            return null
        }
        val stable = lastStableReading ?: return null
        val lastAccepted = lastAcceptedTimestampNanos ?: return null
        if (timestampNanos >= lastAccepted &&
            timestampNanos - lastAccepted <= holdDurationNanos
        ) {
            return stable
        }
        resetState()
        return null
    }

    private fun acceptAsNewStable(reading: PitchReading, timestampNanos: Long): PitchReading {
        val confidence = sanitizeConfidence(reading.confidence)
        val logFrequency = ln(reading.frequencyHz)
        history.clear()
        history.addLast(Sample(logFrequency, confidence))
        smoothedLogFrequency = logFrequency
        smoothedConfidence = confidence
        lastAcceptedTimestampNanos = timestampNanos
        clearPendingOutlier()
        return PitchReading(
            frequencyHz = reading.frequencyHz,
            confidence = confidence,
            isRepaired = reading.isRepaired
        ).also { lastStableReading = it }
    }

    private fun applySmoothing(reading: PitchReading, timestampNanos: Long): PitchReading {
        val targetLog = weightedTargetLogFrequency()
        val currentLog = smoothedLogFrequency ?: targetLog
        val changeCents = abs(targetLog - currentLog) * CENTS_PER_LOG
        val normalizedChange = (changeCents / largeChangeCents).coerceIn(0.0, 1.0)
        val confidence = sanitizeConfidence(reading.confidence)
        val alpha = (
            (baseAlpha + (maxAlpha - baseAlpha) * normalizedChange.toFloat()) *
                (0.5f + 0.5f * confidence)
            ).coerceIn(0f, 1f)

        val newLog = currentLog + alpha * (targetLog - currentLog)
        smoothedLogFrequency = newLog
        smoothedConfidence += confidenceAlpha * (confidence - smoothedConfidence)
        if (!smoothedConfidence.isFinite()) {
            smoothedConfidence = confidence
        }
        lastAcceptedTimestampNanos = timestampNanos
        return PitchReading(
            frequencyHz = exp(newLog),
            confidence = smoothedConfidence.coerceIn(0f, 1f),
            isRepaired = reading.isRepaired
        ).also { lastStableReading = it }
    }

    private fun weightedTargetLogFrequency(): Double {
        var weightSum = 0.0
        var weightedLogSum = 0.0
        history.forEachIndexed { index, sample ->
            val recencyWeight = (index + 1).toDouble()
            val confidenceWeight = sample.confidence.coerceAtLeast(MIN_WEIGHT_CONFIDENCE).toDouble()
            val weight = recencyWeight * confidenceWeight
            weightSum += weight
            weightedLogSum += sample.logFrequency * weight
        }
        return if (weightSum > 0.0) weightedLogSum / weightSum else 0.0
    }

    private fun addToHistory(logFrequency: Double, confidence: Float) {
        history.addLast(Sample(logFrequency, confidence))
        while (history.size > historySize) {
            history.removeFirst()
        }
    }

    private fun medianLogFrequency(): Double {
        val sorted = history.map { sample -> sample.logFrequency }.sorted()
        return median(sorted)
    }

    private fun medianAbsoluteDeviationCents(medianLog: Double): Double {
        val deviations = history
            .map { sample -> abs(sample.logFrequency - medianLog) }
            .sorted()
        return median(deviations) * CENTS_PER_LOG
    }

    private fun median(sorted: List<Double>): Double {
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[middle - 1] + sorted[middle]) / 2.0
        } else {
            sorted[middle]
        }
    }

    private fun confirmOutlier(logFrequency: Double): Boolean {
        val pending = pendingOutlierLogFrequency
        if (pending != null &&
            abs((logFrequency - pending) * CENTS_PER_LOG) <= PENDING_TOLERANCE_CENTS
        ) {
            pendingOutlierCount++
        } else {
            pendingOutlierLogFrequency = logFrequency
            pendingOutlierCount = 1
        }
        if (pendingOutlierCount >= OUTLIER_CONFIRMATIONS) {
            clearPendingOutlier()
            return true
        }
        return false
    }

    private fun currentStableReading(): PitchReading? {
        val stable = lastStableReading ?: return null
        val logFrequency = smoothedLogFrequency ?: return stable
        return PitchReading(
            frequencyHz = exp(logFrequency),
            confidence = smoothedConfidence.coerceIn(0f, 1f),
            isRepaired = stable.isRepaired
        )
    }

    private fun clearPendingOutlier() {
        pendingOutlierLogFrequency = null
        pendingOutlierCount = 0
    }

    private fun resetState() {
        history.clear()
        smoothedLogFrequency = null
        smoothedConfidence = 0f
        lastStableReading = null
        lastAcceptedTimestampNanos = null
        clearPendingOutlier()
    }

    private fun isUsable(reading: PitchReading): Boolean =
        reading.frequencyHz.isFinite() && reading.frequencyHz > 0.0

    private fun sanitizeConfidence(confidence: Float): Float =
        if (confidence.isFinite()) confidence.coerceIn(0f, 1f) else 0f

    companion object {
        const val DEFAULT_HISTORY_SIZE = 5
        const val DEFAULT_OUTLIER_MAD_FACTOR = 3.5f
        const val DEFAULT_MIN_OUTLIER_CENTS = 20.0
        const val DEFAULT_LARGE_CHANGE_CENTS = 60.0
        const val DEFAULT_FAST_SWITCH_CONFIDENCE = 0.9f
        const val DEFAULT_BASE_ALPHA = 0.2f
        const val DEFAULT_MAX_ALPHA = 0.65f
        const val DEFAULT_CONFIDENCE_ALPHA = 0.3f
        const val DEFAULT_HOLD_DURATION_NANOS = 300_000_000L
        private const val MIN_HISTORY_FOR_OUTLIER = 3
        private const val OUTLIER_CONFIRMATIONS = 2
        private const val PENDING_TOLERANCE_CENTS = 15.0
        private const val MIN_WEIGHT_CONFIDENCE = 0.05f
        private val CENTS_PER_LOG = 1200.0 / ln(2.0)
    }
}
