package com.example.motoguardian.features.dashboard

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.database.entity.FuelLog
import com.example.motoguardian.core.database.entity.RideSession
import com.example.motoguardian.core.datastore.EmergencyContactRepository
import com.example.motoguardian.core.gamification.GamificationEngine
import com.example.motoguardian.core.health.HealthMonitoringEngine
import com.example.motoguardian.core.repository.GlobalOdometerRepository
import com.example.motoguardian.core.ride.RideDataBridge
import com.example.motoguardian.core.ride.RideSessionManager
import com.example.motoguardian.core.services.FloatingSosService
import com.example.motoguardian.core.services.RideTrackingService
import com.example.motoguardian.features.maintenance.MaintenanceRepository
import com.example.motoguardian.features.mileageexpense.FuelIntelligenceManager
import com.example.motoguardian.features.mileageexpense.MileageExpenseRepository
import com.example.motoguardian.features.sos.SosViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class DashboardViewModel(
    application: Application,
    private val sosViewModel: SosViewModel,
    private val mileageExpenseRepository: MileageExpenseRepository,
    private val maintenanceRepository: MaintenanceRepository,
    private val sessionManager: RideSessionManager
) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val rideSessionDao = db.rideSessionDao()
    private val fuelLogDao = db.fuelLogDao()
    private val maintenanceDao = db.maintenanceDao()

    private val globalOdometerRepository = GlobalOdometerRepository(maintenanceDao)
    private val emergencyContactRepository = EmergencyContactRepository(application.applicationContext)

    val isRideActive: StateFlow<Boolean> = sessionManager.rideState
        .map { it is RideSessionManager.RideState.Active }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isRidePaused: StateFlow<Boolean> = sessionManager.rideState
        .map { it is RideSessionManager.RideState.Paused }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val rideState: StateFlow<RideSessionManager.RideState> = sessionManager.rideState
    val liveRideStats: StateFlow<RideSessionManager.LiveRideStats?> = sessionManager.liveStats

    private var autoEndRideJob: Job? = null
    private var durationUpdateJob: Job? = null

    private val _hasOverlayPermission = MutableStateFlow(false)
    val hasOverlayPermission: StateFlow<Boolean> = _hasOverlayPermission.asStateFlow()

    private val _showGpsWarning = MutableStateFlow(false)
    val showGpsWarning: StateFlow<Boolean> = _showGpsWarning.asStateFlow()

    private val _showBatteryWarning = MutableStateFlow(false)
    val showBatteryWarning: StateFlow<Boolean> = _showBatteryWarning.asStateFlow()

    private val _liveDurationMillis = MutableStateFlow(0L)
    val liveDuration: StateFlow<String> = _liveDurationMillis.map { formatDuration(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "0:00:00")

    // --- FIXED DASHBOARD AVERAGE MILEAGE MATH ---
    val averageMileage: StateFlow<String> = fuelLogDao.getAllFuelLogsWithSession()
        .map { logsWithSession ->
            val validTrips = FuelIntelligenceManager.getValidTrips(logsWithSession)
            val profile = FuelIntelligenceManager.VehicleLearningEngine().learn(validTrips)

            if (profile != null && profile.baselineMileage > 0) {
                String.format(java.util.Locale.US, "%.1f km/l", profile.baselineMileage)
            } else {
                "-- km/l"
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "-- km/l")

    val totalDistance: StateFlow<String> = maintenanceDao.getLatestOdometerReadingFlow()
        .map { if (it != null) String.format(java.util.Locale.US, "%,d km", it.odometer) else "-- km" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "-- km")

    val gamificationState: StateFlow<GamificationEngine.GamificationResult?> = fuelLogDao.getAllFuelLogs()
        .map { logs: List<FuelLog> -> GamificationEngine.calculate(logs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val healthReportState: StateFlow<HealthMonitoringEngine.HealthReport?> = fuelLogDao.getAllFuelLogs()
        .map { logs: List<FuelLog> -> HealthMonitoringEngine.calculate(logs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        viewModelScope.launch {
            sessionManager.liveStats.collect { RideDataBridge.liveStats.value = it }
        }
        viewModelScope.launch {
            sessionManager.rideState.collect {
                RideDataBridge.isRidePaused.value = it is RideSessionManager.RideState.Paused
            }
        }

        // Connect actions for Lock Screen HUD and Floating widgets
        RideDataBridge.pauseRideAction = { pauseRide() }
        RideDataBridge.resumeRideAction = { resumeRide() }
        RideDataBridge.stopRideAction = { stopRide(getApplication()) }
        RideDataBridge.triggerSosAction = { sosViewModel.manuallyTriggerSos() }
    }

    fun checkOverlayPermission() {
        _hasOverlayPermission.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(getApplication())
        } else true
    }

    fun dismissGpsWarning() { _showGpsWarning.value = false }
    fun dismissBatteryWarning() { _showBatteryWarning.value = false }

    fun startRide(context: Context, ignoreGpsWarning: Boolean = false, ignoreBatteryWarning: Boolean = false) {
        checkOverlayPermission()
        if (!hasOverlayPermission.value) return

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        val isGpsEnabled = locationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)
        if (!isGpsEnabled && !ignoreGpsWarning) {
            _showGpsWarning.value = true
            return
        }

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !powerManager.isIgnoringBatteryOptimizations(context.packageName) && !ignoreBatteryWarning) {
            _showBatteryWarning.value = true
            return
        }

        _liveDurationMillis.value = 0L
        durationUpdateJob?.cancel()
        durationUpdateJob = viewModelScope.launch {
            while (true) {
                if (sessionManager.rideState.value is RideSessionManager.RideState.Active) {
                    _liveDurationMillis.value += 1000
                }
                delay(1000)
            }
        }

        sessionManager.startRide()

        // 1. Start the SOS Overlay
        val sosIntent = Intent(context, FloatingSosService::class.java)
        context.startService(sosIntent)

        // 2. Start the Foreground Tracking Service
        val trackingIntent = Intent(context, RideTrackingService::class.java).apply {
            action = RideTrackingService.ACTION_START
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(trackingIntent)
        } else {
            context.startService(trackingIntent)
        }

        startAutoEndRideTimer(context)
        sosViewModel.startMonitoring()
    }

    fun pauseRide() {
        sessionManager.pauseRide()
    }

    fun resumeRide() {
        sessionManager.resumeRide()
    }

    fun stopRide(context: Context) {
        sessionManager.stopRide()
        durationUpdateJob?.cancel()

        // 1. Stop the SOS Overlay
        val sosIntent = Intent(context, FloatingSosService::class.java)
        context.stopService(sosIntent)

        // 2. Stop the Foreground Tracking Service
        val trackingIntent = Intent(context, RideTrackingService::class.java).apply {
            action = RideTrackingService.ACTION_STOP
        }
        context.startService(trackingIntent)

        autoEndRideJob?.cancel()
        sosViewModel.stopMonitoring()
    }

    private fun startAutoEndRideTimer(context: Context) {
        autoEndRideJob?.cancel()
        viewModelScope.launch {
            val autoEndEnabled = emergencyContactRepository.getAutoEndRideEnabled().first()
            if (autoEndEnabled) {
                val timeout = emergencyContactRepository.getAutoEndRideTimeout().first()
                delay(timeout * 60 * 1000L)
                stopRide(context)
            }
        }
    }

    private fun formatDuration(millis: Long): String {
        val hours = TimeUnit.MILLISECONDS.toHours(millis)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(millis) % 60
        return String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    }

    fun saveFinalRideSession(session: RideSession, manualDistanceKm: Float?, newOdometer: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val finalDistance = manualDistanceKm ?: session.distanceKm
            globalOdometerRepository.updateGlobalOdometer(newOdometer, "Ride Completed")
            val updatedSession = session.copy(distanceKm = finalDistance, isSaved = true)
            rideSessionDao.insertRideSession(updatedSession)
            sessionManager.resetState()
        }
    }

    fun dismissRideSummary(session: RideSession) {
        viewModelScope.launch(Dispatchers.IO) {
            val unsavedSession = session.copy(isSaved = false)
            rideSessionDao.insertRideSession(unsavedSession)
            sessionManager.resetState()
        }
    }
}