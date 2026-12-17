package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.stillbellDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "stillbell_local_prefs"
)

data class SavedDndState(
    val dndAppliedByApp: Boolean = false,
    val previousFilter: Int = -1
)

class LocalPrefsStore(context: Context) {
    private val dataStore = context.applicationContext.stillbellDataStore

    val nextChimeEpochMillis: Flow<Long> = dataStore.data.map { prefs ->
        prefs[KEY_NEXT_CHIME_MILLIS] ?: 0L
    }

    val chimeConfigFlow: Flow<ChimeScheduleConfig> = dataStore.data.map { prefs ->
        ChimeScheduleConfig(
            enabled = prefs[KEY_CHIME_ENABLED] ?: false,
            minIntervalMinutes = prefs[KEY_CHIME_MIN_MIN] ?: 20,
            maxIntervalMinutes = prefs[KEY_CHIME_MAX_MIN] ?: 60,
            startHour = prefs[KEY_CHIME_START_HOUR] ?: 8,
            endHour = prefs[KEY_CHIME_END_HOUR] ?: 20,
            silentVibration = prefs[KEY_CHIME_SILENT_VIB] ?: false
        )
    }

    suspend fun getChimeConfig(): ChimeScheduleConfig = chimeConfigFlow.first()

    suspend fun saveChimeConfig(config: ChimeScheduleConfig) {
        dataStore.edit { prefs ->
            prefs[KEY_CHIME_ENABLED] = config.enabled
            prefs[KEY_CHIME_MIN_MIN] = config.minIntervalMinutes
            prefs[KEY_CHIME_MAX_MIN] = config.maxIntervalMinutes
            prefs[KEY_CHIME_START_HOUR] = config.startHour
            prefs[KEY_CHIME_END_HOUR] = config.endHour
            prefs[KEY_CHIME_SILENT_VIB] = config.silentVibration
        }
    }

    suspend fun saveNextChimeEpochMillis(epochMillis: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_NEXT_CHIME_MILLIS] = epochMillis
        }
    }

    suspend fun saveDndAppliedState(applied: Boolean, previousFilter: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_DND_APPLIED] = applied
            prefs[KEY_DND_PREV_FILTER] = previousFilter
        }
    }

    suspend fun getSavedDndState(): SavedDndState {
        val prefs = dataStore.data.first()
        return SavedDndState(
            dndAppliedByApp = prefs[KEY_DND_APPLIED] ?: false,
            previousFilter = prefs[KEY_DND_PREV_FILTER] ?: -1
        )
    }

    private companion object {
        val KEY_CHIME_ENABLED = booleanPreferencesKey("chime_enabled")
        val KEY_CHIME_MIN_MIN = intPreferencesKey("chime_min_minutes")
        val KEY_CHIME_MAX_MIN = intPreferencesKey("chime_max_minutes")
        val KEY_CHIME_START_HOUR = intPreferencesKey("chime_start_hour")
        val KEY_CHIME_END_HOUR = intPreferencesKey("chime_end_hour")
        val KEY_CHIME_SILENT_VIB = booleanPreferencesKey("chime_silent_vibration")
        val KEY_NEXT_CHIME_MILLIS = longPreferencesKey("next_chime_epoch_millis")
        val KEY_DND_APPLIED = booleanPreferencesKey("dnd_applied_by_app")
        val KEY_DND_PREV_FILTER = intPreferencesKey("dnd_previous_filter")
    }
}
