package com.example.motoguardian.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.motoguardian.ui.ThemeSetting // Make sure ThemeSetting is accessible here
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Create a DataStore instance at the top level of the file
private val Context.themePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "theme_prefs")

class ThemeDataStoreRepository(private val context: Context) {

    private companion object {
        val THEME_SETTING_KEY = stringPreferencesKey("theme_setting")
    }

    val themeSetting: Flow<ThemeSetting> = context.themePreferencesDataStore.data
        .map {
            val themeName = it[THEME_SETTING_KEY] ?: ThemeSetting.SYSTEM.name
            try {
                ThemeSetting.valueOf(themeName)
            } catch (e: IllegalArgumentException) {
                ThemeSetting.SYSTEM // Default to system if saved value is somehow invalid
            }
        }

    suspend fun saveThemeSetting(theme: ThemeSetting) {
        context.themePreferencesDataStore.edit {
            it[THEME_SETTING_KEY] = theme.name
        }
    }
}