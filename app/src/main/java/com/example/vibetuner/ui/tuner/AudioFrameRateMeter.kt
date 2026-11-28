package com.example.vibetuner.ui.tuner

internal class AudioFrameRateMeter(
    private val windowNanos: Long = DEFAULT_WINDOW_NANOS,
    private val minimumSamples: Int = DEFAULT_MINIMUM_SAMPLES
) {

    init {
        require(windowNanos > 0L) { "windowNanos must be positive" }
        require(minimumSamples >= 2) { "minimumSamples must be at least 2" }
    }

    private val timestamps = ArrayDeque<Long>()

    fun record(timestampNanos: Long): Float? {
        if (timestamps.isNotEmpty() && timestampNanos <= timestamps.last()) {
            timestamps.clear()
        }
        timestamps.addLast(timestampNanos)
        while (timestamps.size > minimumSamples && timestampNanos - timestamps.first() > windowNanos) {
            timestamps.removeFirst()
        }
        if (timestamps.size < minimumSamples) return null

        val spanNanos = (timestamps.last() - timestamps.first()).toDouble()
        if (spanNanos <= 0.0) return null
        return ((timestamps.size - 1) * NANOS_PER_SECOND / spanNanos).toFloat()
    }

    fun reset() {
        timestamps.clear()
    }

    companion object {
        const val DEFAULT_WINDOW_NANOS = 1_000_000_000L
        const val DEFAULT_MINIMUM_SAMPLES = 3
        private const val NANOS_PER_SECOND = 1_000_000_000.0
    }
}
