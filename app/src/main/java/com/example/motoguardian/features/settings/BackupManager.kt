package com.example.motoguardian.features.settings

import android.content.Context
import com.example.motoguardian.core.database.dao.ExpenseEntryDao
import com.example.motoguardian.core.database.dao.FuelLogDao
import com.example.motoguardian.core.database.dao.MaintenanceDao
import com.example.motoguardian.core.database.entity.ExpenseEntry
import com.example.motoguardian.core.database.entity.FuelLog
import com.example.motoguardian.core.datastore.EmergencyContactRepository
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

class BackupManager(
    private val context: Context,
    private val fuelLogDao: FuelLogDao,
    private val expenseEntryDao: ExpenseEntryDao,
    private val maintenanceDao: MaintenanceDao,
    private val settingsRepository: EmergencyContactRepository,
) {

    private val json = Json { prettyPrint = true }

    suspend fun exportDataToJsonString(): String {
        val fuelLogs: List<FuelLog> = fuelLogDao.getAllFuelLogsList()
        val expenseEntries: List<ExpenseEntry> = expenseEntryDao.getAllExpenseEntriesList()
        val maintenanceTasks = maintenanceDao.getAllTasksList()
        val odometerReadings = maintenanceDao.getAllOdometerReadingsList()
        val appSettings = settingsRepository.getSettingsSnapshot()

        val backupData = BackupData(
            fuelLogs = fuelLogs,
            expenseEntries = expenseEntries,
            maintenanceTasks = maintenanceTasks,
            odometerReadings = odometerReadings,
            appSettings = appSettings
        )
        return json.encodeToString(BackupData.serializer(), backupData)
    }

    suspend fun importDataFromJsonString(jsonString: String): Boolean {
        return try {
            val backupData = json.decodeFromString(BackupData.serializer(), jsonString)

            // Clear existing data
            fuelLogDao.clearAllFuelLogs()
            expenseEntryDao.clearAllExpenseEntries()
            maintenanceDao.clearAllTasks()
            maintenanceDao.clearAllOdometerReadings()

            // Insert new data
            backupData.fuelLogs.forEach { fuelLogDao.insertFuelLog(it) }
            backupData.expenseEntries.forEach { expenseEntryDao.insertExpenseEntry(it) }
            maintenanceDao.insertAllMaintenanceTasks(backupData.maintenanceTasks)
            maintenanceDao.insertAllOdometerReadings(backupData.odometerReadings)

            // Restore settings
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
