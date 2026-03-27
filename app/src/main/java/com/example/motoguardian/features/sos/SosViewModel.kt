package com.example.motoguardian.features.sos

import android.app.Application
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motoguardian.core.datastore.EmergencyContactRepository
import com.example.motoguardian.core.services.SosForegroundService
import com.example.motoguardian.core.sensors.DetectionAccuracy
import com.example.motoguardian.core.sensors.SensorCapabilityHelper
import com.example.motoguardian.core.sensors.SensorDataManager
import com.example.motoguardian.core.utils.AudibleAlertPlayer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SosViewModel(application: Application) : AndroidViewModel(application) {

    private val sensorDataManager = SensorDataManager(application.applicationContext)
    private val emergencyContactRepository = EmergencyContactRepository(application.applicationContext)
    private val sensorCapabilityHelper = SensorCapabilityHelper(application.applicationContext)
    private var countdownJob: Job? = null
    private var countdownInitialSeconds = 5 // Default value, will be updated from repository
    private var isFallDetectionEnabled = false

    private val _isCrashDetected = MutableStateFlow(false)
    val isCrashDetected: StateFlow<Boolean> = _isCrashDetected.asStateFlow()

    private val _isCountdownActive = MutableStateFlow(false)
    val isCountdownActive: StateFlow<Boolean> = _isCountdownActive.asStateFlow()

    private val _countdownSeconds = MutableStateFlow(0)
    val countdownSeconds: StateFlow<Int> = _countdownSeconds.asStateFlow()

    private val _sosStatusMessage = MutableStateFlow<String?>(null)
    val sosStatusMessage: StateFlow<String?> = _sosStatusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            emergencyContactRepository.getFallDetectionEnabled().collect {
                isFallDetectionEnabled = it
            }
        }
        viewModelScope.launch {
            emergencyContactRepository.getCrashDetectionTimer().collect { seconds ->
                countdownInitialSeconds = seconds
            }
        }
    }

    fun clearSosStatusMessage() {
        _sosStatusMessage.value = null
    }

    private fun handleCrashDetection() {
        if (!_isCountdownActive.value) { // Only start if not already counting down
            AudibleAlertPlayer.playBeepSequence() // Play the audible alert
            _isCrashDetected.value = true
            _isCountdownActive.value = true
            _countdownSeconds.value = countdownInitialSeconds
            Log.d(TAG, "Crash detected sequence started.")

            countdownJob = viewModelScope.launch {
                for (i in countdownInitialSeconds downTo 0) {
                    _countdownSeconds.value = i
                    if (i == 0) {
                        triggerSosAction()
                        _isCountdownActive.value = false // Countdown finished
                        break
                    }
                    delay(1000)
                }
            }
        } else {
            Log.d(TAG, "Crash detection sequence already active.")
        }
    }

    fun manuallyTriggerSos() {
        Log.d(TAG, "SOS manually triggered by user.")
        _sosStatusMessage.value = null // Clear previous status
        // Cancel any ongoing countdown from sensor detection if user explicitly triggers
        // This ensures a fresh start if the user hits SOS during an automated countdown.
        if (_isCountdownActive.value) {
            countdownJob?.cancel()
            _isCountdownActive.value = false
            _isCrashDetected.value = false // Reset crash detection state as it's a manual trigger
        }
        handleCrashDetection() // This will start the countdown
    }

    private fun triggerSosAction() {
        viewModelScope.launch {
            Log.d(TAG, "Starting SOS Foreground Service...")
            try {
                val intent = Intent(getApplication(), SosForegroundService::class.java)
                ContextCompat.startForegroundService(getApplication(), intent)
                _sosStatusMessage.value = "SOS alerts are being sent in the background."
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SosForegroundService", e)
                _sosStatusMessage.value = "Unable to start SOS service. Please retry."
            }
        }
    }

    fun startMonitoring() {
        // This will now be called explicitly from DashboardViewModel
        if (isFallDetectionEnabled) {
            when (sensorCapabilityHelper.getDetectionAccuracyLevel()) {
                DetectionAccuracy.UNAVAILABLE -> {
                    Log.w(TAG, "Cannot start monitoring: Necessary sensors are unavailable.")
                    _sosStatusMessage.value = "Fall detection is not supported on this device."
                }
                else -> {
                    Log.d(TAG, "Starting sensor monitoring.")
                    countdownJob?.cancel()
                    _isCrashDetected.value = false
                    _isCountdownActive.value = false
                    _sosStatusMessage.value = null
                    sensorDataManager.startListening {
                        handleCrashDetection()
                    }
                }
            }
        }
    }

    fun stopMonitoring() {
        Log.d(TAG, "Stopping sensor monitoring.")
        sensorDataManager.stopListening()
        countdownJob?.cancel()
        _isCrashDetected.value = false
        _isCountdownActive.value = false
    }

    fun cancelSosCountdown() {
        Log.d(TAG, "SOS Countdown cancelled by user.")
        countdownJob?.cancel()
        _isCrashDetected.value = false
        _isCountdownActive.value = false
        _countdownSeconds.value = 0
        _sosStatusMessage.value = "SOS cancelled by user."
    }

    override fun onCleared() {
        super.onCleared()
        Log.d(TAG, "SosViewModel cleared.")
        stopMonitoring()
    }

    internal fun isCrashDetectedForPreview(detected: Boolean) {
        _isCrashDetected.value = detected
    }

    internal fun isCountdownActiveForPreview(active: Boolean, seconds: Int) {
        _isCountdownActive.value = active
        _countdownSeconds.value = seconds
    }

    companion object {
        private const val TAG = "SosViewModel"
    }
}
