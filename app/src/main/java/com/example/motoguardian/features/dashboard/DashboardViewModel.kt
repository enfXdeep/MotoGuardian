package com.example.motoguardian.features.dashboard

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.database.entity.RideSession
import com.example.motoguardian.core.datastore.EmergencyContactRepository
import com.example.motoguardian.core.gamification.GamificationEngine
import com.example.motoguardian.core.health.HealthMonitoringEngine
import com.example.motoguardian.core.repository.GlobalOdometerRepository
import com.example.motoguardian.core.ride.RideSessionManager
import com.example.motoguardian.core.services.FloatingSosService
import com.example.motoguardian.features.maintenance.MaintenanceRepository
import com.example.motoguardian.features.mileageexpense.MileageExpenseRepository
import com.example.motoguardian.features.sos.SosViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class DashboardViewModel(
    application: Application,
    private val sosViewModel: SosViewModel,
    private val mileageExpenseRepository: MileageExpenseRepository,
    private val maintenanceRepository: MaintenanceRepository,
    val sessionManager: RideSessionManager
) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val globalOdometerRepository = GlobalOdometerRepository(db.maintenanceDao())
    private val emergencyContactRepository = EmergencyContactRepository(application.applicationContext)

    // --- STATE ---
    private val _isRideActive = MutableStateFlow(false)
    val isRideActive: StateFlow<Boolean> = _isRideActive.asStateFlow()

    val rideState = sessionManager.rideState
    val liveRideStats = sessionManager.liveStats

    private var autoEndRideJob: Job? = null
    private var durationUpdateJob: Job? = null

    private val _hasOverlayPermission = MutableStateFlow(false)
    val hasOverlayPermission: StateFlow<Boolean> = _hasOverlayPermission.asStateFlow()

    private val _liveDurationMillis = MutableStateFlow(0L)
    private val _liveDistanceKm = MutableStateFlow(0.0)
    private val _liveAvgSpeedKmh = MutableStateFlow(0.0f)

    val liveDuration: StateFlow<String> = _liveDurationMillis.map { formatDuration(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "0:00:00")

    val liveDistance: StateFlow<String> = _liveDistanceKm.map { String.format(java.util.Locale.US, "%.1f", it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "0.0")

    val liveAvgSpeed: StateFlow<String> = _liveAvgSpeedKmh.map { String.format(java.util.Locale.US, "%.0f", it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "0")

    // --- HEALTH MONITORING ---
    val healthReportState: StateFlow<HealthMonitoringEngine.HealthReport?> = mileageExpenseRepository.getAllFuelLogsStream()
        .map { logs -> HealthMonitoringEngine.calculate(logs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // --- GAMIFICATION ---
    val gamificationState: StateFlow<GamificationEngine.GamificationResult?> = mileageExpenseRepository.getAllFuelLogsStream()
        .map { logs -> GamificationEngine.calculate(logs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val averageMileage: StateFlow<String> = db.fuelLogDao().getAllFuelLogsWithSession()
        .map { logsWithSession ->
            // Pull the True Learned Baseline from the AI Engine
            val profile = com.example.motoguardian.features.mileageexpense.FuelIntelligenceManager
                .AdvancedArchitecture
                .analyze(logsWithSession, 0.0, 14.0)
                .profile

            val baseline = profile?.baselineMileage ?: 0f

            if (baseline > 0f) {
                String.format(java.util.Locale.US, "%.1f km/l", baseline)
            } else {
                // Fallback to the latest log if the AI needs more data to learn
                val fullTankLogs = logsWithSession.map { it.fuelLog }.filter { it.isFullTank }.sortedByDescending { it.date }
                if (fullTankLogs.size >= 2 && fullTankLogs[0].fuelAdded > 0) {
                    val dist = fullTankLogs[0].odometerReading - fullTankLogs[1].odometerReading
                    String.format(java.util.Locale.US, "%.1f km/l", dist / fullTankLogs[0].fuelAdded)
                } else {
                    "-- km/l"
                }
            }
        }
        .stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = "-- km/l")

    val totalDistance: StateFlow<String> = globalOdometerRepository.currentOdometer.map { "$it km" }
        .stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = "-- km")

    private val notificationManager = application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        private const val RIDE_STATUS_CHANNEL_ID = "ride_status_channel"
    }

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(RIDE_STATUS_CHANNEL_ID, "Ride Status", NotificationManager.IMPORTANCE_DEFAULT)
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun checkOverlayPermission() {
        _hasOverlayPermission.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(getApplication())
        } else {
            true
        }
    }

    fun startRide(context: Context) {
        checkOverlayPermission()
        if (hasOverlayPermission.value) {
            _isRideActive.value = true

            _liveDurationMillis.value = 0L
            _liveDistanceKm.value = 0.0
            _liveAvgSpeedKmh.value = 0.0f

            durationUpdateJob?.cancel()
            durationUpdateJob = viewModelScope.launch {
                while (_isRideActive.value) {
                    _liveDurationMillis.value += 1000
                    delay(1000)
                }
            }

            val intent = Intent(context, FloatingSosService::class.java)
            context.startService(intent)
            startAutoEndRideTimer(context)
            showRideStatusNotification("Ride started - SOS active")

            sosViewModel.startMonitoring()
            sessionManager.startRide()
        }
    }

    fun stopRide(context: Context) {
        _isRideActive.value = false
        durationUpdateJob?.cancel()
        val intent = Intent(context, FloatingSosService::class.java)
        context.stopService(intent)
        autoEndRideJob?.cancel()
        showRideStatusNotification("Ride ended - SOS deactivated")

        sosViewModel.stopMonitoring()
        sessionManager.stopRide()
    }

    private fun showRideStatusNotification(message: String) {
        val notification = NotificationCompat.Builder(getApplication(), RIDE_STATUS_CHANNEL_ID)
            .setContentTitle("MotoGuardian")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        notificationManager.notify(1, notification)
    }

    private fun startAutoEndRideTimer(context: Context) {
        autoEndRideJob?.cancel()
        viewModelScope.launch {
            val autoEndRideEnabled = emergencyContactRepository.getAutoEndRideEnabled().first()
            if (autoEndRideEnabled) {
                val timeoutMinutes = emergencyContactRepository.getAutoEndRideTimeout().first()
                delay(timeoutMinutes * 60 * 1000L)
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
            val updatedSession = session.copy(distanceKm = finalDistance)
            db.rideSessionDao().insertRideSession(updatedSession)
            sessionManager.resetState()
        }
    }

    fun dismissRideSummary() {
        sessionManager.resetState()
    }
}