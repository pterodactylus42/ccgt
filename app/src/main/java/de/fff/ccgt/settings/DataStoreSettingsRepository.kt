package de.fff.ccgt.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.fff.ccgt.domain.model.NoiseAttenuation
import de.fff.ccgt.domain.model.TuningTarget
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tuner_settings"
)

class DataStoreSettingsRepository(context: Context) : SettingsRepository {

    private val dataStore = context.applicationContext.settingsDataStore
    private val preferences = dataStore.data
        .catch { throwable ->
            if (throwable is IOException) {
                emit(emptyPreferences())
            } else {
                throw throwable
            }
        }

    override val referenceA4Hz: Flow<Double> = preferences
        .map { preferences ->
            val storedReference = preferences[REFERENCE_A4_HZ]
                ?: return@map TuningTarget.DEFAULT_REFERENCE_A4_HZ
            runCatching { TuningTarget(storedReference).referenceA4Hz }
                .getOrDefault(TuningTarget.DEFAULT_REFERENCE_A4_HZ)
        }

    override val viewMode: Flow<TunerViewMode> = preferences
        .map { preferences ->
            val storedView = preferences[VIEW_MODE] ?: return@map TunerViewMode.NEEDLE
            runCatching { TunerViewMode.valueOf(storedView) }
                .getOrDefault(TunerViewMode.NEEDLE)
        }

    override val keepScreenOn: Flow<Boolean> = preferences
        .map { preferences ->
            preferences[KEEP_SCREEN_ON] ?: false
        }

    override val noiseAttenuationPercent: Flow<Float> = preferences
        .map { preferences ->
            NoiseAttenuation.sanitize(
                preferences[NOISE_ATTENUATION_PERCENT]
                    ?: preferences[LEGACY_NOISE_ATTENUATION_KEY]
                    ?: NoiseAttenuation.DEFAULT_PERCENT
            )
        }

    override val terminalFontColor: Flow<Int> = preferences
        .map { preferences ->
            TerminalStyle.normalizeFontColor(
                preferences[TERMINAL_FONT_COLOR] ?: TerminalStyle.DEFAULT_FONT_COLOR_ARGB
            )
        }

    override suspend fun setReferenceA4Hz(referenceA4Hz: Double) {
        val validReference = TuningTarget(referenceA4Hz).referenceA4Hz
        dataStore.edit { preferences ->
            preferences[REFERENCE_A4_HZ] = validReference
        }
    }

    override suspend fun setViewMode(viewMode: TunerViewMode) {
        dataStore.edit { preferences ->
            preferences[VIEW_MODE] = viewMode.name
        }
    }

    override suspend fun setKeepScreenOn(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEEP_SCREEN_ON] = enabled
        }
    }

    override suspend fun setNoiseAttenuationPercent(percent: Float) {
        dataStore.edit { preferences ->
            preferences[NOISE_ATTENUATION_PERCENT] = NoiseAttenuation.sanitize(percent)
        }
    }

    override suspend fun setTerminalFontColor(colorArgb: Int) {
        dataStore.edit { preferences ->
            preferences[TERMINAL_FONT_COLOR] = TerminalStyle.normalizeFontColor(colorArgb)
        }
    }

    private companion object {
        val REFERENCE_A4_HZ = doublePreferencesKey("reference_a4_hz")
        val VIEW_MODE = stringPreferencesKey("tuner_view_mode")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val NOISE_ATTENUATION_PERCENT = floatPreferencesKey("noise_attenuation_percent")
        val LEGACY_NOISE_ATTENUATION_KEY = floatPreferencesKey("noise_attenuation_db")
        val TERMINAL_FONT_COLOR = intPreferencesKey("terminal_font_color")
    }
}
