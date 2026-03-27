package com.example.motoguardian.core.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SosForegroundService : Service() {

    private lateinit var locationProvider: LocationProvider
    private lateinit var emergencyContactRepository: EmergencyContactRepository

    companion object {
        private const val NOTIFICATION_ID = 2
        private const val CHANNEL_ID = "SosForegroundServiceChannel"
        private const val TAG = "SosForegroundService"
    }

    override fun onCreate() {
        super.onCreate()
        locationProvider = LocationProvider(this)
        emergencyContactRepository = EmergencyContactRepository(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("MotoGuardian SOS")
            .setContentText("Sending SOS alerts...")
            .setSmallIcon(R.drawable.ic_launcher_foreground) // Replace with your app icon
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        Log.d(TAG, "SOS Service started in foreground.")

        // Perform the SMS sending task in a background thread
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
                Log.w(TAG, "SOS Action: No emergency contacts found. Cannot send SMS.")
                // Optionally, you can update the notification to show an error
                stopSelf()
                return@launch
            }

            locationProvider.getCurrentLocation(
                onSuccess = { location ->
                    CoroutineScope(Dispatchers.IO).launch {
                        sendSmsToContacts(contacts, "SOS! MotoGuardian alert.", true, location.latitude, location.longitude)
                        stopSelf()
                    }
                },
                onFailure = { exception ->
                    Log.e(TAG, "SOS Action: Failed to get location - ${exception.message}. Sending SMS without location.")
                    CoroutineScope(Dispatchers.IO).launch {
                        sendSmsToContacts(contacts, "SOS! MotoGuardian alert.", false)
                        stopSelf()
                    }
                }
            )
        }
    }
    
    private suspend fun sendSmsToContacts(
        contacts: Set<String>,
        baseMessage: String,
        locationAvailable: Boolean,
        latitude: Double? = null,
        longitude: Double? = null
    ) {
        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }

        val fullMessage = if (locationAvailable && latitude != null && longitude != null) {
            "$baseMessage Location: https://maps.google.com/?q=$latitude,$longitude"
        } else {
            "$baseMessage Location unavailable."
        }

        contacts.forEach { contact ->
            try {
                smsManager.sendTextMessage(contact, null, fullMessage, null, null)
                Log.i(TAG, "SMS sent successfully to $contact: \"$fullMessage\"")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send SMS to $contact: ${e.message}", e)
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

    override fun onBind(intent: Intent?): IBinder? {
        return null // We don't provide binding, so return null
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "SOS Service destroyed.")
    }
}
