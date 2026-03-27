package com.example.motoguardian.core.repository

import com.example.motoguardian.core.database.dao.FuelLogDao
import com.example.motoguardian.core.database.dao.RideSessionDao
import com.example.motoguardian.core.database.entity.FuelLogWithSession
import com.example.motoguardian.core.database.entity.RideSession
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RideSessionRepository @Inject constructor(
    private val rideSessionDao: RideSessionDao,
    private val fuelLogDao: FuelLogDao
) {
    // ── Write ────────────────────────────────────────────────────

    /**
     * Saves a completed ride session to the database.
     * Called by RideSessionManager when user taps STOP RIDE.
     */
    suspend fun saveSession(session: RideSession) {
        rideSessionDao.insertRideSession(session)
    }

    /**
     * Deletes a specific session.
     * If a FuelLog references this session, its rideSessionId
     * becomes null automatically via ON DELETE SET NULL.
     */
    suspend fun deleteSession(session: RideSession) {
        rideSessionDao.deleteRideSession(session)
    }

    // ── Read ─────────────────────────────────────────────────────

    /**
     * Returns the most recently completed session.
     * Used by AddLogDialog to auto-attach a session when user logs fuel.
     */
    suspend fun getLastSession(): RideSession? {
        return rideSessionDao.getLastRideSession()
    }

    /**
     * Returns a session by its id.
     * Used internally for JOIN resolution.
     */
    suspend fun getSessionById(id: String): RideSession? {
        return rideSessionDao.getRideSessionById(id)
    }

    /**
     * Live observable list of all sessions.
     * Reserved for future ride history UI.
     */
    fun getAllSessions(): Flow<List<RideSession>> {
        return rideSessionDao.getAllRideSessions()
    }

    /**
     * Returns all FuelLogs with their attached RideSession.
     * This is the primary input for FuelIntelligenceManager.
     */
    fun getAllFuelLogsWithSession(): Flow<List<FuelLogWithSession>> {
        return fuelLogDao.getAllFuelLogsWithSession()
    }

    /**
     * One-time fetch version of getAllFuelLogsWithSession.
     * Used when FuelIntelligenceManager needs a snapshot, not a stream.
     */
    suspend fun getAllFuelLogsWithSessionList(): List<FuelLogWithSession> {
        return fuelLogDao.getAllFuelLogsWithSessionList()
    }

    // ── Clear All Data ───────────────────────────────────────────

    /**
     * Wipes all sessions.
     * Called by SettingsViewModel as part of the Clear All Data flow.
     */
    suspend fun clearAllSessions() {
        rideSessionDao.clearAllRideSessions()
    }

    // ── Backup / Restore ─────────────────────────────────────────

    /**
     * Returns all sessions as a plain list for backup/export.
     * Matches the pattern used by other repositories in the app.
     */
    suspend fun getAllSessionsForBackup(): List<RideSession> {
        return rideSessionDao.getAllRideSessionsList()
    }

    /**
     * Restores sessions from a backup.
     */
    suspend fun restoreAllSessions(sessions: List<RideSession>) {
        rideSessionDao.insertAllRideSessions(sessions)
    }
}