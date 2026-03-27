package com.example.motoguardian.core.gamification

import com.example.motoguardian.core.database.entity.FuelLog
import java.util.Calendar
import kotlin.math.abs

object GamificationEngine {

    data class GamificationResult(
        val baselineMileage: Float,
        val currentStreak: Int,
        val bestStreak: Int,
        val monthlyChallenge: MonthlyChallenge,
        val badges: List<Badge>
    )

    data class MonthlyChallenge(
        val targetMileage: Float,
        val currentMonthAvg: Float,
        val progressPercent: Float,
        val isWinning: Boolean
    )

    enum class Badge(val title: String, val icon: String, val description: String) {
        ECO_RIDER("Eco Rider", "🌱", "Month of mileage above baseline"),
        DATA_CHAMPION("Data Champ", "🔍", "Entered detailed logs for 10 consecutive fill-ups"),
        CONSISTENT_RIDER("Consistent", "⚡", "Less than 5% variance across recent tanks"),
        HIGHWAY_HERO("Tourer", "🏆", "Consecutive long-distance tanks above average")
    }

    data class TankStat(
        val mileage: Float,
        val distance: Float,
        val log: FuelLog
    )

    fun calculate(logs: List<FuelLog>): GamificationResult? {
        val fullTanks = logs.filter { it.isFullTank }.sortedBy { it.date }
        if (fullTanks.size < 2) return null

        val tankStats = mutableListOf<TankStat>()
        for (i in 1 until fullTanks.size) {
            val dist = (fullTanks[i].odometerReading - fullTanks[i - 1].odometerReading).toFloat()
            val fuel = fullTanks[i].fuelAdded.toFloat()
            if (dist > 0 && fuel > 0) {
                tankStats.add(TankStat(dist / fuel, dist, fullTanks[i]))
            }
        }

        if (tankStats.isEmpty()) return null

        // 1. Calculate Baseline
        val baselineMileage = tankStats.map { it.mileage }.average().toFloat()

        // 2. Calculate Streaks
        var currentStreak = 0
        for (tank in tankStats.reversed()) {
            if (tank.mileage > baselineMileage) currentStreak++ else break
        }

        var bestStreak = 0
        var tempStreak = 0
        for (tank in tankStats) {
            if (tank.mileage > baselineMileage) {
                tempStreak++
                if (tempStreak > bestStreak) bestStreak = tempStreak
            } else {
                tempStreak = 0
            }
        }

        // 3. Monthly Challenge
        val cal = Calendar.getInstance()
        val currentMonth = cal.get(Calendar.MONTH)
        val currentYear = cal.get(Calendar.YEAR)

        val thisMonthTanks = tankStats.filter {
            cal.time = it.log.date // FIX: Properly assign java.util.Date
            cal.get(Calendar.MONTH) == currentMonth && cal.get(Calendar.YEAR) == currentYear
        }

        val targetMileage = baselineMileage * 1.05f
        val currentMonthAvg = if (thisMonthTanks.isNotEmpty()) thisMonthTanks.map { it.mileage }.average().toFloat() else 0f

        val progress = if (currentMonthAvg == 0f) 0f else ((currentMonthAvg / targetMileage) * 100).coerceIn(0f, 100f)
        val isWinning = currentMonthAvg >= targetMileage

        val monthlyChallenge = MonthlyChallenge(
            targetMileage = targetMileage,
            currentMonthAvg = currentMonthAvg,
            progressPercent = progress,
            isWinning = isWinning
        )

        // 4. Badges Evaluation
        val unlockedBadges = mutableListOf<Badge>()
        val recentTanks = tankStats.takeLast(10)

        if (currentMonthAvg > baselineMileage && thisMonthTanks.isNotEmpty()) {
            unlockedBadges.add(Badge.ECO_RIDER)
        }

        if (fullTanks.size >= 10) {
            val last10Logs = fullTanks.takeLast(10)
            if (last10Logs.all { !it.fuelBrand.isNullOrBlank() || !it.pumpName.isNullOrBlank() }) {
                unlockedBadges.add(Badge.DATA_CHAMPION)
            }
        }

        if (recentTanks.size >= 5) {
            val recentAvg = recentTanks.map { it.mileage }.average().toFloat()
            val maxDeviation = recentTanks.maxOf { abs(it.mileage - recentAvg) }
            if ((maxDeviation / recentAvg) < 0.05f) {
                unlockedBadges.add(Badge.CONSISTENT_RIDER)
            }
        }

        var highwayStreak = 0
        for (tank in tankStats.reversed()) {
            if (tank.distance > 200f && tank.mileage >= baselineMileage) {
                highwayStreak++
            } else {
                break
            }
        }
        if (highwayStreak >= 3) {
            unlockedBadges.add(Badge.HIGHWAY_HERO)
        }

        return GamificationResult(
            baselineMileage = baselineMileage,
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            monthlyChallenge = monthlyChallenge,
            badges = unlockedBadges
        )
    }
}