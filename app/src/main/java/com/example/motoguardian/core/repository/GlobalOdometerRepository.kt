package com.example.motoguardian.core.repository

import com.example.motoguardian.core.database.dao.MaintenanceDao
import com.example.motoguardian.core.database.entity.OdometerReading
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GlobalOdometerRepository @Inject constructor(
    private val maintenanceDao: MaintenanceDao
) {

    /**
     * Observable flow of the latest odometer reading.
     * Returns 0 if no reading exists.
     */
    val currentOdometer: Flow<Int> = maintenanceDao.getLatestOdometerReadingFlow()
        .map { it?.odometer ?: 0 }

    /**
     * Get the latest odometer value synchronously (suspend).
     * Retrieves the first item from the flow to get the current state.
     */
    suspend fun getLatestOdometerValue(): Int {
        return maintenanceDao.getLatestOdometerReadingFlow().firstOrNull()?.odometer ?: 0
    }

    /**
     * Updates the global odometer reading.
     * Logic: Only updates if the new value is greater than or equal to the current value.
     */
    suspend fun updateGlobalOdometer(newReading: Int, source: String = "Manual") {
        val current = getLatestOdometerValue()
        if (newReading >= current) {
            val reading = OdometerReading(
                odometer = newReading,
                source = source
            )
            maintenanceDao.insertOdometerReading(reading)
        }
    }

    /**
     * NEW: Bypasses the safety check to allow correcting the odometer downwards
     * in case the user made a typo.
     */
    suspend fun forceCorrectOdometer(newReading: Int) {
        val reading = OdometerReading(
            odometer = newReading,
            source = "Correction"
        )
        maintenanceDao.insertOdometerReading(reading)
    }
}