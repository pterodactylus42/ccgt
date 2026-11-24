package com.example.vibetuner.data.settings

import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val referenceA4Hz: Flow<Double>
    val viewMode: Flow<TunerViewMode>

    suspend fun setReferenceA4Hz(referenceA4Hz: Double)

    suspend fun setViewMode(viewMode: TunerViewMode)
}
