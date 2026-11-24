package com.example.vibetuner.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.vibetuner.domain.model.TuningTarget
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

    private companion object {
        val REFERENCE_A4_HZ = doublePreferencesKey("reference_a4_hz")
        val VIEW_MODE = stringPreferencesKey("tuner_view_mode")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    }
}
