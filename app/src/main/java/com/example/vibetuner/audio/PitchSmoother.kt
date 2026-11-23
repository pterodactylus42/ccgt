package com.example.vibetuner.audio

import com.example.vibetuner.domain.model.PitchReading

class PitchSmoother(private val historySize: Int = DEFAULT_HISTORY_SIZE) {

    init {
        require(historySize > 0 && historySize % 2 == 1) {
            "historySize must be a positive odd number"
        }
    }

    private val history = ArrayDeque<Double>(historySize)

    fun smooth(reading: PitchReading): PitchReading {
        history.addLast(reading.frequencyHz)
        while (history.size > historySize) {
            history.removeFirst()
        }
        val sorted = history.sorted()
        val median = sorted[sorted.size / 2]
        return PitchReading(frequencyHz = median, confidence = reading.confidence)
    }

    fun reset() {
        history.clear()
    }

    companion object {
        const val DEFAULT_HISTORY_SIZE = 3
    }
}
