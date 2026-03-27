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
    const val ODOMETER_REMINDER_NOTIFICATION_ID = 101

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val odometerChannel = NotificationChannel(
                ODOMETER_REMINDER_CHANNEL_ID,
                "Odometer Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily reminders to update your odometer reading."
            }

            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(odometerChannel)
        }
    }

    fun showOdometerReminderNotification(context: Context) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent: PendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val notification = NotificationCompat.Builder(context, ODOMETER_REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground) // Replace with a real icon
            .setContentTitle("Update Your Odometer")
            .setContentText("Don\'t forget to log your bike\'s current odometer reading today!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(ODOMETER_REMINDER_NOTIFICATION_ID, notification)
    }
}