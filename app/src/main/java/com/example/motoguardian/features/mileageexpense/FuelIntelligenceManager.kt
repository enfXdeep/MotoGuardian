package com.example.motoguardian.features.mileageexpense

import com.example.motoguardian.core.database.entity.FuelLog
import com.example.motoguardian.core.database.entity.FuelLogWithSession
import com.example.motoguardian.core.ride.TripProfile
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.PriorityQueue
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

object FuelIntelligenceManager {

    private const val MIN_VALID_MILEAGE_KPL = 2f
    private const val MAX_VALID_MILEAGE_KPL = 150f
    private const val MIN_PETROL_DENSITY_KGM3 = 720.0
    private const val MAX_PETROL_DENSITY_KGM3 = 775.0
    private const val EWMA_ALPHA = 0.3f
    private const val SIGNIFICANT_DIFF_THRESHOLD_PCT = 7f
    private const val MAX_PLAUSIBLE_KM_PER_DAY = 1000.0

    data class FuelStats(
        val lastMileage: Float = 0f,
        val avg7Day: Float = 0f,
        val avg15Day: Float = 0f,
        val avg30Day: Float = 0f,
        val trend7Day: Float = 0f,
        val isTrendPositive: Boolean = true
    )

    private fun calculateWindowedMileage(logs: List<FuelLog>, days: Int): Float? {
        val calendar = Calendar.getInstance()
        calendar.add(Calendar.DAY_OF_YEAR, -days)
        val cutoffDate = calendar.time

        val sortedLogs = logs.sortedByDescending { it.date }
        var totalDistance = 0.0
        var totalFuel = 0.0

        for (i in 0 until sortedLogs.size - 1) {
            val currentLog = sortedLogs[i]
            val previousLog = sortedLogs[i + 1]

            if (currentLog.isFullTank && currentLog.date.after(cutoffDate)) {
                val distance = currentLog.odometerReading - previousLog.odometerReading
                if (distance > 0 && currentLog.fuelAdded > 0) {
                    totalDistance += distance
                    totalFuel += currentLog.fuelAdded
                }
            }
        }

        return if (totalFuel > 0) (totalDistance / totalFuel).toFloat() else null
    }

    fun calculateDashboardStats(allLogs: List<FuelLog>): FuelStats {
        val sortedLogs = allLogs.filter { it.isFullTank }.sortedByDescending { it.date }

        var lastMileage = 0f
        if (sortedLogs.size >= 2) {
            val lastLog = sortedLogs[0]
            val prevLog = sortedLogs[1]
            val distance = lastLog.odometerReading - prevLog.odometerReading
            if (distance > 0 && lastLog.fuelAdded > 0) {
                lastMileage = (distance / lastLog.fuelAdded).toFloat()
            }
        }

        val avg7 = calculateWindowedMileage(allLogs, 7) ?: 0f
        val avg15 = calculateWindowedMileage(allLogs, 15) ?: 0f
        val avg30 = calculateWindowedMileage(allLogs, 30) ?: 0f

        val trendRaw = if (avg30 > 0) ((avg7 - avg30) / avg30) * 100 else 0f

        return FuelStats(
            lastMileage = lastMileage,
            avg7Day = avg7,
            avg15Day = avg15,
            avg30Day = avg30,
            trend7Day = abs(trendRaw),
            isTrendPositive = trendRaw >= 0
        )
    }

    fun calculateVirtualGauge(currentOdo: Double, tankCapacity: Double, allLogs: List<FuelLog>, avgMileage: Float): Triple<Double, Double, Double> {
        val validMileage = if (avgMileage > 0) avgMileage else 40f
        val safeCapacity = if (tankCapacity > 0) tankCapacity else 14.0
        val sortedLogs = allLogs.sortedByDescending { it.date }
        val anchorLog = sortedLogs.find { it.isFullTank }
        var estimatedFuelRemaining = 0.0

        if (anchorLog != null) {
            val distanceSinceAnchor = (currentOdo - anchorLog.odometerReading).coerceAtLeast(0.0)
            val fuelConsumed = distanceSinceAnchor / validMileage
            val partialsSinceAnchor = sortedLogs.filter { it.date.time > anchorLog.date.time && !it.isFullTank }.sumOf { it.fuelAdded }
            estimatedFuelRemaining = safeCapacity - fuelConsumed + partialsSinceAnchor
        } else {
            val firstLog = sortedLogs.lastOrNull()
            if (firstLog != null) {
                val totalFuelAdded = sortedLogs.sumOf { it.fuelAdded }
                val distanceSinceStart = (currentOdo - firstLog.odometerReading).coerceAtLeast(0.0)
                val fuelConsumed = distanceSinceStart / validMileage
                estimatedFuelRemaining = totalFuelAdded - fuelConsumed
            }
        }

        estimatedFuelRemaining = estimatedFuelRemaining.coerceIn(0.0, safeCapacity)
        val rangeRemaining = estimatedFuelRemaining * validMileage
        val percentage = (estimatedFuelRemaining / safeCapacity) * 100

        return Triple(estimatedFuelRemaining, rangeRemaining, percentage)
    }

