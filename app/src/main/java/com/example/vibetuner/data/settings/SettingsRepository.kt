package com.example.vibetuner.data.settings

import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val referenceA4Hz: Flow<Double>
    val viewMode: Flow<TunerViewMode>
    val keepScreenOn: Flow<Boolean>

    suspend fun setReferenceA4Hz(referenceA4Hz: Double)

    suspend fun setViewMode(viewMode: TunerViewMode)

    suspend fun setKeepScreenOn(enabled: Boolean)
}
