package com.example.motoguardian.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.motoguardian.core.database.entity.PlannedRide
import kotlinx.coroutines.flow.Flow

@Dao
interface PlannedRideDao {
    @Query("SELECT * FROM planned_rides ORDER BY rideDate DESC")
    fun getAllPlannedRides(): Flow<List<PlannedRide>>

    // --- NEW: Fetch single ride for editing ---
    @Query("SELECT * FROM planned_rides WHERE id = :id LIMIT 1")
    suspend fun getRideById(id: Long): PlannedRide?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRide(ride: PlannedRide)

    @Delete
    suspend fun deleteRide(ride: PlannedRide)
}