    // =========================================================================
    // ADVANCED ARCHITECTURE: SELF-LEARNING FUEL ANALYTICS
    // =========================================================================

    // Ordered by Priority (Lower ordinal = higher priority in queue)
    enum class Severity {
        SUMMARY, CELEBRATE, DANGER, WARNING, SUGGEST, GOOD, INFO, OBSERVE
    }

    enum class Season {
        WINTER, SUMMER, MONSOON, POST_MONSOON
    }

    data class SmartInsight(
        val title: String,
        val message: String,
        val severity: Severity,
        val confidence: Float
    ) : Comparable<SmartInsight> {
        override fun compareTo(other: SmartInsight): Int {
            return this.severity.ordinal.compareTo(other.severity.ordinal)
        }
    }

    // --- Gamification Streak Result ---
    data class StreakResult(
        val currentGoodStreak: Int,
        val bestEverStreak: Int,
        val isNewRecord: Boolean,
        val currentBadStreak: Int,
        val justBrokenStreak: Int
    )

    // --- NEW: Eco-Savings Wallet Result ---
    data class EcoSavingsResult(
        val totalSavedLiters: Float,
        val totalSavedMoney: Float,
        val isPositive: Boolean
    )

    data class VehicleLearningProfile(
        val baselineMileage: Float,
        val mileageStdDev: Float,
        val averageTripDistance: Float,
        val fuelConsumptionRate: Float,
        val totalTanks: Int
    )

    data class SegmentedBaseline(
        val overallEwma: Float,
        val overallStdDev: Float,
        val cityEwma: Float,
        val cityStdDev: Float,
        val highwayEwma: Float,
        val highwayStdDev: Float,
        val cityTripCount: Int,
        val highwayTripCount: Int
    ) {
        fun baselineFor(profile: TripProfile): Float = when {
            profile.isHighwayType && highwayTripCount >= 5 -> highwayEwma
            profile.isCityType && cityTripCount >= 5 -> cityEwma
            else -> overallEwma
        }
        fun stdDevFor(profile: TripProfile): Float = when {
            profile.isHighwayType && highwayTripCount >= 5 -> highwayStdDev
            profile.isCityType && cityTripCount >= 5 -> cityStdDev
            else -> overallStdDev
        }
    }

    data class PumpStats(
        val pumpName: String,
        val brand: String?,
        val totalVisits: Int,
        val avgMileage: Float,
        val avgDensity: Float,
        val trustScore: Float
    )

    data class ValidTrip(
        val date: Date,
        val distance: Double,
        val fuel: Double,
        val mileage: Float,
        val costPerLitre: Float, // NEW: Needed to calculate financial savings!
        val pumpName: String?,
        val brand: String?,
        val type: String?,
        val density: Double?,
        val season: Season,
        val tripProfile: TripProfile = TripProfile.UNKNOWN
    )

    private fun getSeasonFromDate(date: Date): Season {
        val cal = Calendar.getInstance()
        cal.time = date
        return when (cal.get(Calendar.MONTH)) {
            Calendar.DECEMBER, Calendar.JANUARY, Calendar.FEBRUARY -> Season.WINTER
            Calendar.MARCH, Calendar.APRIL, Calendar.MAY -> Season.SUMMER
            Calendar.JUNE, Calendar.JULY, Calendar.AUGUST -> Season.MONSOON
            else -> Season.POST_MONSOON
        }
    }

    fun getValidTrips(logsWithSession: List<FuelLogWithSession>): List<ValidTrip> {
        val trips = mutableListOf<ValidTrip>()
        val sortedAsc = logsWithSession.sortedBy { it.fuelLog.date }
        for (i in 1 until sortedAsc.size) {
            val prev = sortedAsc[i - 1].fuelLog
            val curr = sortedAsc[i].fuelLog
            val session = sortedAsc[i].rideSession
            if (curr.isFullTank) {
                val distance = curr.odometerReading - prev.odometerReading
                val fuel = curr.fuelAdded
                val daysBetween = TimeUnit.MILLISECONDS.toDays(curr.date.time - prev.date.time)
                if (distance < 0 || (daysBetween > 0 && distance / daysBetween > MAX_PLAUSIBLE_KM_PER_DAY)) {
                    continue
                }
                if (distance > 0 && fuel > 0) {
                    val mileage = (distance / fuel).toFloat()
                    if (mileage in MIN_VALID_MILEAGE_KPL..MAX_VALID_MILEAGE_KPL) {

                        // Extract fuel cost from the log that powered the trip
                        val costPerLitre = prev.costPerLiter?.toFloat()
                            ?: if (prev.totalCost != null && prev.fuelAdded > 0) (prev.totalCost / prev.fuelAdded).toFloat() else 0f

                        val tripProfile = session?.let {
                            try { TripProfile.valueOf(it.tripProfile) }
                            catch (e: IllegalArgumentException) { TripProfile.UNKNOWN }
                        } ?: TripProfile.UNKNOWN

                        trips.add(
                            ValidTrip(
                                date = curr.date,
                                distance = distance,
                                fuel = fuel,
                                mileage = mileage,
                                costPerLitre = costPerLitre,
                                pumpName = prev.pumpName,
                                brand = prev.fuelBrand,
                                type = prev.fuelType,
                                density = prev.fuelDensity,
                                season = getSeasonFromDate(curr.date),
                                tripProfile = tripProfile
                            )
                        )
                    }
                }
            }
        }
        return trips
    }

