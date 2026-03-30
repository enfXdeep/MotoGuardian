package com.example.motoguardian.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.example.motoguardian.features.settings.SerializableAppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

const val MAX_EMERGENCY_CONTACTS = 5

object AutoBackupFrequency {
    const val DAILY = "DAILY"
    const val WEEKLY = "WEEKLY"
}

enum class AddContactStatus {
    SUCCESS,
    LIMIT_REACHED,
    ALREADY_EXISTS,
    INVALID_INPUT,
    CONTACT_PICK_FAILED,
    NO_NUMBER_FOUND
}

class EmergencyContactRepository(private val context: Context) {

    companion object {
        val EMERGENCY_CONTACTS_KEY = stringSetPreferencesKey("emergency_contacts_numbers")
        val BACKUP_FILE_URI_KEY = stringPreferencesKey("backup_file_uri")
        val AUTO_BACKUP_ENABLED_KEY = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_FREQUENCY_KEY = stringPreferencesKey("auto_backup_frequency")
        val ODOMETER_REMINDER_ENABLED_KEY = booleanPreferencesKey("odometer_reminder_enabled")
        val FALL_DETECTION_ENABLED_KEY = booleanPreferencesKey("fall_detection_enabled")
        val CRASH_DETECTION_TIMER_SECONDS = intPreferencesKey("crash_detection_timer_seconds")
        val AUTO_END_RIDE_ENABLED_KEY = booleanPreferencesKey("auto_end_ride_enabled")
        val AUTO_END_RIDE_TIMEOUT_KEY = intPreferencesKey("auto_end_ride_timeout")
        // ── New: crash detection sensitivity ─────────────────────────────────
        // 1 = Low (only severe crashes), 2 = Medium (default), 3 = High (sensitive)
        val CRASH_SENSITIVITY_KEY = intPreferencesKey("crash_sensitivity")
    }

    fun getEmergencyContacts(): Flow<Set<String>> {
        return context.appSettingsDataStore.data.map { it[EMERGENCY_CONTACTS_KEY] ?: emptySet() }
    }

    suspend fun addEmergencyContact(phoneNumber: String): AddContactStatus {
        if (phoneNumber.isBlank()) return AddContactStatus.INVALID_INPUT
        val currentContacts = getEmergencyContacts().first()
        if (currentContacts.contains(phoneNumber)) return AddContactStatus.ALREADY_EXISTS
        if (currentContacts.size >= MAX_EMERGENCY_CONTACTS) return AddContactStatus.LIMIT_REACHED
        context.appSettingsDataStore.edit { it[EMERGENCY_CONTACTS_KEY] = currentContacts + phoneNumber }
        return AddContactStatus.SUCCESS
    }

    suspend fun removeEmergencyContact(phoneNumber: String) {
        context.appSettingsDataStore.edit {
            val currentContacts = it[EMERGENCY_CONTACTS_KEY] ?: emptySet()
            it[EMERGENCY_CONTACTS_KEY] = currentContacts - phoneNumber
        }
    }

    suspend fun clearAllEmergencyContacts() {
        context.appSettingsDataStore.edit { it.remove(EMERGENCY_CONTACTS_KEY) }
    }

    suspend fun saveBackupFileUri(uriString: String) {
        context.appSettingsDataStore.edit { it[BACKUP_FILE_URI_KEY] = uriString }
    }

    fun getBackupFileUri(): Flow<String?> {
        return context.appSettingsDataStore.data.map { it[BACKUP_FILE_URI_KEY] }
    }

    suspend fun clearBackupFileUri() {
        context.appSettingsDataStore.edit { it.remove(BACKUP_FILE_URI_KEY) }
    }

    suspend fun saveAutoBackupSettings(enabled: Boolean, frequency: String) {
        context.appSettingsDataStore.edit {
            it[AUTO_BACKUP_ENABLED_KEY] = enabled
            it[AUTO_BACKUP_FREQUENCY_KEY] = frequency
        }
    }

    fun getAutoBackupEnabled(): Flow<Boolean> {
        return context.appSettingsDataStore.data.map { it[AUTO_BACKUP_ENABLED_KEY] ?: false }
    }

    fun getAutoBackupFrequency(): Flow<String?> {
        return context.appSettingsDataStore.data.map {
            it[AUTO_BACKUP_FREQUENCY_KEY] ?: AutoBackupFrequency.DAILY
        }
    }

    suspend fun saveOdometerReminderSetting(enabled: Boolean) {
        context.appSettingsDataStore.edit { preferences ->
            preferences[ODOMETER_REMINDER_ENABLED_KEY] = enabled
        }
    }

