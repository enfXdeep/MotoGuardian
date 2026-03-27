package com.example.motoguardian.core.database.dao

import androidx.room.*
import com.example.motoguardian.core.database.entity.FuelLog
import com.example.motoguardian.core.database.entity.FuelLogWithSession
import kotlinx.coroutines.flow.Flow

@Dao
interface FuelLogDao {

    // ── Write ────────────────────────────────────────────────────
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFuelLog(fuelLog: FuelLog)

    @Update
    suspend fun updateFuelLog(fuelLog: FuelLog)

    @Delete
    suspend fun deleteFuelLog(fuelLog: FuelLog)

    @Query("DELETE FROM fuel_logs")
    suspend fun clearAllFuelLogs()

    // ── Read (existing — untouched) ──────────────────────────────
    @Query("SELECT * FROM fuel_logs ORDER BY date DESC")
    fun getAllFuelLogs(): Flow<List<FuelLog>>

    @Query("SELECT * FROM fuel_logs ORDER BY odometer_reading DESC")
    fun getFuelLogsOrderedByOdometer(): Flow<List<FuelLog>>

    @Query("SELECT * FROM fuel_logs ORDER BY odometer_reading DESC")
    fun getFuelLogsOrderedByOdometerList(): List<FuelLog>

    @Query("SELECT * FROM fuel_logs")
    suspend fun getAllFuelLogsList(): List<FuelLog>

    // ── Read (new — with session JOIN) ───────────────────────────
    @Transaction
    @Query("SELECT * FROM fuel_logs ORDER BY date DESC")
    fun getAllFuelLogsWithSession(): Flow<List<FuelLogWithSession>>

    @Transaction
    @Query("SELECT * FROM fuel_logs ORDER BY odometer_reading DESC")
    suspend fun getAllFuelLogsWithSessionList(): List<FuelLogWithSession>
}