    class VehicleLearningEngine(private val alpha: Float = EWMA_ALPHA) {
        fun learn(trips: List<ValidTrip>): VehicleLearningProfile? {
            if (trips.isEmpty()) return null

            var ewma = trips.first().mileage
            var totalDistance = 0.0
            var totalFuel = 0.0
            val mileages = mutableListOf<Float>()

            for (trip in trips) {
                ewma = (alpha * trip.mileage) + ((1 - alpha) * ewma)
                totalDistance += trip.distance
                totalFuel += trip.fuel
                mileages.add(trip.mileage)
            }

            val variance = if (trips.size > 1) {
                mileages.sumOf { (it - ewma).toDouble().pow(2) } / trips.size
            } else 0.0
            val stdDev = sqrt(variance).toFloat()

            return VehicleLearningProfile(
                baselineMileage = ewma,
                mileageStdDev = stdDev,
                averageTripDistance = (totalDistance / trips.size).toFloat(),
                fuelConsumptionRate = if (totalDistance > 0) (totalFuel / totalDistance).toFloat() else 0f,
                totalTanks = trips.size
            )
        }
    }

    class SegmentedBaselineLearner(private val alpha: Float = EWMA_ALPHA) {
        fun learn(trips: List<ValidTrip>, overallProfile: VehicleLearningProfile): SegmentedBaseline {
            val cityTrips = trips.filter { it.tripProfile.isCityType && it.tripProfile.isReliableForBaseline }
            val highwayTrips = trips.filter { it.tripProfile.isHighwayType && it.tripProfile.isReliableForBaseline }

            fun computeEwmaAndStdDev(subTrips: List<ValidTrip>, seed: Float): Pair<Float, Float> {
                if (subTrips.isEmpty()) return Pair(seed, overallProfile.mileageStdDev)
                var ewma = subTrips.first().mileage
                for (trip in subTrips) {
                    ewma = (alpha * trip.mileage) + ((1 - alpha) * ewma)
                }
                val variance = subTrips.map { (it.mileage - ewma).toDouble().pow(2) }.average()
                return Pair(ewma, sqrt(variance).toFloat())
            }

            val (cityEwma, cityStdDev) = computeEwmaAndStdDev(cityTrips, overallProfile.baselineMileage)
            val (highwayEwma, highwayStdDev) = computeEwmaAndStdDev(highwayTrips, overallProfile.baselineMileage)

            return SegmentedBaseline(
                overallEwma = overallProfile.baselineMileage,
                overallStdDev = overallProfile.mileageStdDev,
                cityEwma = cityEwma,
                cityStdDev = cityStdDev,
                highwayEwma = highwayEwma,
                highwayStdDev = highwayStdDev,
                cityTripCount = cityTrips.size,
                highwayTripCount = highwayTrips.size
            )
        }
    }

    class TankSummaryEngine {
        fun analyze(trips: List<ValidTrip>): SmartInsight? {
            if (trips.isEmpty()) return null
            val current = trips.last()
            val previous = if (trips.size >= 2) trips[trips.size - 2] else null

            if (previous == null) {
                return SmartInsight(
                    title = "Tank Summary",
                    message = "This tank: ${String.format(Locale.US, "%.1f", current.mileage)} km/l\nNeed one more fill-up to compare with your last tank.",
                    severity = Severity.SUMMARY,
                    confidence = 1.0f
                )
            }

            val diff = current.mileage - previous.mileage
            val diffPct = (diff / previous.mileage) * 100

            val diffSign = if (diff > 0) "+" else ""
            val diffPctSign = if (diffPct > 0) "+" else ""
            val arrow = if (diff > 0) "↑" else if (diff < 0) "↓" else "→"

            val level1 = "This tank    → ${String.format(Locale.US, "%.1f", current.mileage)} km/l\n" +
                    "Last tank    → ${String.format(Locale.US, "%.1f", previous.mileage)} km/l\n" +
                    "Change       → $diffSign${String.format(Locale.US, "%.1f", diff)} km/l ($diffPctSign${String.format(Locale.US, "%.1f", diffPct)}%) $arrow"

            val level2 = when {
                diffPct >= 5f -> "Great tank! Your best in a while."
                diffPct >= 1f -> "Slight improvement from last fill-up."
                diffPct > -1f -> "Consistent with your last tank."
                diffPct > -5f -> "Tiny dip from last tank. Nothing serious."
                diffPct > -10f -> "Noticeable drop. Worth keeping an eye on."
                else -> "Significant drop. Something may need attention."
            }

            val dipsCount = countConsecutiveDips(trips)
            val level3 = when {
                diffPct < -1f && !current.pumpName.isNullOrBlank() && current.pumpName == previous.pumpName ->
                    "Same pump as last time. Fuel quality may vary batch to batch."
                diffPct < -1f && !current.pumpName.isNullOrBlank() && current.pumpName != previous.pumpName ->
                    "New pump this fill-up. Could be a factor in the change."
                diffPct < -1f && current.density == null ->
                    "Try recording fuel density next time for better insight."
                dipsCount == 2 ->
                    "Second dip in a row. Quick tyre pressure check can recover 2-3% mileage."
                dipsCount >= 3 ->
                    "Three consecutive dips. Consider checking air filter or chain lubrication."
                diffPct >= 1f ->
                    "Keep riding the same way for consistent results."
                else -> ""
            }

            val fullMessage = buildString {
                append(level1)
                append("\n\n")
                append(level2)
                if (level3.isNotEmpty()) {
                    append("\n")
                    append(level3)
                }
            }

            return SmartInsight(
                title = "Tank Summary",
                message = fullMessage.trim(),
                severity = Severity.SUMMARY,
                confidence = 1.0f
            )
        }

