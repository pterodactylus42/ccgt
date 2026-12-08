package de.fff.ccgt.audio

import de.fff.ccgt.domain.model.PitchReading
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

interface PitchSource {
    val readings: Flow<PitchReading?>
    val errors: Flow<Throwable>
    val spectrumFrames: Flow<SpectrumFrame>
        get() = emptyFlow()

    fun start()

    fun stop()

    fun setNoiseAttenuationPercent(percent: Float) {}

    fun setSpectrumEnabled(enabled: Boolean) {}
}
