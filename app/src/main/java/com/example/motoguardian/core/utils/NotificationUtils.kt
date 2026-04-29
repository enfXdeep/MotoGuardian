package com.example.motoguardian.core.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.motoguardian.MainActivity
import com.example.motoguardian.R

object NotificationUtils {

    private const val ODOMETER_REMINDER_CHANNEL_ID = "ODOMETER_REMINDER_CHANNEL"
    private const val SMART_ALERTS_CHANNEL_ID = "motoguardian_smart_alerts"

    const val ODOMETER_REMINDER_NOTIFICATION_ID = 101
    const val MAINTENANCE_NOTIFICATION_ID = 501
    const val LOW_FUEL_NOTIFICATION_ID = 502
    const val STREAK_NOTIFICATION_ID = 503
    const val WEEKLY_SUMMARY_NOTIFICATION_ID = 504
    const val PRICE_ALERT_NOTIFICATION_ID = 505

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // 1. Odometer Channel
            val odometerChannel = NotificationChannel(
                ODOMETER_REMINDER_CHANNEL_ID,
                "Odometer Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily reminders to update your odometer reading."
            }
            notificationManager.createNotificationChannel(odometerChannel)

            // 2. Smart Alerts & Maintenance Channel
            val smartAlertsChannel = NotificationChannel(
                SMART_ALERTS_CHANNEL_ID,
                "Smart Alerts & Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts for vehicle maintenance, fuel insights, and streaks."
            }
            notificationManager.createNotificationChannel(smartAlertsChannel)
        }
    }

    private fun getPendingIntent(context: Context, id: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        return PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun showOdometerReminderNotification(context: Context) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, ODOMETER_REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground) // Replace with a real icon
            .setContentTitle("Update Your Odometer")
            .setContentText("Don't forget to log your bike's current odometer reading today!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(getPendingIntent(context, ODOMETER_REMINDER_NOTIFICATION_ID))
            .setAutoCancel(true)
            .build()
        notificationManager.notify(ODOMETER_REMINDER_NOTIFICATION_ID, notification)
    }

    fun showMaintenanceReminder(context: Context, title: String, message: String) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, SMART_ALERTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(getPendingIntent(context, MAINTENANCE_NOTIFICATION_ID))
            .setAutoCancel(true)
            .build()
        notificationManager.notify(MAINTENANCE_NOTIFICATION_ID, notification)
    }

    fun showLowFuelWarning(context: Context, rangeKm: Int) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, SMART_ALERTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Low Fuel Warning ⛽")
            .setContentText("You have approximately $rangeKm km of range left. Consider refueling soon.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(getPendingIntent(context, LOW_FUEL_NOTIFICATION_ID))
            .setAutoCancel(true)
            .build()
        notificationManager.notify(LOW_FUEL_NOTIFICATION_ID, notification)
    }

    fun showStreakCelebration(context: Context, streak: Int) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, SMART_ALERTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Riding Streak! 🔥")
            .setContentText("Awesome! You've beaten your baseline mileage for $streak fill-ups in a row!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(getPendingIntent(context, STREAK_NOTIFICATION_ID))
            .setAutoCancel(true)
            .build()
        notificationManager.notify(STREAK_NOTIFICATION_ID, notification)
    }

    fun showWeeklySummary(context: Context, distance: Int, spent: Int, avg: Float) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, SMART_ALERTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Weekly Ride Summary 📊")
            .setContentText("You rode $distance km this week, spending ₹$spent with an avg of ${String.format(java.util.Locale.US, "%.1f", avg)} km/l.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(getPendingIntent(context, WEEKLY_SUMMARY_NOTIFICATION_ID))
            .setAutoCancel(true)
            .build()
        notificationManager.notify(WEEKLY_SUMMARY_NOTIFICATION_ID, notification)
    }

    fun showPriceAlertMock(context: Context) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, SMART_ALERTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Fuel Price Alert 📉")
            .setContentText("Fuel prices have slightly dropped in your area. Good time to top up!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(getPendingIntent(context, PRICE_ALERT_NOTIFICATION_ID))
            .setAutoCancel(true)
            .build()
        notificationManager.notify(PRICE_ALERT_NOTIFICATION_ID, notification)
    }
}