        private fun countConsecutiveDips(trips: List<ValidTrip>): Int {
            var count = 0
            for (i in trips.size - 1 downTo 1) {
                if (trips[i].mileage < trips[i - 1].mileage) {
                    count++
                } else {
                    break
                }
            }
            return count
        }
    }

    class TripContextEngine {
        fun analyze(currentTrip: ValidTrip, baseline: SegmentedBaseline): SmartInsight? {
            val profile = currentTrip.tripProfile
            if (profile == TripProfile.UNKNOWN || profile == TripProfile.SHORT_ERRAND) return null

            val mileage = currentTrip.mileage

            return when {
                profile.isHighwayType -> {
                    val cityEwma = baseline.cityEwma
                    if (cityEwma > 5f) {
                        val diff = ((mileage - cityEwma) / cityEwma) * 100
                        val diffText = if (diff > 0) "${String.format(Locale.US, "%.0f", diff)}% better" else "${String.format(Locale.US, "%.0f", abs(diff))}% lower"
                        SmartInsight(
                            title = "🛣️ Highway Ride",
                            message = "You got ${String.format(Locale.US, "%.1f", mileage)} km/l on this tank.\nThat's $diffText than your city average of ${String.format(Locale.US, "%.1f", cityEwma)} km/l.\nHighway riding naturally gives better mileage — open roads, steady throttle, less braking.",
                            severity = Severity.INFO,
                            confidence = 1.0f
                        )
                    } else null
                }
                profile.isCityType -> {
                    val highwayEwma = baseline.highwayEwma
                    if (highwayEwma > 5f) {
                        val diff = ((highwayEwma - mileage) / highwayEwma) * 100
                        val diffText = if (diff > 0) "${String.format(Locale.US, "%.0f", diff)}% lower" else "${String.format(Locale.US, "%.0f", abs(diff))}% better"
                        SmartInsight(
                            title = "🏙️ City Ride",
                            message = "You got ${String.format(Locale.US, "%.1f", mileage)} km/l on this tank.\nThat's $diffText than your highway average of ${String.format(Locale.US, "%.1f", highwayEwma)} km/l.\nCompletely normal for city traffic — frequent stops and starts burn more fuel.",
                            severity = Severity.INFO,
                            confidence = 1.0f
                        )
                    } else null
                }
                profile == TripProfile.MIXED -> {
                    val overallEwma = baseline.overallEwma
                    if (overallEwma > 5f) {
                        SmartInsight(
                            title = "🔀 Mixed Ride",
                            message = "You got ${String.format(Locale.US, "%.1f", mileage)} km/l — right in line with your overall average of ${String.format(Locale.US, "%.1f", overallEwma)} km/l.\nBalanced city and highway riding.",
                            severity = Severity.INFO,
                            confidence = 1.0f
                        )
                    } else null
                }
                else -> null
            }
        }
    }

    class StreakEngine {

        fun calculateStreak(trips: List<ValidTrip>, baseline: SegmentedBaseline): StreakResult {
            var bestStreak = 0
            var currentStreak = 0
            var badStreak = 0
            var justBroken = 0

            var tempStreak = 0
            for (i in trips.indices) {
                val trip = trips[i]
                if (trip.tripProfile == TripProfile.SHORT_ERRAND) continue

                val correctBaseline = baseline.baselineFor(trip.tripProfile)
                if (trip.mileage >= correctBaseline) {
                    tempStreak++
                    bestStreak = maxOf(bestStreak, tempStreak)
                } else {
                    if (i == trips.size - 1 && tempStreak > 0) {
                        justBroken = tempStreak
                    }
                    tempStreak = 0
                }
            }
            currentStreak = tempStreak

            // Calculate Bad Streak
            for (i in trips.size - 1 downTo 0) {
                val trip = trips[i]
                if (trip.tripProfile == TripProfile.SHORT_ERRAND) continue
                val correctBaseline = baseline.baselineFor(trip.tripProfile)
                if (trip.mileage < correctBaseline) {
                    badStreak++
                } else {
                    break
                }
            }

            return StreakResult(
                currentGoodStreak = currentStreak,
                bestEverStreak = bestStreak,
                isNewRecord = (currentStreak == bestStreak) && (currentStreak >= 2),
                currentBadStreak = badStreak,
                justBrokenStreak = justBroken
            )
        }

