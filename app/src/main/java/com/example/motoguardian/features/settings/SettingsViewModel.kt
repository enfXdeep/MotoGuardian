package com.example.motoguardian.features.settings

import android.app.Application
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.datastore.AddContactStatus
import com.example.motoguardian.core.datastore.AutoBackupFrequency
import com.example.motoguardian.core.datastore.EmergencyContactRepository
import com.example.motoguardian.core.datastore.UserPreferences
import com.example.motoguardian.core.sensors.DetectionAccuracy
import com.example.motoguardian.core.sensors.SensorCapabilityHelper
import com.example.motoguardian.core.utils.NotificationUtils
import com.example.motoguardian.core.workers.AutoBackupWorker
import com.example.motoguardian.core.workers.OdometerReminderWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.concurrent.TimeUnit

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val emergencyContactRepository = EmergencyContactRepository(application.applicationContext)
    private val contentResolver = application.contentResolver
    private val workManager = WorkManager.getInstance(application.applicationContext)

    companion object {
        private const val AUTO_BACKUP_WORK_NAME = "com.example.motoguardian.AUTO_BACKUP_WORK"
        private const val ODOMETER_REMINDER_WORK_NAME = "com.example.motoguardian.ODOMETER_REMINDER_WORK"
    }

    private val db = AppDatabase.getDatabase(application)
    private val backupManager: BackupManager

    private val _detectionAccuracy = MutableStateFlow(DetectionAccuracy.UNAVAILABLE)
    val detectionAccuracy: StateFlow<DetectionAccuracy> = _detectionAccuracy.asStateFlow()

    init {
        val sensorHelper = SensorCapabilityHelper(application)
        _detectionAccuracy.value = sensorHelper.getDetectionAccuracyLevel()

        backupManager = BackupManager(
            context = application.applicationContext,
            fuelLogDao = db.fuelLogDao(),
            expenseEntryDao = db.expenseEntryDao(),
            maintenanceDao = db.maintenanceDao(),
            settingsRepository = emergencyContactRepository
        )

        viewModelScope.launch {
            NotificationUtils.createNotificationChannels(getApplication())
        }
    }

    val emergencyContacts: StateFlow<Set<String>> = emergencyContactRepository.getEmergencyContacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val backupFileUriString: StateFlow<String?> = emergencyContactRepository.getBackupFileUri()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val autoBackupEnabled: StateFlow<Boolean> = emergencyContactRepository.getAutoBackupEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val autoBackupFrequency: StateFlow<String?> = emergencyContactRepository.getAutoBackupFrequency()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AutoBackupFrequency.DAILY)

    val odometerReminderEnabled: StateFlow<Boolean> = emergencyContactRepository.getOdometerReminderEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val fallDetectionEnabled: StateFlow<Boolean> = emergencyContactRepository.getFallDetectionEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val autoEndRideEnabled: StateFlow<Boolean> = emergencyContactRepository.getAutoEndRideEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val autoEndRideTimeout: StateFlow<Int> = emergencyContactRepository.getAutoEndRideTimeout()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 15)

    private val _addContactStatus = MutableStateFlow<AddContactStatus?>(null)
    val addContactStatus: StateFlow<AddContactStatus?> = _addContactStatus.asStateFlow()

    private val _backupRestoreStatus = MutableStateFlow<String?>(null)
    val backupRestoreStatus: StateFlow<String?> = _backupRestoreStatus.asStateFlow()

    // --- NEW: DANGER ZONE WIPE ALL DATA ---
    fun wipeAllData() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // 1. Clear all Room Database tables (Fuel Logs, Expenses, Maintenance, etc.)
                db.clearAllTables()

                // 2. Clear all DataStore Preferences (Profile info, Bike details)
                val dataStore = UserPreferences.getInstance(getApplication())
                dataStore.edit { it.clear() }

                // 3. Cancel any scheduled background workers (Backups, Reminders)
                workManager.cancelAllWork()

                withContext(Dispatchers.Main) {
                    _backupRestoreStatus.value = "All app data has been permanently wiped."
                }
            } catch (e: Exception) {
                Log.e("SettingsViewModel", "Error wiping data", e)
                withContext(Dispatchers.Main) {
                    _backupRestoreStatus.value = "Error wiping data: ${e.message}"
                }
            }
        }
    }

    fun saveBackupFileUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                contentResolver.takePersistableUriPermission(uri, flags)
                emergencyContactRepository.saveBackupFileUri(uri.toString())
                _backupRestoreStatus.value = "Backup location saved."
                if (autoBackupEnabled.value) {
                    updateAutoBackupSettings(true, autoBackupFrequency.value ?: AutoBackupFrequency.DAILY, true)
                }
            } catch (e: Exception) {
                Log.e("SettingsViewModel", "Error saving backup file URI", e)
                _backupRestoreStatus.value = "Error saving backup location: ${e.message}"
            }
        }
    }

    fun clearBackupFileUri() {
        viewModelScope.launch {
            try {
                backupFileUriString.value?.let {
                    val uri = Uri.parse(it)
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    val persistedUris = contentResolver.persistedUriPermissions
                    if (persistedUris.any { pu -> pu.uri == uri && pu.isReadPermission && pu.isWritePermission }) {
                        contentResolver.releasePersistableUriPermission(uri, flags)
                    }
                }
                emergencyContactRepository.clearBackupFileUri()
                _backupRestoreStatus.value = "Backup location cleared."
                if (autoBackupEnabled.value) {
                    updateAutoBackupSettings(false, autoBackupFrequency.value ?: AutoBackupFrequency.DAILY, true)
                }
            } catch (e: SecurityException) {
                Log.w("SettingsViewModel", "SecurityException clearing backup URI permissions", e)
                emergencyContactRepository.clearBackupFileUri()
                if (autoBackupEnabled.value) updateAutoBackupSettings(false, autoBackupFrequency.value ?: AutoBackupFrequency.DAILY, true)
                _backupRestoreStatus.value = "Backup location cleared (permissions might have been revoked)."
            } catch (e: Exception) {
                Log.e("SettingsViewModel", "Error clearing backup file URI", e)
                _backupRestoreStatus.value = "Error clearing backup location: ${e.message}"
            }
        }
    }

    fun performBackup() {
        viewModelScope.launch(Dispatchers.IO) {
            val uriString = backupFileUriString.value
            if (uriString == null) {
                _backupRestoreStatus.value = "Backup failed: No backup location set."
                return@launch
            }
            try {
                val jsonString = backupManager.exportDataToJsonString()
                getApplication<Application>().contentResolver.openOutputStream(Uri.parse(uriString), "w")?.use { outputStream ->
                    outputStream.bufferedWriter().use { it.write(jsonString) }
                    _backupRestoreStatus.value = "Manual backup successful!"
                } ?: run {
                    _backupRestoreStatus.value = "Manual backup failed: Could not open file location for writing."
                }
            } catch (e: Exception) {
                Log.e("SettingsViewModel", "Error during manual backup data export or file write", e)
                _backupRestoreStatus.value = "Manual backup failed: ${e.message}"
            }
        }
    }

    fun restoreData(inputStream: InputStream) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val jsonString = backupManager.readBackupFromFile(inputStream)
                val success = backupManager.importDataFromJsonString(jsonString)
                if (success) {
                    _backupRestoreStatus.value = "Restore successful!"
                } else {
                    _backupRestoreStatus.value = "Restore failed. Check file format or content."
                }
            } catch (e: Exception) {
                Log.e("SettingsViewModel", "Error during restore", e)
                _backupRestoreStatus.value = "Restore failed: ${e.message}"
            }
        }
    }

    fun updateAutoBackupSettings(enabled: Boolean, frequency: String, internalCall: Boolean = false) {
        viewModelScope.launch {
            emergencyContactRepository.saveAutoBackupSettings(enabled, frequency)
            if (enabled && backupFileUriString.value != null) {
                val repeatInterval = when (frequency) {
                    AutoBackupFrequency.WEEKLY -> 7L
                    else -> 1L
                }
                val autoBackupRequest = PeriodicWorkRequestBuilder<AutoBackupWorker>(repeatInterval, TimeUnit.DAYS)
                    .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).build())
                    .build()
                workManager.enqueueUniquePeriodicWork(AUTO_BACKUP_WORK_NAME, ExistingPeriodicWorkPolicy.REPLACE, autoBackupRequest)
                if (!internalCall) _backupRestoreStatus.value = "Auto backup enabled ($frequency). Scheduled."
                Log.d("SettingsViewModel", "Auto backup work scheduled: $frequency")
            } else {
                workManager.cancelUniqueWork(AUTO_BACKUP_WORK_NAME)
                if (backupFileUriString.value == null && enabled) {
                    if (!internalCall) _backupRestoreStatus.value = "Auto backup enabled but requires a backup location to be set before it can be scheduled."
                    Log.d("SettingsViewModel", "Auto backup enabled, but no URI. Work not scheduled.")
                } else {
                    if (!internalCall) _backupRestoreStatus.value = "Auto backup disabled. Schedule cancelled."
                    Log.d("SettingsViewModel", "Auto backup disabled. Work cancelled.")
                }
            }
        }
    }

    fun updateOdometerReminderSetting(enabled: Boolean) {
        viewModelScope.launch {
            emergencyContactRepository.saveOdometerReminderSetting(enabled)
            if (enabled) {
                val reminderRequest = PeriodicWorkRequestBuilder<OdometerReminderWorker>(1, TimeUnit.DAYS)
                    .setConstraints(Constraints.Builder().build()) // No special constraints for this
                    .build()
                workManager.enqueueUniquePeriodicWork(ODOMETER_REMINDER_WORK_NAME, ExistingPeriodicWorkPolicy.REPLACE, reminderRequest)
                _backupRestoreStatus.value = "Daily odometer reminder enabled."
            } else {
                workManager.cancelUniqueWork(ODOMETER_REMINDER_WORK_NAME)
                _backupRestoreStatus.value = "Daily odometer reminder disabled."
            }
        }
    }

    fun updateFallDetectionSetting(enabled: Boolean) {
        viewModelScope.launch {
            emergencyContactRepository.saveFallDetectionSetting(enabled)
        }
    }

    fun updateAutoEndRideSettings(enabled: Boolean, timeoutMinutes: Int) {
        viewModelScope.launch {
            emergencyContactRepository.saveAutoEndRideSettings(enabled, timeoutMinutes)
        }
    }

    fun addContact(phoneNumber: String) {
        viewModelScope.launch {
            val trimmedNumber = phoneNumber.filter { it.isDigit() || it == '+' }
            if (trimmedNumber.isBlank()) {
                _addContactStatus.value = AddContactStatus.INVALID_INPUT
                return@launch
            }
            _addContactStatus.value = emergencyContactRepository.addEmergencyContact(trimmedNumber)
        }
    }

    fun processContactUri(contactUri: Uri?) {
        viewModelScope.launch {
            if (contactUri == null) {
                _addContactStatus.value = AddContactStatus.CONTACT_PICK_FAILED
                return@launch
            }
            var phoneNumber: String? = null
            var cursor: Cursor? = null
            try {
                withContext(Dispatchers.IO) {
                    cursor = contentResolver.query(contactUri, null, null, null, null)
                    cursor?.use {
                        if (it.moveToFirst()) {
                            val idColumnIndex = it.getColumnIndex(ContactsContract.Contacts._ID)
                            if (idColumnIndex == -1) {
                                Log.e("SettingsViewModel", "_ID column not found")
                                _addContactStatus.value = AddContactStatus.CONTACT_PICK_FAILED
                                return@withContext
                            }
                            val contactId = it.getString(idColumnIndex)
                            val phoneCursor = contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, CommonDataKinds.Phone.TYPE), ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?", arrayOf(contactId), null)
                            phoneCursor?.use { pCursor ->
                                var mobileNumber: String? = null
                                var otherNumber: String? = null
                                while (pCursor.moveToNext()) {
                                    val numberIndex = pCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                                    val typeIndex = pCursor.getColumnIndex(CommonDataKinds.Phone.TYPE)
                                    if (numberIndex != -1 && typeIndex != -1) {
                                        val num = pCursor.getString(numberIndex)
                                        val type = pCursor.getInt(typeIndex)
                                        if (type == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE) {
                                            mobileNumber = num
                                            break
                                        } else if (otherNumber == null) {
                                            otherNumber = num
                                        }
                                    }
                                }
                                phoneNumber = mobileNumber ?: otherNumber
                            }
                        }
                    }
                }
                if (phoneNumber != null) {
                    addContact(phoneNumber!!)
                } else {
                    _addContactStatus.value = AddContactStatus.NO_NUMBER_FOUND
                }
            } catch (e: Exception) {
                Log.e("SettingsViewModel", "Error processing contact URI", e)
                _addContactStatus.value = AddContactStatus.CONTACT_PICK_FAILED
            }
        }
    }

    fun removeContact(phoneNumber: String) {
        viewModelScope.launch {
            emergencyContactRepository.removeEmergencyContact(phoneNumber)
        }
    }

    fun clearAddContactStatus() {
        _addContactStatus.value = null
    }

    fun clearBackupRestoreStatus() {
        _backupRestoreStatus.value = null
    }
}