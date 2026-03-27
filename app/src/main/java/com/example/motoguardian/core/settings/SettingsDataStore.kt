
package com.example.motoguardian.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsDataStore(context: Context) {

    private val appContext = context.applicationContext

    val fallDetectionEnabled: Flow<Boolean>
        get() = appContext.dataStore.data.map { preferences ->
            preferences[FALL_DETECTION_ENABLED] ?: false
        }

    suspend fun setFallDetectionEnabled(isEnabled: Boolean) {
        appContext.dataStore.edit { preferences ->
            preferences[FALL_DETECTION_ENABLED] = isEnabled
        }
    }

    companion object {
        private val FALL_DETECTION_ENABLED = booleanPreferencesKey("fall_detection_enabled")
    }
}