        fun analyze(trips: List<ValidTrip>, baseline: SegmentedBaseline, confidence: Float): SmartInsight? {
            if (trips.isEmpty()) return null
            val result = calculateStreak(trips, baseline)

            return when {
                result.currentGoodStreak >= 2 && result.isNewRecord -> SmartInsight(
                    title = "🏆 New Record!",
                    message = "${result.currentGoodStreak} tanks in a row above your average.\nYour previous best was ${result.bestEverStreak - 1}.",
                    severity = Severity.CELEBRATE,
                    confidence = confidence
                )
                result.currentGoodStreak >= 2 -> SmartInsight(
                    title = "🔥 ${result.currentGoodStreak} Tank Streak!",
                    message = "Your last ${result.currentGoodStreak} fill-ups have been above your average. Keep riding the same way.\nBest ever streak: ${result.bestEverStreak} tanks",
                    severity = Severity.CELEBRATE,
                    confidence = confidence
                )
                result.currentGoodStreak == 1 -> SmartInsight(
                    title = "Streak Started \uD83D\uDE80",
                    message = "Your streak starts here. Add more fill-ups to see your pattern.",
                    severity = Severity.OBSERVE,
                    confidence = confidence
                )
                result.justBrokenStreak >= 3 -> SmartInsight(
                    title = "Streak Ended",
                    message = "Streak ended at ${result.justBrokenStreak} tanks. No worries — your average is still strong. Start a new one with your next fill-up.",
                    severity = Severity.OBSERVE,
                    confidence = confidence
                )
                result.currentBadStreak >= 3 -> SmartInsight(
                    title = "Negative Mileage Streak",
                    message = "${result.currentBadStreak} tanks below your average. Small things like tyre pressure or chain lube can turn this around quickly.",
                    severity = Severity.SUGGEST,
                    confidence = confidence
                )
                else -> null
            }
        }
    }

    class SmartAdviceEngine {
        fun analyze(
            trips: List<ValidTrip>,
            baseline: SegmentedBaseline,
            overdueItems: List<String>,
            recentItems: List<String>
        ): SmartInsight? {
            if (trips.size < 2) return null
            val currentTrip = trips.last()
            val previousTrip = trips[trips.size - 2]

            val relevantBaseline = baseline.baselineFor(currentTrip.tripProfile)
            val dropPct = ((relevantBaseline - currentTrip.mileage) / relevantBaseline) * 100

            if (dropPct < 0.5f) return null

            var consecutiveDrops = 0
            for (i in trips.size - 1 downTo 1) {
                if (trips[i].mileage < trips[i - 1].mileage) {
                    consecutiveDrops++
                } else break
            }

            val samePump = !currentTrip.pumpName.isNullOrBlank() && currentTrip.pumpName == previousTrip.pumpName
            val diffPctFormatted = String.format(Locale.US, "%.1f", dropPct)
            val title = "Mileage Tip \uD83D\uDCA1"

            if (overdueItems.isNotEmpty() && dropPct > 2f) {
                return SmartInsight(
                    title,
                    "📉 Noticeable drop — down $diffPctFormatted% from your average.\nYour ${overdueItems.first()} is overdue for maintenance.\nThis is the most likely cause at this mileage. A quick service can restore your efficiency.",
                    Severity.SUGGEST, 1.0f
                )
            }
            if (recentItems.isNotEmpty() && dropPct < 4f) {
                return SmartInsight(
                    title,
                    "📉 Small dip — down $diffPctFormatted% this tank.\nYou recently serviced your ${recentItems.first()}.\nFresh parts or oil sometimes take 1-2 tanks to fully settle. Keep an eye on the next fill-up.",
                    Severity.SUGGEST, 1.0f
                )
            }

            if (consecutiveDrops >= 3) {
                return SmartInsight(
                    title,
                    "📉 Third dip in a row — down $diffPctFormatted% this tank.\nThree consecutive dips usually point to mechanical drag.\nConsider checking your air filter or chain lubrication.",
                    Severity.SUGGEST, 1.0f
                )
            }
            if (consecutiveDrops == 2) {
                return SmartInsight(
                    title,
                    "📉 Second dip in a row — down $diffPctFormatted% this tank.\nTwo things worth checking:\n→ Tyre pressure (free, 2 min)\n→ Chain lubrication (quick home fix)\nIf this continues one more tank, air filter inspection recommended.",
                    Severity.SUGGEST, 1.0f
                )
            }

            val message = when {
                dropPct < 2f -> {
                    if (!samePump && !currentTrip.pumpName.isNullOrBlank()) {
                        "📉 Small dip — down $diffPctFormatted% this tank.\nYou used a new pump this fill-up. Fuel quality varies between stations. Try your regular pump next time to compare."
                    } else {
                        "📉 Tiny dip — down $diffPctFormatted% from your average.\nQuick check worth doing:\nTyre pressure — free at any pump, recovers 2-3% mileage instantly."
                    }
                }
                dropPct in 2f..5f -> {
                    if (currentTrip.density == null) {
                        "📉 Slight drop — down $diffPctFormatted% this tank.\nTry recording fuel density next time for better insight.\nAlso, smooth gradual throttle instead of quick twists can recover small mileage losses immediately."
                    } else {
                        "📉 Slight drop — down $diffPctFormatted% this tank.\nUnder-inflated tyres are the most common cause of small drops. Also check if your chain is dry, which creates silent drag."
                    }
                }
                dropPct in 5f..10f -> {
                    "📉 Noticeable drop — down $diffPctFormatted% from your average.\nA partially clogged air filter restricts airflow and hurts mileage. Easy to inspect yourself. Also check if wheels spin freely to ensure brakes aren't dragging."
                }
                else -> {
                    "📉 Significant drop — down $diffPctFormatted% from your average.\nA drop this large often points to incomplete combustion or fuel injector deposits. A mechanic visit or spark plug check is recommended."
                }
            }

            return SmartInsight(title, message, Severity.SUGGEST, 1.0f)
        }
    }

