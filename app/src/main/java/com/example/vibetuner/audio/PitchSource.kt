package com.example.vibetuner.audio

import com.example.vibetuner.domain.model.PitchReading
import kotlinx.coroutines.flow.Flow

interface PitchSource {
    val readings: Flow<PitchReading?>
    val errors: Flow<Throwable>

    fun start()

    fun stop()
}
