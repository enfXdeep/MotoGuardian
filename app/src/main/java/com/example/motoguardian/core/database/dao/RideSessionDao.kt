package com.example.motoguardian.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.motoguardian.core.database.entity.RideSession
import kotlinx.coroutines.flow.Flow

@Dao
interface RideSessionDao {

    // ── Write ────────────────────────────────────────────────────
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRideSession(session: RideSession)

    @Delete
    suspend fun deleteRideSession(session: RideSession)

    // ── Read ─────────────────────────────────────────────────────
    // Live list for future history UI
    @Query("SELECT * FROM ride_sessions ORDER BY start_time DESC")
    fun getAllRideSessions(): Flow<List<RideSession>>

    // One-time fetch for AddLogDialog auto-attach
    @Query("SELECT * FROM ride_sessions ORDER BY end_time DESC LIMIT 1")
    suspend fun getLastRideSession(): RideSession?

    // One-time fetch by id for JOIN resolution
    @Query("SELECT * FROM ride_sessions WHERE id = :id")
    suspend fun getRideSessionById(id: String): RideSession?

    // ── Backup / Restore (matches RideDao pattern) ───────────────
    @Query("SELECT * FROM ride_sessions ORDER BY start_time DESC")
    suspend fun getAllRideSessionsList(): List<RideSession>

    @Insert
    suspend fun insertAllRideSessions(sessions: List<RideSession>)

    // ── Clear All Data (matches RideDao pattern) ─────────────────
    @Query("DELETE FROM ride_sessions")
    suspend fun clearAllRideSessions()
}