    class MileageAnalyticsEngine {
        fun analyze(
            currentTrip: ValidTrip,
            baseline: SegmentedBaseline,
            confidence: Float
        ): SmartInsight? {
            val relevantBaseline = baseline.baselineFor(currentTrip.tripProfile)
            val relevantStdDev = baseline.stdDevFor(currentTrip.tripProfile)
            if (relevantStdDev <= 0f) return null

            val zScore = (currentTrip.mileage - relevantBaseline) / relevantStdDev
            val devPct = ((relevantBaseline - currentTrip.mileage) / relevantBaseline) * 100

            val tripLabel = when {
                currentTrip.tripProfile.isCityType -> "city riding"
                currentTrip.tripProfile.isHighwayType -> "highway riding"
                else -> "your baseline"
            }

            return when {
                zScore < -3f -> SmartInsight(
                    title = "Critical Mileage Drop",
                    message = "Mileage dropped severely by ${String.format(Locale.US, "%.1f", devPct)}% below your $tripLabel baseline.",
                    severity = Severity.DANGER,
                    confidence = confidence
                )
                zScore < -2f -> SmartInsight(
                    title = "Unusual Mileage Drop",
                    message = "Mileage is ${String.format(Locale.US, "%.1f", devPct)}% below your $tripLabel baseline.",
                    severity = Severity.WARNING,
                    confidence = confidence
                )
                zScore > 2f -> SmartInsight(
                    title = "Exceptional Mileage",
                    message = "Mileage is ${String.format(Locale.US, "%.1f", abs(devPct))}% above your $tripLabel baseline!",
                    severity = Severity.GOOD,
                    confidence = confidence
                )
                else -> SmartInsight(
                    title = "Expected Mileage",
                    message = "Your mileage is within the normal range for $tripLabel.",
                    severity = Severity.INFO,
                    confidence = confidence
                )
            }
        }
    }

    class MaintenanceCorrelationEngine {
        fun analyze(trips: List<ValidTrip>, confidence: Float): SmartInsight? {
            if (trips.size < 4) return null

            val recent = trips.takeLast(4).map { it.mileage }
            if (recent[0] > recent[1] && recent[1] > recent[2] && recent[2] > recent[3]) {
                val drop = ((recent[0] - recent[3]) / recent[0]) * 100
                if (drop > 5f) {
                    return SmartInsight(
                        title = "Maintenance Recommended",
                        message = "Mileage steadily decreased over your last 4 fill-ups (${String.format(Locale.US, "%.1f", drop)}% drop). Check tire pressure or air filter.",
                        severity = Severity.WARNING,
                        confidence = confidence
                    )
                }
            }
            return null
        }
    }

    class PumpLearningEngine {
        fun analyze(trips: List<ValidTrip>, baselineMileage: Float): List<PumpStats> {
            val pumpGroups = trips.filter { !it.pumpName.isNullOrBlank() }.groupBy { it.pumpName!! }
            val statsList = mutableListOf<PumpStats>()

            for ((pumpName, pumpTrips) in pumpGroups) {
                val avgMileage = pumpTrips.map { it.mileage }.average().toFloat()

                val validDensities = pumpTrips.mapNotNull { it.density }.filter { it > 0.0 }
                val avgDensity = if (validDensities.isNotEmpty()) validDensities.average().toFloat() else 0f

                val mileagePerf = minOf((avgMileage / baselineMileage) * 100f, 100f)

                val densityQual = when {
                    avgDensity == 0f -> 50f
                    avgDensity in 730f..755f -> 100f
                    avgDensity in 720f..775f -> 50f
                    else -> 0f
                }

                val consistency = minOf(pumpTrips.size * 10f, 100f)
                val trustScore = (0.5f * mileagePerf) + (0.3f * densityQual) + (0.2f * consistency)

                statsList.add(
                    PumpStats(
                        pumpName = pumpName,
                        brand = pumpTrips.firstOrNull { !it.brand.isNullOrBlank() }?.brand,
                        totalVisits = pumpTrips.size,
                        avgMileage = avgMileage,
                        avgDensity = avgDensity,
                        trustScore = trustScore
                    )
                )
            }
            return statsList
        }
    }

