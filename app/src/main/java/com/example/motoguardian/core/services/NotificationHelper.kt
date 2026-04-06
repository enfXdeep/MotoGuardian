package com.example.motoguardian.core.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.motoguardian.MainActivity

object NotificationHelper {

    private const val CHANNEL_ID = "smart_insights_channel"
    private const val CHANNEL_NAME = "Smart Fuel & Ride Insights"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Reminders for low fuel, riding streaks, and weekly summaries."
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun getPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showLowFuelWarning(context: Context, rangeKm: Int) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Low Fuel Alert ⛽")
            .setContentText("Your virtual gauge predicts you only have ${rangeKm}km of range left. Time to refuel!")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(getPendingIntent(context))
            .setAutoCancel(true)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(1001, notification)
    }

    fun showStreakCelebration(context: Context, streak: Int) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.btn_star)
            .setContentTitle("Efficiency Streak! 🔥")
            .setContentText("You've had $streak great tanks in a row! Your smooth riding is paying off. Keep it up!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(getPendingIntent(context))
            .setAutoCancel(true)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(1002, notification)
    }

    fun showWeeklySummary(context: Context, distance: Int, spent: Int, avgMileage: Float) {
        val formattedMileage = String.format(java.util.Locale.US, "%.1f", avgMileage)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_today)
            .setContentTitle("Your Week in Numbers 📊")
            .setContentText("$distance km ridden, ₹$spent spent on fuel, $formattedMileage km/l average. Tap to view details.")
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("Distance: $distance km\nFuel Cost: ₹$spent\nAvg Mileage: $formattedMileage km/l\n\nGreat riding this week! Check your dashboard for more insights."))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(getPendingIntent(context))
            .setAutoCancel(true)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(1003, notification)
    }

    fun showPriceAlertMock(context: Context) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Price Drop Alert 💸")
            .setContentText("A petrol pump near your frequent route just dropped its price. Good time to fill up!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(getPendingIntent(context))
            .setAutoCancel(true)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(1004, notification)
    }
}