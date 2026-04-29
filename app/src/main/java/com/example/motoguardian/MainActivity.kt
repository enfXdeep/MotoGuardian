package com.example.motoguardian

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.motoguardian.core.utils.NotificationUtils
import com.example.motoguardian.core.workers.SmartNotificationWorker
import com.example.motoguardian.features.sos.SosViewModel
import com.example.motoguardian.navigation.AppNavHost
import com.example.motoguardian.ui.theme.MotoGuardianTheme
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.TimeUnit

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val sosViewModel: SosViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Create the Notification Channel for Smart Insights
        NotificationUtils.createNotificationChannels(this)

        // 2. Request Notification Permissions for Android 13+ (TIRAMISU)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        // 3. Schedule the Smart Background Worker to run every 12 hours
        scheduleSmartNotifications()

        enableEdgeToEdge()
        setContent {
            MotoGuardianTheme {
                AppNavHost(sosViewModel = sosViewModel)
            }
        }
        handleIntent(intent)
    }

    private fun scheduleSmartNotifications() {
        val workRequest = PeriodicWorkRequestBuilder<SmartNotificationWorker>(12, TimeUnit.HOURS)
            .setInitialDelay(15, TimeUnit.MINUTES) // Delay so it doesn't bog down app launch
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "SmartNotificationsWorker",
            ExistingPeriodicWorkPolicy.KEEP, // KEEP ensures we don't reset the timer if it's already scheduled
            workRequest
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        if (intent.action == "com.example.motoguardian.ACTION_TRIGGER_SOS") {
            sosViewModel.manuallyTriggerSos()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // The user pressed the Home button! If a ride is active, show the floating pill over Maps!
        if (com.example.motoguardian.core.ride.RideDataBridge.liveStats.value != null) {
            startService(Intent(this, com.example.motoguardian.core.services.FloatingDashboardService::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        // The user returned to the app, kill the floating pill so it doesn't duplicate the UI
        stopService(Intent(this, com.example.motoguardian.core.services.FloatingDashboardService::class.java))
    }
}