    class FuelQualityEngine {
        fun analyze(currentTrip: ValidTrip, profile: VehicleLearningProfile, confidence: Float): SmartInsight? {
            val density = currentTrip.density ?: return null
            if (density <= 0) return null

            val diff = ((currentTrip.mileage - profile.baselineMileage) / profile.baselineMileage) * 100
            val droppedSignificantly = diff <= -SIGNIFICANT_DIFF_THRESHOLD_PCT
            val improved = diff >= SIGNIFICANT_DIFF_THRESHOLD_PCT

            return when {
                density < MIN_PETROL_DENSITY_KGM3 -> {
                    if (droppedSignificantly) {
                        SmartInsight("Bad Fuel Alert", "Density was too low ($density kg/m³). This directly caused your recent mileage drop.", Severity.DANGER, confidence)
                    } else {
                        SmartInsight("Low Fuel Density", "Fuel density was below standard ($density). This can reduce efficiency.", Severity.WARNING, confidence)
                    }
                }
                density > MAX_PETROL_DENSITY_KGM3 -> {
                    SmartInsight("High Fuel Density", "Density was unusually high ($density kg/m³). Potential adulteration.", Severity.WARNING, confidence)
                }
                density in 730.0..755.0 && improved -> {
                    SmartInsight("Optimal Fuel Quality", "Optimal density ($density kg/m³) yielded excellent mileage. Stick to this pump.", Severity.GOOD, confidence)
                }
                else -> null
            }
        }
    }

    class TankEfficiencyEngine {
        fun analyze(currentTrip: ValidTrip, profile: VehicleLearningProfile, confidence: Float): SmartInsight? {
            val diff = ((currentTrip.mileage - profile.baselineMileage) / profile.baselineMileage) * 100

            // Negative drops are now elegantly handled by SmartAdviceEngine!
            return when {
                diff >= 7f -> SmartInsight("Highly Efficient Tank", "Last tank gave ${String.format(Locale.US, "%.1f", diff)}% better mileage than baseline.", Severity.GOOD, confidence)
                diff >= 2f -> SmartInsight("Above Average Efficiency", "Last tank was ${String.format(Locale.US, "%.1f", diff)}% more efficient than baseline.", Severity.GOOD, confidence)
                diff in -1.9f..1.9f -> SmartInsight("Consistent Efficiency", "Your tank efficiency is perfectly matching your long-term baseline.", Severity.INFO, confidence)
                else -> null
            }
        }
    }

    // ── NEW: Eco-Savings Engine ────────────
    class EcoSavingsEngine {
        fun calculate(trips: List<ValidTrip>, baseline: SegmentedBaseline): EcoSavingsResult {
            var savedLiters = 0f
            var savedMoney = 0f

            for (trip in trips) {
                if (trip.tripProfile == TripProfile.SHORT_ERRAND) continue
                if (trip.costPerLitre <= 0f) continue

                val expectedMileage = baseline.baselineFor(trip.tripProfile)
                if (expectedMileage > 0f) {
                    val expectedFuel = (trip.distance / expectedMileage).toFloat()
                    val actualFuel = trip.fuel.toFloat()
                    val saved = expectedFuel - actualFuel // Positive = used LESS fuel = saved

                    savedLiters += saved
                    savedMoney += (saved * trip.costPerLitre)
                }
            }

            return EcoSavingsResult(
                totalSavedLiters = abs(savedLiters),
                totalSavedMoney = abs(savedMoney),
                isPositive = savedLiters >= 0
            )
        }
    }

    class AlertSuppressor {
        fun shouldSuppress(
            insight: SmartInsight,
            currentTrip: ValidTrip,
            baseline: SegmentedBaseline
        ): Boolean {
            if (insight.severity == Severity.SUMMARY) return false
            if (insight.severity == Severity.CELEBRATE) return false
            if (insight.severity == Severity.SUGGEST) return false
            if (insight.severity == Severity.DANGER) return false
            if (insight.severity == Severity.OBSERVE) return false

            val profile = currentTrip.tripProfile
            if (profile == TripProfile.SHORT_ERRAND) return true
            if (profile == TripProfile.UNKNOWN) return false

            val diff = ((currentTrip.mileage - baseline.overallEwma) / baseline.overallEwma) * 100

            if (profile.isHighwayType && insight.severity == Severity.GOOD) {
                val expectedHighwayBoost = TripProfile.HIGHWAY.expectedMileageOffsetPct
                if (diff <= expectedHighwayBoost + 5f) return true
            }

            if (profile.isCityType && insight.severity == Severity.WARNING) {
                val expectedCityDrop = abs(TripProfile.CITY_COMMUTE.expectedMileageOffsetPct)
                if (diff >= -(expectedCityDrop + 5f)) return true
            }

            return false
        }
    }

