package com.example.motoguardian.core.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.utils.NotificationUtils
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

            // --- 0. MAINTENANCE REMINDER ENGINE (BULLETPROOF SQLITE QUERY) ---
            // Bypassing the DAO method guessing by querying the SQLite DB directly.
            val dueTaskNames = mutableListOf<String>()
            try {
                val cursor = db.query("SELECT * FROM maintenance_tasks", null)
                cursor.use { c ->
                    val nameIdx = c.getColumnIndex("name")
                    val intervalKmIdx = c.getColumnIndex("intervalKilometers")
                    val fallbackKmIdx = c.getColumnIndex("intervalKm")
                    val lastOdoIdx = c.getColumnIndex("lastCompletedOdometer")
                    val dateIntervalIdx = c.getColumnIndex("dateInterval")
                    val lastDateIdx = c.getColumnIndex("lastCompletedDate")

                    while (c.moveToNext()) {
                        val name = if (nameIdx != -1) c.getString(nameIdx) else "Task"

                        var isMileageDue = false
                        var isTimeDue = false

                        // Check Mileage
                        val intKm = when {
                            intervalKmIdx != -1 -> c.getInt(intervalKmIdx)
                            fallbackKmIdx != -1 -> c.getInt(fallbackKmIdx)
                            else -> 0
                        }
                        val lastOdo = if (lastOdoIdx != -1) c.getInt(lastOdoIdx) else 0

                        if (intKm > 0) {
                            val nextDueOdo = lastOdo + intKm
                            if ((nextDueOdo - currentOdo) <= 100) { // Alert if within 100km of being due
                                isMileageDue = true
                            }
                        }

                        // Check Time
                        val intDays = if (dateIntervalIdx != -1) c.getInt(dateIntervalIdx) else 0
                        val lastDate = if (lastDateIdx != -1 && !c.isNull(lastDateIdx)) c.getLong(lastDateIdx) else 0L

                        if (intDays > 0 && lastDate > 0L) {
                            val cal = Calendar.getInstance()
                            cal.timeInMillis = lastDate
                            cal.add(Calendar.DAY_OF_YEAR, intDays)
                            val dueDate = cal.time

                            // Alert if the due date is within the next 3 days or already passed
                            val threeDaysFromNow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 3) }.time
                            if (dueDate.before(threeDaysFromNow)) {
                                isTimeDue = true
                            }
                        }

                        if (isMileageDue || isTimeDue) {
                            dueTaskNames.add(name)
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            // If we found due tasks, fire the native Push Notification
            if (dueTaskNames.isNotEmpty()) {
                val taskNamesStr = dueTaskNames.take(2).joinToString(", ")
                val moreText = if (dueTaskNames.size > 2) " and ${dueTaskNames.size - 2} more" else ""
                val message = "Time to check your $taskNamesStr$moreText!"

                // Prevent spamming maintenance notifications (once a day maximum)
                val lastMaintNotif = prefs.getLong("last_maint_notif", 0)
                if (System.currentTimeMillis() - lastMaintNotif > TimeUnit.DAYS.toMillis(1)) {
                    NotificationUtils.showMaintenanceReminder(context, "Maintenance Due \uD83D\uDD27", message)
                    prefs.edit().putLong("last_maint_notif", System.currentTimeMillis()).apply()
                }
            }

            // Guard against empty logs for the rest of the analytics
            if (logsWithSession.isEmpty()) return Result.success()

            // 1. FILL-UP REMINDER (VIRTUAL GAUGE)
            val validTrips = FuelIntelligenceManager.getValidTrips(logsWithSession)
            val profile = FuelIntelligenceManager.VehicleLearningEngine().learn(validTrips)
            val baseline = if (profile != null) FuelIntelligenceManager.SegmentedBaselineLearner().learn(validTrips, profile) else null

            // Assume default 14L tank
            val gauge = FuelIntelligenceManager.LiveStateEngine().calculate(currentOdo, 14.0, allLogs, baseline)

            // If under 15% AND we have less than 40km range
            if (gauge.percentage < 15f && gauge.rangeKm in 1..40) {
                val lastLowFuelNotif = prefs.getLong("last_low_fuel_notif", 0)
                // Only warn once every 24 hours to prevent spam
                if (System.currentTimeMillis() - lastLowFuelNotif > TimeUnit.DAYS.toMillis(1)) {
                    NotificationUtils.showLowFuelWarning(context, gauge.rangeKm)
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
                        NotificationUtils.showStreakCelebration(context, streakResult.currentGoodStreak)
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
                        NotificationUtils.showWeeklySummary(context, weeklyDistance, weeklySpent, weeklyAvg)
                        prefs.edit().putLong("last_weekly_notif", System.currentTimeMillis()).apply()
                    }
                }
            }

            // 4. PRICE ALERT (Mock Trigger)
            // Simulates a price drop alert randomly 5% of the time the worker runs
            if (Math.random() < 0.05) {
                val lastPriceNotif = prefs.getLong("last_price_notif", 0)
                if (System.currentTimeMillis() - lastPriceNotif > TimeUnit.DAYS.toMillis(3)) {
                    NotificationUtils.showPriceAlertMock(context)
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