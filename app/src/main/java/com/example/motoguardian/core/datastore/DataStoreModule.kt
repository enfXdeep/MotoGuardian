package com.example.motoguardian.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

/**
 * Singleton wrapper to ensure only ONE instance of DataStore exists.
 * Access via UserPreferences.getInstance(context)
 */
object UserPreferences {
    private const val USER_PREFERENCES_NAME = "user_profile_prefs"

    // The delegate ensures the property is initialized lazily and only once per Context
    private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = USER_PREFERENCES_NAME)

    // Helper method to get the DataStore instance safely
    fun getInstance(context: Context): DataStore<Preferences> {
        // We use the applicationContext to ensure we don't leak Activity contexts
        // and always refer to the same global context.
        return context.applicationContext.dataStore
    }
}