package com.example.motoguardian.core.health

import com.example.motoguardian.core.database.entity.FuelLog
import java.util.Calendar
import kotlin.math.abs

object HealthMonitoringEngine {

    data class HealthReport(
        val engineHealthScore: Int,
        val engineTrajectory: String,
        val tyreHealthMessage: String?,
        val seasonalInsights: String?
    )

    private data class TripStat(
        val mileage: Float,
        val distance: Float,
        val log: FuelLog,
        val season: Season
    )

    enum class Season {
        WINTER, SUMMER, MONSOON, POST_MONSOON
    }

    private fun getSeason(date: Long): Season {
        val cal = Calendar.getInstance().apply { timeInMillis = date }
        return when (cal.get(Calendar.MONTH)) {
            Calendar.DECEMBER, Calendar.JANUARY, Calendar.FEBRUARY -> Season.WINTER
            Calendar.MARCH, Calendar.APRIL, Calendar.MAY -> Season.SUMMER
            Calendar.JUNE, Calendar.JULY, Calendar.AUGUST -> Season.MONSOON
            else -> Season.POST_MONSOON
        }
    }

    fun calculate(logs: List<FuelLog>): HealthReport? {
        val fullTanks = logs.filter { it.isFullTank }.sortedBy { it.date }
        if (fullTanks.size < 3) return null

        val trips = mutableListOf<TripStat>()
        var totalTrackedDistance = 0.0

        for (i in 1 until fullTanks.size) {
            val dist = (fullTanks[i].odometerReading - fullTanks[i - 1].odometerReading).toFloat()
            val fuel = fullTanks[i].fuelAdded.toFloat()
            if (dist > 0 && fuel > 0) {
                trips.add(TripStat(dist / fuel, dist, fullTanks[i], getSeason(fullTanks[i].date.time)))
                totalTrackedDistance += dist
            }
        }

        if (trips.isEmpty()) return null

        val baselineMileage = trips.map { it.mileage }.average().toFloat()

        // 1. Engine Health Score & Trajectory
        val recentTrips = trips.takeLast(5)
        val recentAvg = recentTrips.map { it.mileage }.average().toFloat()
        val diffPct = ((recentAvg - baselineMileage) / baselineMileage) * 100f

        var score = 100f
        if (diffPct < 0) {
            // Drop score based on efficiency loss (e.g., 10% drop = -25 points)
            score += (diffPct * 2.5f)
        }

        var consecutiveDrops = 0
        for (i in recentTrips.size - 1 downTo 1) {
            if (recentTrips[i].mileage < recentTrips[i - 1].mileage) consecutiveDrops++ else break
        }

        val trajectory = when {
            consecutiveDrops >= 3 -> "Degrading"
            diffPct > 2f -> "Improving"
            diffPct < -5f -> "Needs Attention"
            else -> "Stable"
        }

        // 2. Tyre Health Indicator
        var tyreMsg: String? = null
        // Cross-reference mileage drops with total tracked odometer to estimate tyre wear
        if (totalTrackedDistance > 12000.0 && diffPct < -3f) {
            tyreMsg = "Your tyres are likely contributing to reduced efficiency. With over 12,000 km tracked and a recent ${String.format(java.util.Locale.US, "%.1f", abs(diffPct))}% mileage drop, worn treads create extra drag."
        } else if (totalTrackedDistance > 15000.0) {
            tyreMsg = "Your tyres are nearing their estimated lifespan limit. Consider checking tread depth."
        }

        // 3. Seasonal Health Report
        var seasonalMsg: String? = null
        val seasonalAverages = trips.groupBy { it.season }.mapValues { entry -> entry.value.map { it.mileage }.average().toFloat() }

        if (seasonalAverages.size >= 2) {
            val worstSeason = seasonalAverages.minByOrNull { it.value }
            if (worstSeason != null && worstSeason.value < baselineMileage) {
                val drop = ((baselineMileage - worstSeason.value) / baselineMileage) * 100f
                if (drop >= 3f) {
                    val seasonName = worstSeason.key.name.lowercase().replaceFirstChar { it.uppercase() }.replace("_", " ")
                    seasonalMsg = "Your bike loses ${String.format(java.util.Locale.US, "%.1f", drop)}% mileage in $seasonName season historically."
                }
            }
        }

        return HealthReport(
            engineHealthScore = score.coerceIn(40f, 100f).toInt(),
            engineTrajectory = trajectory,
            tyreHealthMessage = tyreMsg,
            seasonalInsights = seasonalMsg
        )
    }
}