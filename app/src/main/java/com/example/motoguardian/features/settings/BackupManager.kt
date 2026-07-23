package com.example.motoguardian.features.settings

import android.content.Context
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.motoguardian.core.database.dao.ExpenseEntryDao
import com.example.motoguardian.core.database.dao.FuelLogDao
import com.example.motoguardian.core.database.dao.MaintenanceDao
import com.example.motoguardian.core.database.dao.ProfileDao
import com.example.motoguardian.core.database.entity.ExpenseEntry
import com.example.motoguardian.core.database.entity.FuelLog
import com.example.motoguardian.core.datastore.EmergencyContactRepository
import com.example.motoguardian.core.datastore.UserPreferences
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

class BackupManager(
    private val context: Context,
    private val fuelLogDao: FuelLogDao,
    private val expenseEntryDao: ExpenseEntryDao,
    private val maintenanceDao: MaintenanceDao,
    private val profileDao: ProfileDao,
    private val settingsRepository: EmergencyContactRepository,
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    suspend fun exportDataToJsonString(): String {
        val fuelLogs: List<FuelLog> = fuelLogDao.getAllFuelLogsList()
        val expenseEntries: List<ExpenseEntry> = expenseEntryDao.getAllExpenseEntriesList()
        val maintenanceTasks = maintenanceDao.getAllTasksList()
        val odometerReadings = maintenanceDao.getAllOdometerReadingsList()
        val appSettings = settingsRepository.getSettingsSnapshot()

        // DAO Fetches
        val profileData = profileDao.getProfileDataSync()
        val gearItems = profileDao.getAllGearItemsSync()

        val backupData = BackupData(
            fuelLogs = fuelLogs,
            expenseEntries = expenseEntries,
            maintenanceTasks = maintenanceTasks,
            odometerReadings = odometerReadings,
            appSettings = appSettings,
            profileData = profileData,
            gearItems = gearItems
        )
        return json.encodeToString(BackupData.serializer(), backupData)
    }

    suspend fun importDataFromJsonString(jsonString: String): Boolean {
        return try {
            val backupData = json.decodeFromString(BackupData.serializer(), jsonString)

            // Clear existing Room data
            fuelLogDao.clearAllFuelLogs()
            expenseEntryDao.clearAllExpenseEntries()
            maintenanceDao.clearAllTasks()
            maintenanceDao.clearAllOdometerReadings()
            profileDao.clearProfileData()
            profileDao.clearAllGearItems()

            // Insert new Room data
            backupData.fuelLogs.forEach { fuelLogDao.insertFuelLog(it) }
            backupData.expenseEntries.forEach { expenseEntryDao.insertExpenseEntry(it) }
            maintenanceDao.insertAllMaintenanceTasks(backupData.maintenanceTasks)
            maintenanceDao.insertAllOdometerReadings(backupData.odometerReadings)

            backupData.profileData?.let { profileDao.insertProfileData(it) }
            backupData.gearItems?.let { profileDao.insertAllGearItems(it) }

            // Restore App Settings
            settingsRepository.restoreSettings(backupData.appSettings)

            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun writeBackupToFile(outputStream: OutputStream, jsonString: String) {
        outputStream.bufferedWriter().use { it.write(jsonString) }
    }

    suspend fun readBackupFromFile(inputStream: InputStream): String {
        return inputStream.bufferedReader().use { it.readText() }
    }
}