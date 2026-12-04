package de.fff.ccgt.settings

import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val referenceA4Hz: Flow<Double>
    val viewMode: Flow<TunerViewMode>
    val keepScreenOn: Flow<Boolean>
    val noiseAttenuationPercent: Flow<Float>
    val terminalFontColor: Flow<Int>

    suspend fun setReferenceA4Hz(referenceA4Hz: Double)

    suspend fun setViewMode(viewMode: TunerViewMode)

    suspend fun setKeepScreenOn(enabled: Boolean)

    suspend fun setNoiseAttenuationPercent(percent: Float)

    suspend fun setTerminalFontColor(colorArgb: Int)
}
