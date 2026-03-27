package com.example.motoguardian.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

// Singleton instance of DataStore for app settings
val Context.appSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "app_settings_prefs")
