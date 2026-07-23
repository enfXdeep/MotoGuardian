package com.example.motoguardian.core.workers

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.datastore.EmergencyContactRepository
import com.example.motoguardian.features.settings.BackupManager
import kotlinx.coroutines.flow.firstOrNull

class AutoBackupWorker(appContext: Context, workerParams: WorkerParameters) :
    CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "AutoBackupWorker"
    }

    override suspend fun doWork(): Result {
        Log.d(TAG, "AutoBackupWorker started")
        val settingsRepository = EmergencyContactRepository(applicationContext)

        val autoBackupEnabled = settingsRepository.getAutoBackupEnabled().firstOrNull() ?: false
        val backupFileUriString = settingsRepository.getBackupFileUri().firstOrNull()

        if (!autoBackupEnabled) {
            Log.d(TAG, "Auto backup is disabled. Worker stopping.")
            return Result.success()
        }

        if (backupFileUriString == null) {
            Log.e(TAG, "Backup file URI is not set. Auto backup cannot proceed.")
            return Result.failure()
        }

        Log.d(TAG, "Auto backup enabled and URI present. Proceeding with backup to: $backupFileUriString")

        return try {
            val db = AppDatabase.getDatabase(applicationContext)
            val backupManager = BackupManager(
                context = applicationContext,
                fuelLogDao = db.fuelLogDao(),
                expenseEntryDao = db.expenseEntryDao(),
                maintenanceDao = db.maintenanceDao(),
                profileDao = db.profileDao(), // <-- FIXED: Added missing ProfileDao injection
                settingsRepository = settingsRepository
            )

            val jsonString = backupManager.exportDataToJsonString()

            applicationContext.contentResolver.openOutputStream(Uri.parse(backupFileUriString), "w")?.use { outputStream ->
                outputStream.bufferedWriter().use { it.write(jsonString) }
                Log.d(TAG, "Auto backup successful to $backupFileUriString")
                Result.success()
            } ?: run {
                Log.e(TAG, "Failed to open output stream for URI: $backupFileUriString")
                Result.failure()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error during auto backup process", e)
            Result.failure()
        }
    }
}