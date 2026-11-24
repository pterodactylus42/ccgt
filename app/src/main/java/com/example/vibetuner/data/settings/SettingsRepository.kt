package com.example.vibetuner.data.settings

import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val referenceA4Hz: Flow<Double>

    suspend fun setReferenceA4Hz(referenceA4Hz: Double)
}
