package com.example.motoguardian.features.maintenance

import android.content.Context
import com.example.motoguardian.core.database.dao.MaintenanceDao
import com.example.motoguardian.core.database.entity.MaintenanceHistory
import com.example.motoguardian.core.database.entity.MaintenanceTask
import com.example.motoguardian.core.database.entity.OdometerReading
import com.example.motoguardian.core.database.entity.ReminderType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import java.util.Calendar
import java.util.concurrent.TimeUnit

class MaintenanceRepository(
    private val context: Context,
    private val maintenanceDao: MaintenanceDao
) {

    fun getAllMaintenanceTasks(): Flow<List<MaintenanceTask>> =
        maintenanceDao.getAllMaintenanceTasks()

    // --- NEW: Clean, direct fetch for the Intelligence Engine ---
    suspend fun getAllTasksList(): List<MaintenanceTask> =
        maintenanceDao.getAllTasksList()

    suspend fun addMaintenanceTask(task: MaintenanceTask): Long {
        val newOdo = task.lastCompletedOdometer
        if (newOdo > 0) {
            saveOdometerReading(newOdo, "Task: ${task.name}")
        }
        return maintenanceDao.insertMaintenanceTask(task)
    }

    suspend fun updateMaintenanceTask(task: MaintenanceTask) {
        val newOdo = task.lastCompletedOdometer
        if (newOdo > 0) {
            saveOdometerReading(newOdo, "Task Update: ${task.name}")
        }
        maintenanceDao.updateMaintenanceTask(task)
    }

    suspend fun deleteMaintenanceTask(task: MaintenanceTask) {
        maintenanceDao.deleteMaintenanceTask(task)
    }

    private suspend fun saveOdometerReading(odometer: Int, source: String) {
        val latestOdo = getLatestOdometerValue().firstOrNull() ?: 0
        if (odometer >= latestOdo) {
            val reading = OdometerReading(
                odometer = odometer,
                source = source,
                timestamp = System.currentTimeMillis()
            )
            maintenanceDao.insertOdometerReading(reading)
        }
    }

    suspend fun saveManualOdometerReading(odometer: Int) {
        saveOdometerReading(odometer, "Manual Entry")
    }

    fun getLatestOdometerValue(): Flow<Int?> {
        return maintenanceDao.getLatestOdometerValue()
    }

    fun getLatestOdometerReadingFlow(): Flow<OdometerReading?> {
        return maintenanceDao.getLatestOdometerReadingFlow()
    }

    fun getAverageDailyMileage(): Flow<Double> {
        return maintenanceDao.getAllOdometerReadings().map { readings ->
            if (readings.size < 2) return@map 0.0

            val sortedReadings = readings.sortedBy { it.timestamp }
            val firstReading = sortedReadings.first()
            val lastReading = sortedReadings.last()

            val distanceDiff = (lastReading.odometer - firstReading.odometer).toDouble()
            val timeDiffMillis = lastReading.timestamp - firstReading.timestamp
            val daysDiff = TimeUnit.MILLISECONDS.toDays(timeDiffMillis).toDouble()

            if (daysDiff > 0 && distanceDiff > 0) {
                distanceDiff / daysDiff
            } else {
                0.0
            }
        }
    }

    suspend fun markTaskAsCompleted(task: MaintenanceTask, completedOdometer: Int) {
        val mutableTask = task.copy()
        mutableTask.lastCompletedOdometer = completedOdometer

        if (mutableTask.reminderType == ReminderType.DATE_BASED) {
            val currentTime = System.currentTimeMillis()
            mutableTask.lastCompletedDate = currentTime

            mutableTask.dateInterval?.let { intervalDays ->
                if (intervalDays > 0) {
                    val calendar = Calendar.getInstance()
                    calendar.timeInMillis = currentTime
                    calendar.add(Calendar.DAY_OF_YEAR, intervalDays)
                    mutableTask.targetDueDate = calendar.timeInMillis
                }
            }
        }

        saveOdometerReading(completedOdometer, "Completed: ${task.name}")

        val historyRecord = MaintenanceHistory(
            taskId = mutableTask.id,
            taskNameSnapshot = mutableTask.name,
            completedOdometer = completedOdometer,
            completionTimestamp = System.currentTimeMillis()
        )
        maintenanceDao.completeMaintenanceTask(mutableTask, historyRecord)
    }

    fun getMaintenanceHistoryForTask(taskId: Int): Flow<List<MaintenanceHistory>> {
        return maintenanceDao.getHistoryForTask(taskId)
    }
}