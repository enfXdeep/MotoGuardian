package com.example.motoguardian.features.dashboard

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.location.LocationProvider
import com.example.motoguardian.core.repository.RideSessionRepository
import com.example.motoguardian.core.ride.RideSessionManager
import com.example.motoguardian.core.ride.TripClassifier
import com.example.motoguardian.core.sensors.SensorDataManager
import com.example.motoguardian.features.maintenance.MaintenanceRepository
import com.example.motoguardian.features.mileageexpense.MileageExpenseRepository
import com.example.motoguardian.features.sos.SosViewModel

class DashboardViewModelFactory(
    private val application: Application,
    private val sosViewModel: SosViewModel
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DashboardViewModel::class.java)) {
            val db = AppDatabase.getDatabase(application)
            val mileageExpenseRepository = MileageExpenseRepository(
                db.fuelLogDao(),
                db.expenseEntryDao()
            )
            val maintenanceRepository = MaintenanceRepository(
                application,
                db.maintenanceDao()
            )

            val locationProvider = LocationProvider(application.applicationContext)
            val rideSessionRepository = RideSessionRepository(
                db.rideSessionDao(),
                db.fuelLogDao()
            )
            val tripClassifier = TripClassifier()
            val sensorDataManager = SensorDataManager(application.applicationContext) // NEW: Instantiate Sensors

            val rideSessionManager = RideSessionManager(
                locationProvider = locationProvider,
                repository = rideSessionRepository,
                classifier = tripClassifier,
                sensorDataManager = sensorDataManager // NEW: Inject into Manager
            )

            @Suppress("UNCHECKED_CAST")
            return DashboardViewModel(
                application = application,
                sosViewModel = sosViewModel,
                mileageExpenseRepository = mileageExpenseRepository,
                maintenanceRepository = maintenanceRepository,
                sessionManager = rideSessionManager
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}