package de.fff.ccgt.audio

import de.fff.ccgt.domain.model.PitchReading
import kotlinx.coroutines.flow.Flow

interface PitchSource {
    val readings: Flow<PitchReading?>
    val errors: Flow<Throwable>

    fun start()

    fun stop()

    fun setNoiseAttenuationPercent(percent: Float) {}
}
