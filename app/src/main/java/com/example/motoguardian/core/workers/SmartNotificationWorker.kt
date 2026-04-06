package com.example.motoguardian.core.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.services.NotificationHelper
import com.example.motoguardian.features.mileageexpense.FuelIntelligenceManager
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.concurrent.TimeUnit

class SmartNotificationWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        try {
            val db = AppDatabase.getDatabase(context)
            val prefs = context.getSharedPreferences("moto_smart_notifications", Context.MODE_PRIVATE)

            // Fetch the raw data required for math
            val logsWithSession = db.fuelLogDao().getAllFuelLogsWithSession().first()
            val allLogs = db.fuelLogDao().getAllFuelLogs().first()
            val currentOdoObj = db.maintenanceDao().getLatestOdometerReadingFlow().first()
            val currentOdo = currentOdoObj?.odometer?.toDouble() ?: 0.0

            if (logsWithSession.isEmpty()) return Result.success()

            // 1. FILL-UP REMINDER (VIRTUAL GAUGE)
            val validTrips = FuelIntelligenceManager.getValidTrips(logsWithSession)
            val profile = FuelIntelligenceManager.VehicleLearningEngine().learn(validTrips)
            val baseline = if (profile != null) FuelIntelligenceManager.SegmentedBaselineLearner().learn(validTrips, profile) else null

            // Assume default 14L tank if we don't inject ProfileViewModel here
            val gauge = FuelIntelligenceManager.LiveStateEngine().calculate(currentOdo, 14.0, allLogs, baseline)

            // If under 15% AND we have less than 40km range
            if (gauge.percentage < 15f && gauge.rangeKm in 1..40) {
                val lastLowFuelNotif = prefs.getLong("last_low_fuel_notif", 0)
                // Only warn once every 24 hours to prevent spam
                if (System.currentTimeMillis() - lastLowFuelNotif > TimeUnit.DAYS.toMillis(1)) {
                    NotificationHelper.showLowFuelWarning(context, gauge.rangeKm)
                    prefs.edit().putLong("last_low_fuel_notif", System.currentTimeMillis()).apply()
                }
            }

            // 2. GOOD RIDING STREAK
            if (baseline != null) {
                val streakResult = FuelIntelligenceManager.StreakEngine().calculateStreak(validTrips, baseline)
                val lastNotifiedStreak = prefs.getInt("last_notified_streak", 0)

                // Notify at exact milestones (3, 5, 10 tanks) so we don't spam every single tank
                if (streakResult.currentGoodStreak >= 3 && streakResult.currentGoodStreak != lastNotifiedStreak) {
                    if (streakResult.currentGoodStreak % 2 != 0 || streakResult.currentGoodStreak == 10) {
                        NotificationHelper.showStreakCelebration(context, streakResult.currentGoodStreak)
                        prefs.edit().putInt("last_notified_streak", streakResult.currentGoodStreak).apply()
                    }
                }
            }

            // 3. WEEKLY SUMMARY PUSH (Every Sunday)
            val cal = Calendar.getInstance()
            if (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
                val lastWeeklyNotif = prefs.getLong("last_weekly_notif", 0)
                // Ensure we only fire this once on Sunday
                if (System.currentTimeMillis() - lastWeeklyNotif > TimeUnit.DAYS.toMillis(6)) {
                    // Calculate 7-day stats
                    val sevenDaysAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)

                    val weeklyLogs = allLogs.filter { it.date.time > sevenDaysAgo }
                    val weeklySpent = weeklyLogs.sumOf { it.totalCost ?: 0.0 }.toInt()

                    // We estimate weekly distance by taking max odo in 7 days minus min odo in 7 days
                    val minOdo = weeklyLogs.minByOrNull { it.odometerReading }?.odometerReading ?: currentOdo
                    val maxOdo = weeklyLogs.maxByOrNull { it.odometerReading }?.odometerReading ?: currentOdo
                    val weeklyDistance = (maxOdo - minOdo).toInt()

                    val weeklyAvg = if (weeklyDistance > 0 && weeklyLogs.sumOf{ it.fuelAdded } > 0) {
                        (weeklyDistance / weeklyLogs.sumOf{ it.fuelAdded }).toFloat()
                    } else {
                        profile?.baselineMileage ?: 0f
                    }

                    if (weeklyDistance > 0 || weeklySpent > 0) {
                        NotificationHelper.showWeeklySummary(context, weeklyDistance, weeklySpent, weeklyAvg)
                        prefs.edit().putLong("last_weekly_notif", System.currentTimeMillis()).apply()
                    }
                }
            }

            // 4. PRICE ALERT (Mock Trigger)
            // Simulates a price drop alert randomly 5% of the time the worker runs
            if (Math.random() < 0.05) {
                val lastPriceNotif = prefs.getLong("last_price_notif", 0)
                if (System.currentTimeMillis() - lastPriceNotif > TimeUnit.DAYS.toMillis(3)) {
                    NotificationHelper.showPriceAlertMock(context)
                    prefs.edit().putLong("last_price_notif", System.currentTimeMillis()).apply()
                }
            }

            return Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            return Result.retry()
        }
    }
}