    class InsightEngine(
        private val vehicleLearningEngine: VehicleLearningEngine = VehicleLearningEngine(),
        private val segmentedBaselineLearner: SegmentedBaselineLearner = SegmentedBaselineLearner(),
        private val tankSummaryEngine: TankSummaryEngine = TankSummaryEngine(),
        private val tripContextEngine: TripContextEngine = TripContextEngine(),
        private val streakEngine: StreakEngine = StreakEngine(),
        private val smartAdviceEngine: SmartAdviceEngine = SmartAdviceEngine(),
        private val mileageAnalyticsEngine: MileageAnalyticsEngine = MileageAnalyticsEngine(),
        private val maintenanceEngine: MaintenanceCorrelationEngine = MaintenanceCorrelationEngine(),
        private val pumpLearningEngine: PumpLearningEngine = PumpLearningEngine(),
        private val fuelQualityEngine: FuelQualityEngine = FuelQualityEngine(),
        private val tankEfficiencyEngine: TankEfficiencyEngine = TankEfficiencyEngine(),
        private val ecoSavingsEngine: EcoSavingsEngine = EcoSavingsEngine(),                // NEW
        private val alertSuppressor: AlertSuppressor = AlertSuppressor()
    ) {

        fun getStreakData(logsWithSession: List<FuelLogWithSession>): StreakResult? {
            val validTrips = getValidTrips(logsWithSession)
            if (validTrips.isEmpty()) return null
            val profile = vehicleLearningEngine.learn(validTrips) ?: return null
            val baseline = segmentedBaselineLearner.learn(validTrips, profile)
            return streakEngine.calculateStreak(validTrips, baseline)
        }

        // --- Expose Eco Savings Data ---
        fun getEcoSavingsData(logsWithSession: List<FuelLogWithSession>): EcoSavingsResult? {
            val validTrips = getValidTrips(logsWithSession)
            if (validTrips.isEmpty()) return null
            val profile = vehicleLearningEngine.learn(validTrips) ?: return null
            val baseline = segmentedBaselineLearner.learn(validTrips, profile)
            return ecoSavingsEngine.calculate(validTrips, baseline)
        }

        fun generateInsights(
            logsWithSession: List<FuelLogWithSession>,
            overdueMaintenance: List<String> = emptyList(),
            recentMaintenance: List<String> = emptyList()
        ): List<SmartInsight> {
            val validTrips = getValidTrips(logsWithSession)
            return processTrips(validTrips, overdueMaintenance, recentMaintenance)
        }

        private fun processTrips(
            validTrips: List<ValidTrip>,
            overdueMaintenance: List<String>,
            recentMaintenance: List<String>
        ): List<SmartInsight> {
            if (validTrips.isEmpty()) return emptyList()

            val profile = vehicleLearningEngine.learn(validTrips) ?: return emptyList()
            val baseline = segmentedBaselineLearner.learn(validTrips, profile)
            val confidence = (1 - 1.0 / (1 + profile.totalTanks / 10.0)).toFloat()
            val currentTrip = validTrips.last()

            val insightsQueue = PriorityQueue<SmartInsight>()

            tankSummaryEngine.analyze(validTrips)?.let { insightsQueue.add(it) }

            if (currentTrip.tripProfile == TripProfile.SHORT_ERRAND) {
                return insightsQueue.toList()
            }

            tripContextEngine.analyze(currentTrip, baseline)?.let { insightsQueue.add(it) }
            streakEngine.analyze(validTrips, baseline, confidence)?.let { insightsQueue.add(it) }

            smartAdviceEngine.analyze(validTrips, baseline, overdueMaintenance, recentMaintenance)
                ?.let { insightsQueue.add(it) }

            mileageAnalyticsEngine.analyze(currentTrip, baseline, confidence)
                ?.let { insightsQueue.add(it) }

            maintenanceEngine.analyze(validTrips, confidence)
                ?.let { insightsQueue.add(it) }

            fuelQualityEngine.analyze(currentTrip, profile, confidence)
                ?.let { insightsQueue.add(it) }

            tankEfficiencyEngine.analyze(currentTrip, profile, confidence)
                ?.let { insightsQueue.add(it) }

            val pumps = pumpLearningEngine.analyze(validTrips, profile.baselineMileage)
            val currentPumpStats = pumps.find { it.pumpName == currentTrip.pumpName }

            if (currentPumpStats != null
                && currentPumpStats.trustScore > 80f
                && currentPumpStats.totalVisits >= 3) {
                insightsQueue.add(
                    SmartInsight(
                        title = "Highly Rated Pump",
                        message = "${currentPumpStats.pumpName} has an excellent trust score of ${currentPumpStats.trustScore.toInt()}/100.",
                        severity = Severity.INFO,
                        confidence = confidence
                    )
                )
            }

            return insightsQueue
                .distinctBy { it.title }
                .filterNot { alertSuppressor.shouldSuppress(it, currentTrip, baseline) }
        }
    }

    val AdvancedArchitecture = InsightEngine()
}