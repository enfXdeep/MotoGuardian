package com.example.motoguardian.core.workers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.utils.NotificationUtils
import com.example.motoguardian.features.maintenance.MaintenanceRepository
import kotlinx.coroutines.flow.firstOrNull
import java.util.concurrent.TimeUnit

class OdometerReminderWorker(appContext: Context, workerParams: WorkerParameters) :
    CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "OdometerReminderWorker"
    }

    override suspend fun doWork(): Result {
        Log.d(TAG, "OdometerReminderWorker started")

        return try {
            val maintenanceDao = AppDatabase.getDatabase(applicationContext).maintenanceDao()
            val maintenanceRepository = MaintenanceRepository(applicationContext, maintenanceDao)

            // Safe fetch of the latest odometer reading
            val latestReading = maintenanceRepository.getLatestOdometerReadingFlow().firstOrNull()

            val shouldNotify = if (latestReading == null) {
                true
            } else {
                // If it hasn't been updated in 24 hours, fire the notification
                val oneDayAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
                latestReading.timestamp < oneDayAgo
            }

            if (shouldNotify) {
                Log.d(TAG, "Showing odometer reminder notification.")
                NotificationUtils.showOdometerReminderNotification(applicationContext)
            } else {
                Log.d(TAG, "Odometer reading is recent. No notification needed.")
            }

            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Error in OdometerReminderWorker", e)
            Result.failure()
        }
    }
}