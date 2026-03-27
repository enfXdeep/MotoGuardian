package com.example.motoguardian.core.database.dao

import androidx.room.*
import com.example.motoguardian.core.database.entity.MaintenanceHistory
import com.example.motoguardian.core.database.entity.MaintenanceTask
import com.example.motoguardian.core.database.entity.OdometerReading
import kotlinx.coroutines.flow.Flow

@Dao
interface MaintenanceDao {

    // --- MaintenanceTask Operations ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMaintenanceTask(task: MaintenanceTask): Long

    @Update
    suspend fun updateMaintenanceTask(task: MaintenanceTask)

    @Delete
    suspend fun deleteMaintenanceTask(task: MaintenanceTask)

    @Query("SELECT * FROM maintenance_tasks")
    fun getAllMaintenanceTasks(): Flow<List<MaintenanceTask>>

    @Query("SELECT * FROM maintenance_tasks")
    suspend fun getAllTasksList(): List<MaintenanceTask>

    @Query("DELETE FROM maintenance_tasks")
    suspend fun clearAllTasks()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllMaintenanceTasks(tasks: List<MaintenanceTask>)

    // --- OdometerReading Operations ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOdometerReading(reading: OdometerReading)

    @Query("SELECT odometer FROM odometer_readings ORDER BY id DESC LIMIT 1")
    fun getLatestOdometerValue(): Flow<Int?>

    @Query("SELECT * FROM odometer_readings ORDER BY id DESC LIMIT 1")
    fun getLatestOdometerReadingFlow(): Flow<OdometerReading?>

    @Query("SELECT * FROM odometer_readings ORDER BY timestamp ASC")
    fun getAllOdometerReadings(): Flow<List<OdometerReading>>

    @Query("SELECT * FROM odometer_readings")
    suspend fun getAllOdometerReadingsList(): List<OdometerReading>

    @Query("DELETE FROM odometer_readings")
    suspend fun clearAllOdometerReadings()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllOdometerReadings(readings: List<OdometerReading>)

    // --- MaintenanceHistory Operations ---
    @Insert
    suspend fun insertMaintenanceHistory(history: MaintenanceHistory)

    @Query("SELECT * FROM maintenance_history WHERE taskId = :taskId ORDER BY completionTimestamp DESC")
    fun getHistoryForTask(taskId: Int): Flow<List<MaintenanceHistory>>

    // --- Combined Operations ---
    @Transaction
    suspend fun completeMaintenanceTask(task: MaintenanceTask, history: MaintenanceHistory) {
        updateMaintenanceTask(task)
        insertMaintenanceHistory(history)
    }
}
