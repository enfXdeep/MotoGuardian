package com.example.motoguardian.core.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.telephony.SmsManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.motoguardian.R
import com.example.motoguardian.core.datastore.EmergencyContactRepository
import com.example.motoguardian.core.location.LocationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SosForegroundService : Service() {

    private lateinit var locationProvider: LocationProvider
    private lateinit var emergencyContactRepository: EmergencyContactRepository

    // Speed passed in via intent extra from SosViewModel
    private var lastKnownSpeedKmh: Float = 0f

    companion object {
        private const val NOTIFICATION_ID = 2
        private const val CHANNEL_ID = "SosForegroundServiceChannel"
        private const val TAG = "SosForegroundService"
        const val EXTRA_SPEED_KMH = "speed_kmh"
    }

    override fun onCreate() {
        super.onCreate()
        locationProvider = LocationProvider(this)
        emergencyContactRepository = EmergencyContactRepository(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastKnownSpeedKmh = intent?.getFloatExtra(EXTRA_SPEED_KMH, 0f) ?: 0f

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("MotoGuardian SOS")
            .setContentText("Sending SOS alerts...")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        Log.d(TAG, "SOS Service started. Speed at incident: $lastKnownSpeedKmh km/h")

        CoroutineScope(Dispatchers.IO).launch {
            triggerSosAction()
        }

        return START_NOT_STICKY
    }

    private fun triggerSosAction() {
        CoroutineScope(Dispatchers.IO).launch {
            Log.d(TAG, "Attempting to trigger SOS action from service...")
            val contacts = emergencyContactRepository.getEmergencyContacts().first()

            if (contacts.isEmpty()) {
                Log.w(TAG, "No emergency contacts found. Cannot send SMS.")
                stopSelf()
                return@launch
            }

            locationProvider.getCurrentLocation(
                onSuccess = { location ->
                    CoroutineScope(Dispatchers.IO).launch {
                        sendSmsToContacts(
                            contacts = contacts,
                            locationAvailable = true,
                            latitude = location.latitude,
                            longitude = location.longitude,
                            speedKmh = lastKnownSpeedKmh
                        )
                        stopSelf()
                    }
                },
                onFailure = { exception ->
                    Log.e(TAG, "Failed to get location: ${exception.message}. Sending without location.")
                    CoroutineScope(Dispatchers.IO).launch {
                        sendSmsToContacts(
                            contacts = contacts,
                            locationAvailable = false,
                            speedKmh = lastKnownSpeedKmh
                        )
                        stopSelf()
                    }
                }
            )
        }
    }

    private suspend fun sendSmsToContacts(
        contacts: Set<String>,
        locationAvailable: Boolean,
        latitude: Double? = null,
        longitude: Double? = null,
        speedKmh: Float = 0f
    ) {
        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }

        // Build a human-readable, informative message
        val timeString = SimpleDateFormat("hh:mm a, dd MMM yyyy", Locale.getDefault())
            .format(Date())

        val speedInfo = if (speedKmh > 0f) {
            "Speed at time of incident: ${speedKmh.toInt()} km/h\n"
        } else {
            ""
        }

        val locationInfo = if (locationAvailable && latitude != null && longitude != null) {
            "Last known location:\nhttps://maps.google.com/?q=$latitude,$longitude"
        } else {
            "Location unavailable."
        }

        val fullMessage = "EMERGENCY: Your contact may have been in a motorcycle accident.\n" +
                "Time: $timeString\n" +
                speedInfo +
                locationInfo + "\n" +
                "This alert was sent automatically by MotoGuardian. " +
                "If this is a false alarm, they will contact you shortly."

        contacts.forEach { contact ->
            var attempts = 0
            var sent = false

            while (attempts < 3 && !sent) {
                try {
                    smsManager.sendTextMessage(contact, null, fullMessage, null, null)
                    Log.i(TAG, "SMS sent to $contact on attempt ${attempts + 1}")
                    sent = true
                } catch (e: Exception) {
                    attempts++
                    Log.e(TAG, "SMS attempt $attempts failed for $contact: ${e.message}")
                    if (attempts < 3) delay(5000L)
                }
            }

            if (!sent) {
                Log.e(TAG, "All 3 SMS attempts failed for $contact")
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "SOS Foreground Service Channel",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "SOS Service destroyed.")
    }
}