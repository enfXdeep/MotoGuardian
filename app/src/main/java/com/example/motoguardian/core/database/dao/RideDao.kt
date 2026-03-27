package com.example.motoguardian.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.motoguardian.core.database.entity.Ride
import kotlinx.coroutines.flow.Flow

@Dao
interface RideDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRide(ride: Ride): Long

    @Update
    suspend fun updateRide(ride: Ride)

    @Delete
    suspend fun deleteRide(ride: Ride)

    @Query("SELECT * FROM rides WHERE id = :id")
    fun getRideById(id: Long): Flow<Ride?>

    @Query("SELECT * FROM rides ORDER BY startTimeMillis DESC")
    fun getAllRides(): Flow<List<Ride>>

    @Query("SELECT * FROM rides WHERE startTimeMillis >= :sinceTimestamp ORDER BY startTimeMillis DESC")
    fun getRidesSince(sinceTimestamp: Long): Flow<List<Ride>>

    @Query("SELECT * FROM rides ORDER BY startTimeMillis DESC")
    suspend fun getAllRidesList(): List<Ride> // For backup/export

    @Query("DELETE FROM rides")
    suspend fun clearAllRides()

    @Insert
    suspend fun insertAllRides(rides: List<Ride>) // For restore
}