    fun getOdometerReminderEnabled(): Flow<Boolean> {
        return context.appSettingsDataStore.data.map { preferences ->
            preferences[ODOMETER_REMINDER_ENABLED_KEY] ?: true
        }
    }

    suspend fun saveFallDetectionSetting(enabled: Boolean) {
        context.appSettingsDataStore.edit { preferences ->
            preferences[FALL_DETECTION_ENABLED_KEY] = enabled
        }
    }

    fun getFallDetectionEnabled(): Flow<Boolean> {
        return context.appSettingsDataStore.data.map { it[FALL_DETECTION_ENABLED_KEY] ?: false }
    }

    fun getCrashDetectionTimer(): Flow<Int> {
        return context.appSettingsDataStore.data.map { preferences ->
            preferences[CRASH_DETECTION_TIMER_SECONDS] ?: 120
        }
    }

    suspend fun setCrashDetectionTimer(seconds: Int) {
        context.appSettingsDataStore.edit { preferences ->
            preferences[CRASH_DETECTION_TIMER_SECONDS] = seconds
        }
    }

    suspend fun saveAutoEndRideSettings(enabled: Boolean, timeoutMinutes: Int) {
        context.appSettingsDataStore.edit {
            it[AUTO_END_RIDE_ENABLED_KEY] = enabled
            it[AUTO_END_RIDE_TIMEOUT_KEY] = timeoutMinutes
        }
    }

    fun getAutoEndRideEnabled(): Flow<Boolean> {
        return context.appSettingsDataStore.data.map { it[AUTO_END_RIDE_ENABLED_KEY] ?: false }
    }

    fun getAutoEndRideTimeout(): Flow<Int> {
        return context.appSettingsDataStore.data.map { it[AUTO_END_RIDE_TIMEOUT_KEY] ?: 15 }
    }

    // ── Crash detection sensitivity ───────────────────────────────────────────
    // 1 = Low  → only severe crashes trigger (high threshold)
    // 2 = Medium → balanced default
    // 3 = High → catches lighter crashes (low threshold)
    fun getCrashSensitivity(): Flow<Int> {
        return context.appSettingsDataStore.data.map {
            it[CRASH_SENSITIVITY_KEY] ?: 2
        }
    }

    suspend fun setCrashSensitivity(level: Int) {
        context.appSettingsDataStore.edit {
            it[CRASH_SENSITIVITY_KEY] = level.coerceIn(1, 3)
        }
    }

    suspend fun getSettingsSnapshot(): SerializableAppSettings {
        val prefs = context.appSettingsDataStore.data.first()
        return SerializableAppSettings(
            emergencyContacts = prefs[EMERGENCY_CONTACTS_KEY] ?: emptySet(),
            backupFileUri = prefs[BACKUP_FILE_URI_KEY],
            autoBackupEnabled = prefs[AUTO_BACKUP_ENABLED_KEY] ?: false,
            autoBackupFrequency = prefs[AUTO_BACKUP_FREQUENCY_KEY] ?: AutoBackupFrequency.DAILY,
            odometerReminderEnabled = prefs[ODOMETER_REMINDER_ENABLED_KEY] ?: true,
            fallDetectionEnabled = prefs[FALL_DETECTION_ENABLED_KEY] ?: false,
            autoEndRideEnabled = prefs[AUTO_END_RIDE_ENABLED_KEY] ?: false,
            autoEndRideTimeout = prefs[AUTO_END_RIDE_TIMEOUT_KEY] ?: 15
        )
    }

    suspend fun restoreSettings(settings: SerializableAppSettings) {
        context.appSettingsDataStore.edit { prefs ->
            prefs[EMERGENCY_CONTACTS_KEY] = settings.emergencyContacts
            settings.backupFileUri?.let { prefs[BACKUP_FILE_URI_KEY] = it }
                ?: prefs.remove(BACKUP_FILE_URI_KEY)
            prefs[AUTO_BACKUP_ENABLED_KEY] = settings.autoBackupEnabled
            settings.autoBackupFrequency?.let { prefs[AUTO_BACKUP_FREQUENCY_KEY] = it }
                ?: prefs.remove(AUTO_BACKUP_FREQUENCY_KEY)
            prefs[ODOMETER_REMINDER_ENABLED_KEY] = settings.odometerReminderEnabled
            prefs[FALL_DETECTION_ENABLED_KEY] = settings.fallDetectionEnabled
            prefs[AUTO_END_RIDE_ENABLED_KEY] = settings.autoEndRideEnabled
            prefs[AUTO_END_RIDE_TIMEOUT_KEY] = settings.autoEndRideTimeout
        }
    }
}