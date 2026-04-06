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
import kotlin.math.sqrt

object FuelIntelligenceManager {

    private const val MIN_VALID_MILEAGE_KPL = 2f
    private const val MAX_VALID_MILEAGE_KPL = 150f
    private const val MIN_PETROL_DENSITY_KGM3 = 720.0
    private const val MAX_PETROL_DENSITY_KGM3 = 775.0
    private const val EWMA_ALPHA = 0.3f
    private const val SIGNIFICANT_DIFF_THRESHOLD_PCT = 7f
    private const val MAX_PLAUSIBLE_KM_PER_DAY = 1000.0

    // =========================================================================
    // ADVANCED ARCHITECTURE: SELF-LEARNING FUEL ANALYTICS
    // =========================================================================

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

    data class StreakResult(
        val currentGoodStreak: Int,
        val bestEverStreak: Int,
        val isNewRecord: Boolean,
        val currentBadStreak: Int,
        val justBrokenStreak: Int
    )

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
        val totalTanks: Int,
        val confidenceScore: Float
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
            profile.isHighwayType && highwayTripCount >= 3 -> highwayEwma
            profile.isCityType && cityTripCount >= 3 -> cityEwma
            else -> overallEwma
        }
        fun stdDevFor(profile: TripProfile): Float = when {
            profile.isHighwayType && highwayTripCount >= 3 -> highwayStdDev
            profile.isCityType && cityTripCount >= 3 -> cityStdDev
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

    data class GaugeState(
        val fuelRemainingLitres: Double,
        val rangeKm: Int, // Combined Range
        val percentage: Float,
        val rangeCityKm: Int = 0,    // NEW: Contextual Range
        val rangeHighwayKm: Int = 0  // NEW: Contextual Range
    )

    data class DashboardState(
        val profile: VehicleLearningProfile?,
        val gauge: GaugeState,
        val insights: List<SmartInsight>
    )

    data class ValidTrip(
        val date: Date,
        val distance: Double,
        val fuel: Double,
        val mileage: Float,
        val costPerLitre: Float,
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
        val sortedAsc = logsWithSession.sortedBy { it.fuelLog.date.time }
        val fullTankIndices = sortedAsc.indices.filter { sortedAsc[it].fuelLog.isFullTank }

        for (i in 1 until fullTankIndices.size) {
            val prevFullIndex = fullTankIndices[i - 1]
            val currFullIndex = fullTankIndices[i]

            val prevFullLog = sortedAsc[prevFullIndex].fuelLog
            val currFullLog = sortedAsc[currFullIndex].fuelLog
            val currSession = sortedAsc[currFullIndex].rideSession

            val distance = currFullLog.odometerReading - prevFullLog.odometerReading

            var totalFuel = 0.0
            for (j in (prevFullIndex + 1)..currFullIndex) {
                totalFuel += sortedAsc[j].fuelLog.fuelAdded
            }

            val daysBetween = TimeUnit.MILLISECONDS.toDays(currFullLog.date.time - prevFullLog.date.time)

            if (distance < 0 || (daysBetween > 0 && distance / daysBetween > MAX_PLAUSIBLE_KM_PER_DAY)) continue

            if (distance > 0 && totalFuel > 0) {
                val mileage = (distance / totalFuel).toFloat()

                if (mileage in MIN_VALID_MILEAGE_KPL..MAX_VALID_MILEAGE_KPL) {
                    val costPerLitre = currFullLog.costPerLiter?.toFloat()
                        ?: if (currFullLog.totalCost != null && currFullLog.fuelAdded > 0) (currFullLog.totalCost / currFullLog.fuelAdded).toFloat() else 0f

                    val tripProfile = currSession?.let {
                        if (it.isSaved) {
                            try { TripProfile.valueOf(it.tripProfile) }
                            catch (e: IllegalArgumentException) { TripProfile.UNKNOWN }
                        } else TripProfile.UNKNOWN
                    } ?: TripProfile.UNKNOWN

                    trips.add(
                        ValidTrip(
                            date = currFullLog.date,
                            distance = distance,
                            fuel = totalFuel,
                            mileage = mileage,
                            costPerLitre = costPerLitre,
                            pumpName = currFullLog.pumpName,
                            brand = currFullLog.fuelBrand,
                            type = currFullLog.fuelType,
                            density = currFullLog.fuelDensity,
                            season = getSeasonFromDate(currFullLog.date),
                            tripProfile = tripProfile
                        )
                    )
                }
            }
        }
        return trips
    }

    class LiveStateEngine {
        fun calculate(currentOdo: Double, tankCapacity: Double, allLogs: List<FuelLog>, baseline: SegmentedBaseline?): GaugeState {
            val validCombined = baseline?.overallEwma?.takeIf { it > 0 } ?: 40f
            val validCity = baseline?.cityEwma?.takeIf { it > 0 } ?: validCombined
            val validHighway = baseline?.highwayEwma?.takeIf { it > 0 } ?: validCombined

            val safeCapacity = if (tankCapacity > 0) tankCapacity else 14.0
            val sortedLogs = allLogs.sortedByDescending { it.date }
            val anchorLog = sortedLogs.find { it.isFullTank }

            var estimatedFuelRemaining = 0.0

            if (anchorLog != null) {
                val distanceSinceAnchor = (currentOdo - anchorLog.odometerReading).coerceAtLeast(0.0)
                val fuelConsumed = distanceSinceAnchor / validCombined
                val partialsSinceAnchor = sortedLogs.filter { it.date.time > anchorLog.date.time && !it.isFullTank }.sumOf { it.fuelAdded }
                estimatedFuelRemaining = safeCapacity - fuelConsumed + partialsSinceAnchor
            } else {
                val firstLog = sortedLogs.lastOrNull()
                if (firstLog != null) {
                    val totalFuelAdded = sortedLogs.sumOf { it.fuelAdded }
                    val distanceSinceStart = (currentOdo - firstLog.odometerReading).coerceAtLeast(0.0)
                    val fuelConsumed = distanceSinceStart / validCombined
                    estimatedFuelRemaining = totalFuelAdded - fuelConsumed
                }
            }

            estimatedFuelRemaining = estimatedFuelRemaining.coerceIn(0.0, safeCapacity)
            val rangeCombined = (estimatedFuelRemaining * validCombined).toInt()
            val rangeCity = (estimatedFuelRemaining * validCity).toInt()
            val rangeHighway = (estimatedFuelRemaining * validHighway).toInt()
            val percentage = ((estimatedFuelRemaining / safeCapacity) * 100).toFloat()

            return GaugeState(estimatedFuelRemaining, rangeCombined, percentage, rangeCity, rangeHighway)
        }
    }

    class VehicleLearningEngine(private val alpha: Float = EWMA_ALPHA) {
        fun learn(trips: List<ValidTrip>): VehicleLearningProfile? {
            if (trips.isEmpty()) return null

            var ewma = trips.first().mileage
            var totalDistance = 0.0
            var totalFuel = 0.0
            val validMileages = mutableListOf<Float>()

            for (i in trips.indices) {
                val trip = trips[i]

                // FIX: Used 0f and 0.45f instead of 0.0 to prevent the 'Comparable<*>' Kotlin bug
                val deviation = if (i > 0) abs(trip.mileage - ewma) / ewma else 0f
                if (deviation > 0.45f) continue

                ewma = (alpha * trip.mileage) + ((1 - alpha) * ewma)
                totalDistance += trip.distance
                totalFuel += trip.fuel
                validMileages.add(trip.mileage)
            }

            if (validMileages.isEmpty()) return null

            var sumOfSquares = 0.0
            for (m in validMileages) {
                val diff = (m - ewma).toDouble()
                sumOfSquares += diff * diff
            }

            val variance = if (validMileages.size > 1) {
                sumOfSquares / validMileages.size
            } else 0.0

            val stdDev = sqrt(variance).toFloat()
            val confidence = (1 - 1.0 / (1 + validMileages.size / 10.0)).toFloat()

            return VehicleLearningProfile(
                baselineMileage = ewma,
                mileageStdDev = stdDev,
                averageTripDistance = (totalDistance / validMileages.size).toFloat(),
                fuelConsumptionRate = if (totalDistance > 0) (totalFuel / totalDistance).toFloat() else 0f,
                totalTanks = validMileages.size,
                confidenceScore = confidence
            )
        }
    }

    class SegmentedBaselineLearner(private val alpha: Float = EWMA_ALPHA) {
        fun learn(trips: List<ValidTrip>, overallProfile: VehicleLearningProfile): SegmentedBaseline {
            // FIX: Explicitly appended 'f' to 0.45 to guarantee Float comparison
            val safeTrips = trips.filter { abs(it.mileage - overallProfile.baselineMileage) / overallProfile.baselineMileage <= 0.45f }

            val cityTrips = safeTrips.filter { it.tripProfile.isCityType && it.tripProfile.isReliableForBaseline }
            val highwayTrips = safeTrips.filter { it.tripProfile.isHighwayType && it.tripProfile.isReliableForBaseline }

            fun computeEwmaAndStdDev(subTrips: List<ValidTrip>, seed: Float): Pair<Float, Float> {
                if (subTrips.isEmpty()) return Pair(seed, overallProfile.mileageStdDev)
                var ewma = subTrips.first().mileage
                for (trip in subTrips) {
                    ewma = (alpha * trip.mileage) + ((1 - alpha) * ewma)
                }

                var sumOfSquares = 0.0
                for (trip in subTrips) {
                    val diff = (trip.mileage - ewma).toDouble()
                    sumOfSquares += diff * diff
                }
                val variance = sumOfSquares / subTrips.size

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
        fun analyze(trips: List<ValidTrip>, baseline: SegmentedBaseline): SmartInsight? {
            if (trips.isEmpty()) return null
            val current = trips.last()
            val previous = if (trips.size >= 2) trips[trips.size - 2] else null

            if (previous == null) {
                return SmartInsight(
                    title = "Tank Summary",
                    message = "This tank: ${String.format(Locale.US, "%.1f", current.mileage)} km/l\nLearned Avg: ${String.format(Locale.US, "%.1f", baseline.overallEwma)} km/l",
                    severity = Severity.SUMMARY,
                    confidence = 1.0f
                )
            }

            val message = "This tank     →  ${String.format(Locale.US, "%.1f", current.mileage)} km/l\n" +
                    "Last tank     →  ${String.format(Locale.US, "%.1f", previous.mileage)} km/l\n" +
                    "Learned Avg   →  ${String.format(Locale.US, "%.1f", baseline.overallEwma)} km/l"

            return SmartInsight(
                title = "Tank Summary",
                message = message,
                severity = Severity.SUMMARY,
                confidence = 1.0f
            )
        }
    }

    class MileageAnalyticsEngine {
        fun analyze(currentTrip: ValidTrip, baseline: SegmentedBaseline, confidence: Float): SmartInsight? {
            val relevantBaseline = baseline.baselineFor(currentTrip.tripProfile)
            // Explicit 100f
            val devPct = ((currentTrip.mileage - relevantBaseline) / relevantBaseline) * 100f
            val tripLabel = when {
                currentTrip.tripProfile.isCityType -> "city"
                currentTrip.tripProfile.isHighwayType -> "highway"
                else -> "average"
            }

            return when {
                devPct < -45f -> SmartInsight("Data Anomaly 🕵️", "Your mileage dropped by ${String.format(Locale.US, "%.0f", abs(devPct))}%. Did you log a partial fill-up as a Full Tank? We excluded this from your baseline.", Severity.DANGER, confidence)
                devPct > 45f -> SmartInsight("Missed Log Detected 🕵️", "Your mileage spiked by ${String.format(Locale.US, "%.0f", devPct)}%. Did you forget to record a fill-up recently? We excluded this to protect your stats.", Severity.WARNING, confidence)
                devPct < -20f -> SmartInsight("Critical Mileage Drop", "Mileage dropped severely by ${String.format(Locale.US, "%.1f", abs(devPct))}% below your $tripLabel baseline.", Severity.DANGER, confidence)
                devPct > 20f -> SmartInsight("Exceptional Mileage", "Mileage is ${String.format(Locale.US, "%.1f", devPct)}% above your $tripLabel baseline!", Severity.GOOD, confidence)
                else -> null
            }
        }
    }

    class SeasonalContextEngine {
        fun analyze(currentTrip: ValidTrip, baseline: SegmentedBaseline, confidence: Float): SmartInsight? {
            val devPct = ((baseline.overallEwma - currentTrip.mileage) / baseline.overallEwma) * 100f

            if (currentTrip.season == Season.WINTER && devPct in 2f..7f) {
                return SmartInsight("Winter Physics ❄️", "Mileage is down ${String.format(Locale.US, "%.1f", devPct)}%. Cold, dense air requires a richer fuel mixture, and cold oil increases engine drag. This winter drop is perfectly normal.", Severity.INFO, confidence)
            }
            if (currentTrip.season == Season.SUMMER && devPct in 2f..5f) {
                return SmartInsight("Summer Evaporation ☀️", "Mileage is down ${String.format(Locale.US, "%.1f", devPct)}%. Extreme heat can cause minor fuel evaporation and air-density power losses.", Severity.INFO, confidence)
            }
            return null
        }
    }

    class PumpHopperEngine {
        fun analyze(trips: List<ValidTrip>, confidence: Float): SmartInsight? {
            if (trips.size < 4) return null
            val recentTrips = trips.takeLast(4)
            val uniquePumps = recentTrips.mapNotNull { it.pumpName }.filter { it.isNotBlank() }.distinct().size
            if (uniquePumps >= 4) {
                return SmartInsight("Pump Hopper Warning ⛽", "You've used $uniquePumps different petrol stations in your last 4 fill-ups. Engines adapt and perform best on a consistent fuel additive blend. Try sticking to 1 or 2 highly-rated pumps.", Severity.SUGGEST, confidence)
            }
            return null
        }
    }

    class SmartAdviceEngine {
        fun analyze(trips: List<ValidTrip>, baseline: SegmentedBaseline, overdueItems: List<String>, recentItems: List<String>): SmartInsight? {
            if (trips.size < 2) return null
            val currentTrip = trips.last()
            val previousTrip = trips[trips.size - 2]
            val relevantBaseline = baseline.baselineFor(currentTrip.tripProfile)

            val dropPct = ((relevantBaseline - currentTrip.mileage) / relevantBaseline) * 100f
            if (dropPct < 0.5f || dropPct > 35f) return null

            var consecutiveDrops = 0
            for (i in trips.size - 1 downTo 1) {
                if (trips[i].mileage < trips[i - 1].mileage) consecutiveDrops++ else break
            }

            val diffPctFormatted = String.format(Locale.US, "%.1f", dropPct)
            val title = "Mileage Tip \uD83D\uDCA1"

            if (overdueItems.isNotEmpty() && dropPct > 2f) return SmartInsight(title, "📉 Noticeable drop — down $diffPctFormatted% from your average.\nYour ${overdueItems.first()} is overdue for maintenance.\nThis is the most likely cause.", Severity.SUGGEST, 1.0f)
            if (recentItems.isNotEmpty() && dropPct < 4f) return SmartInsight(title, "📉 Small dip — down $diffPctFormatted% this tank.\nYou recently serviced your ${recentItems.first()}.\nFresh parts or thick new oil sometimes take 1-2 tanks to break in.", Severity.SUGGEST, 1.0f)
            if (consecutiveDrops >= 3) return SmartInsight(title, "📉 Third dip in a row — down $diffPctFormatted% this tank.\nThree consecutive dips usually point to mechanical drag.\nConsider checking your air filter or chain lubrication.", Severity.SUGGEST, 1.0f)
            if (consecutiveDrops == 2) return SmartInsight(title, "📉 Second dip in a row — down $diffPctFormatted% this tank.\nTwo things worth checking:\n→ Tyre pressure (free, 2 min)\n→ Chain lubrication (quick home fix)", Severity.SUGGEST, 1.0f)

            val samePump = !currentTrip.pumpName.isNullOrBlank() && currentTrip.pumpName == previousTrip.pumpName
            val message = when {
                dropPct < 2f -> if (!samePump && !currentTrip.pumpName.isNullOrBlank()) "📉 Small dip — down $diffPctFormatted% this tank.\nYou used a new pump this fill-up. Fuel quality varies between stations." else "📉 Tiny dip — down $diffPctFormatted% from your average.\nQuick check worth doing:\nTyre pressure — free at any pump, recovers 2-3% mileage instantly."
                dropPct in 2f..5f -> if (currentTrip.density == null) "📉 Slight drop — down $diffPctFormatted% this tank.\nTry recording fuel density next time for better insight.\nAlso, smooth gradual throttle can recover small mileage losses." else "📉 Slight drop — down $diffPctFormatted% this tank.\nUnder-inflated tyres are the most common cause of small drops. Also check if your chain is dry."
                dropPct in 5f..10f -> "📉 Noticeable drop — down $diffPctFormatted% from your average.\nA partially clogged air filter restricts airflow and hurts mileage. Easy to inspect yourself."
                else -> "📉 Significant drop — down $diffPctFormatted% from your average.\nA drop this large often points to incomplete combustion or fuel injector deposits. Mechanic visit recommended."
            }
            return SmartInsight(title, message, Severity.SUGGEST, 1.0f)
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
                        val diff = ((mileage - cityEwma) / cityEwma) * 100f
                        val diffText = if (diff > 0) "${String.format(Locale.US, "%.0f", diff)}% better" else "${String.format(Locale.US, "%.0f", abs(diff))}% lower"
                        SmartInsight(
                            title = "🛣️ Highway Ride",
                            message = "You got ${String.format(Locale.US, "%.1f", mileage)} km/l on this tank.\nThat's $diffText than your city average of ${String.format(Locale.US, "%.1f", cityEwma)} km/l.\nHighway riding naturally gives better mileage.",
                            severity = Severity.INFO,
                            confidence = 1.0f
                        )
                    } else null
                }
                profile.isCityType -> {
                    val highwayEwma = baseline.highwayEwma
                    if (highwayEwma > 5f) {
                        val diff = ((highwayEwma - mileage) / highwayEwma) * 100f
                        val diffText = if (diff > 0) "${String.format(Locale.US, "%.0f", diff)}% lower" else "${String.format(Locale.US, "%.0f", abs(diff))}% better"
                        SmartInsight(
                            title = "🏙️ City Ride",
                            message = "You got ${String.format(Locale.US, "%.1f", mileage)} km/l on this tank.\nThat's $diffText than your highway average of ${String.format(Locale.US, "%.1f", highwayEwma)} km/l.\nCompletely normal for city traffic.",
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
                    if (i == trips.size - 1 && tempStreak > 0) justBroken = tempStreak
                    tempStreak = 0
                }
            }
            currentStreak = tempStreak

            for (i in trips.size - 1 downTo 0) {
                val trip = trips[i]
                if (trip.tripProfile == TripProfile.SHORT_ERRAND) continue
                if (trip.mileage < baseline.baselineFor(trip.tripProfile)) badStreak++ else break
            }

            return StreakResult(currentStreak, bestStreak, (currentStreak == bestStreak) && (currentStreak >= 2), badStreak, justBroken)
        }

        fun analyze(trips: List<ValidTrip>, baseline: SegmentedBaseline, confidence: Float): SmartInsight? {
            if (trips.isEmpty()) return null
            val result = calculateStreak(trips, baseline)

            return when {
                result.currentGoodStreak >= 2 && result.isNewRecord -> SmartInsight("🏆 New Record!", "${result.currentGoodStreak} tanks in a row above your average.\nYour previous best was ${result.bestEverStreak - 1}.", Severity.CELEBRATE, confidence)
                result.currentGoodStreak >= 2 -> SmartInsight("🔥 ${result.currentGoodStreak} Tank Streak!", "Your last ${result.currentGoodStreak} fill-ups have been above average.\nBest ever streak: ${result.bestEverStreak} tanks", Severity.CELEBRATE, confidence)
                result.currentGoodStreak == 1 -> SmartInsight("Streak Started \uD83D\uDE80", "Your streak starts here. Add more fill-ups to see your pattern.", Severity.OBSERVE, confidence)
                result.justBrokenStreak >= 3 -> SmartInsight("Streak Ended", "Streak ended at ${result.justBrokenStreak} tanks. No worries — your average is still strong.", Severity.OBSERVE, confidence)
                result.currentBadStreak >= 3 -> SmartInsight("Negative Mileage Streak", "${result.currentBadStreak} tanks below your average. Small things like tyre pressure or chain lube can turn this around.", Severity.SUGGEST, confidence)
                else -> null
            }
        }
    }

    class MaintenanceCorrelationEngine {
        fun analyze(trips: List<ValidTrip>, confidence: Float): SmartInsight? {
            if (trips.size < 4) return null
            val recent = trips.takeLast(4).map { it.mileage }
            if (recent[0] > recent[1] && recent[1] > recent[2] && recent[2] > recent[3]) {
                val drop = ((recent[0] - recent[3]) / recent[0]) * 100f
                if (drop > 5f) {
                    return SmartInsight("Maintenance Recommended", "Mileage steadily decreased over your last 4 fill-ups (${String.format(Locale.US, "%.1f", drop)}% drop). Check tire pressure or air filter.", Severity.WARNING, confidence)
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
                statsList.add(PumpStats(pumpName, pumpTrips.firstOrNull { !it.brand.isNullOrBlank() }?.brand, pumpTrips.size, avgMileage, avgDensity, (0.5f * mileagePerf) + (0.3f * densityQual) + (0.2f * consistency)))
            }
            return statsList
        }
    }

    class FuelQualityEngine {
        fun analyze(currentTrip: ValidTrip, profile: VehicleLearningProfile, confidence: Float): SmartInsight? {
            val density = currentTrip.density ?: return null
            if (density <= 0.0) return null
            val diff = ((currentTrip.mileage - profile.baselineMileage) / profile.baselineMileage) * 100f
            val droppedSignificantly = diff <= -SIGNIFICANT_DIFF_THRESHOLD_PCT
            val improved = diff >= SIGNIFICANT_DIFF_THRESHOLD_PCT

            return when {
                density < MIN_PETROL_DENSITY_KGM3 -> if (droppedSignificantly) SmartInsight("Bad Fuel Alert", "Density was too low ($density kg/m³). This directly caused your recent mileage drop.", Severity.DANGER, confidence) else SmartInsight("Low Fuel Density", "Fuel density was below standard ($density). This can reduce efficiency.", Severity.WARNING, confidence)
                density > MAX_PETROL_DENSITY_KGM3 -> SmartInsight("High Fuel Density", "Density was unusually high ($density kg/m³). Potential adulteration.", Severity.WARNING, confidence)
                density in 730.0..755.0 && improved -> SmartInsight("Optimal Fuel Quality", "Optimal density ($density kg/m³) yielded excellent mileage. Stick to this pump.", Severity.GOOD, confidence)
                else -> null
            }
        }
    }

    class TankEfficiencyEngine {
        fun analyze(currentTrip: ValidTrip, profile: VehicleLearningProfile, confidence: Float): SmartInsight? {
            val diff = ((currentTrip.mileage - profile.baselineMileage) / profile.baselineMileage) * 100f
            return when {
                diff >= 7f -> SmartInsight("Highly Efficient Tank", "Last tank gave ${String.format(Locale.US, "%.1f", diff)}% better mileage than baseline.", Severity.GOOD, confidence)
                diff >= 2f -> SmartInsight("Above Average Efficiency", "Last tank was ${String.format(Locale.US, "%.1f", diff)}% more efficient than baseline.", Severity.GOOD, confidence)
                diff in -1.9f..1.9f -> SmartInsight("Consistent Efficiency", "Your tank efficiency is perfectly matching your long-term baseline.", Severity.INFO, confidence)
                else -> null
            }
        }
    }

    class EcoSavingsEngine {
        fun calculate(trips: List<ValidTrip>, baseline: SegmentedBaseline): EcoSavingsResult {
            var savedLiters = 0f
            var savedMoney = 0f
            for (trip in trips) {
                if (trip.tripProfile == TripProfile.SHORT_ERRAND || trip.costPerLitre <= 0f) continue
                val expectedMileage = baseline.baselineFor(trip.tripProfile)
                if (expectedMileage > 0f) {
                    val expectedFuel = (trip.distance / expectedMileage).toFloat()
                    val actualFuel = trip.fuel.toFloat()
                    val saved = expectedFuel - actualFuel
                    savedLiters += saved
                    savedMoney += (saved * trip.costPerLitre)
                }
            }
            return EcoSavingsResult(abs(savedLiters), abs(savedMoney), savedLiters >= 0)
        }
    }

    class AlertSuppressor {
        fun shouldSuppress(insight: SmartInsight, currentTrip: ValidTrip, baseline: SegmentedBaseline): Boolean {
            if (insight.severity in listOf(Severity.SUMMARY, Severity.CELEBRATE, Severity.SUGGEST, Severity.DANGER, Severity.OBSERVE)) return false
            val profile = currentTrip.tripProfile
            if (profile == TripProfile.SHORT_ERRAND) return true
            if (profile == TripProfile.UNKNOWN) return false

            val diff = ((currentTrip.mileage - baseline.overallEwma) / baseline.overallEwma) * 100f
            if (profile.isHighwayType && insight.severity == Severity.GOOD && diff <= TripProfile.HIGHWAY.expectedMileageOffsetPct + 5f) return true
            if (profile.isCityType && insight.severity == Severity.WARNING && diff >= -(abs(TripProfile.CITY_COMMUTE.expectedMileageOffsetPct) + 5f)) return true
            return false
        }
    }

    // --- MAIN INSIGHT ORCHESTRATOR ---
    class InsightEngine(
        private val vehicleLearningEngine: VehicleLearningEngine = VehicleLearningEngine(),
        private val segmentedBaselineLearner: SegmentedBaselineLearner = SegmentedBaselineLearner(),
        private val liveStateEngine: LiveStateEngine = LiveStateEngine(),
        private val tankSummaryEngine: TankSummaryEngine = TankSummaryEngine(),
        private val tripContextEngine: TripContextEngine = TripContextEngine(),
        private val streakEngine: StreakEngine = StreakEngine(),
        private val smartAdviceEngine: SmartAdviceEngine = SmartAdviceEngine(),
        private val mileageAnalyticsEngine: MileageAnalyticsEngine = MileageAnalyticsEngine(),
        private val maintenanceEngine: MaintenanceCorrelationEngine = MaintenanceCorrelationEngine(),
        private val pumpLearningEngine: PumpLearningEngine = PumpLearningEngine(),
        private val fuelQualityEngine: FuelQualityEngine = FuelQualityEngine(),
        private val tankEfficiencyEngine: TankEfficiencyEngine = TankEfficiencyEngine(),
        private val ecoSavingsEngine: EcoSavingsEngine = EcoSavingsEngine(),
        private val seasonalContextEngine: SeasonalContextEngine = SeasonalContextEngine(),
        private val pumpHopperEngine: PumpHopperEngine = PumpHopperEngine(),
        private val alertSuppressor: AlertSuppressor = AlertSuppressor()
    ) {

        fun analyze(
            logsWithSession: List<FuelLogWithSession>,
            currentOdo: Double,
            tankCapacity: Double,
            overdueMaintenance: List<String> = emptyList(),
            recentMaintenance: List<String> = emptyList()
        ): DashboardState {
            val validTrips = getValidTrips(logsWithSession)
            val profile = vehicleLearningEngine.learn(validTrips)

            val baseline = if (profile != null) segmentedBaselineLearner.learn(validTrips, profile) else null
            val gauge = liveStateEngine.calculate(currentOdo, tankCapacity, logsWithSession.map { it.fuelLog }, baseline)

            val insights = mutableListOf<SmartInsight>()
            if (validTrips.isNotEmpty() && profile != null && baseline != null) {
                val currentTrip = validTrips.last()
                val insightsQueue = PriorityQueue<SmartInsight>()

                tankSummaryEngine.analyze(validTrips, baseline)?.let { insightsQueue.add(it) }

                if (currentTrip.tripProfile != TripProfile.SHORT_ERRAND) {
                    tripContextEngine.analyze(currentTrip, baseline)?.let { insightsQueue.add(it) }
                    streakEngine.analyze(validTrips, baseline, profile.confidenceScore)?.let { insightsQueue.add(it) }
                    mileageAnalyticsEngine.analyze(currentTrip, baseline, profile.confidenceScore)?.let { insightsQueue.add(it) }
                    maintenanceEngine.analyze(validTrips, profile.confidenceScore)?.let { insightsQueue.add(it) }
                    fuelQualityEngine.analyze(currentTrip, profile, profile.confidenceScore)?.let { insightsQueue.add(it) }
                    tankEfficiencyEngine.analyze(currentTrip, profile, profile.confidenceScore)?.let { insightsQueue.add(it) }
                    pumpHopperEngine.analyze(validTrips, profile.confidenceScore)?.let { insightsQueue.add(it) }

                    val seasonalInsight = seasonalContextEngine.analyze(currentTrip, baseline, profile.confidenceScore)
                    if (seasonalInsight != null) {
                        insightsQueue.add(seasonalInsight)
                    } else {
                        smartAdviceEngine.analyze(validTrips, baseline, overdueMaintenance, recentMaintenance)?.let { insightsQueue.add(it) }
                    }

                    val pumps = pumpLearningEngine.analyze(validTrips, profile.baselineMileage)
                    val currentPumpStats = pumps.find { it.pumpName == currentTrip.pumpName }
                    if (currentPumpStats != null && currentPumpStats.trustScore > 80f && currentPumpStats.totalVisits >= 3) {
                        insightsQueue.add(SmartInsight("Highly Rated Pump", "${currentPumpStats.pumpName} has an excellent trust score of ${currentPumpStats.trustScore.toInt()}/100.", Severity.INFO, profile.confidenceScore))
                    }
                }

                insights.addAll(insightsQueue.distinctBy { it.title }.filterNot { alertSuppressor.shouldSuppress(it, currentTrip, baseline) })
            }

            return DashboardState(profile, gauge, insights)
        }

        fun getStreakData(logsWithSession: List<FuelLogWithSession>): StreakResult? {
            val validTrips = getValidTrips(logsWithSession)
            if (validTrips.isEmpty()) return null
            val profile = vehicleLearningEngine.learn(validTrips) ?: return null
            val baseline = segmentedBaselineLearner.learn(validTrips, profile)
            return streakEngine.calculateStreak(validTrips, baseline)
        }

        fun getEcoSavingsData(logsWithSession: List<FuelLogWithSession>): EcoSavingsResult? {
            val validTrips = getValidTrips(logsWithSession)
            if (validTrips.isEmpty()) return null
            val profile = vehicleLearningEngine.learn(validTrips) ?: return null
            val baseline = segmentedBaselineLearner.learn(validTrips, profile)
            return ecoSavingsEngine.calculate(validTrips, baseline)
        }
    }

    val AdvancedArchitecture = InsightEngine()
}