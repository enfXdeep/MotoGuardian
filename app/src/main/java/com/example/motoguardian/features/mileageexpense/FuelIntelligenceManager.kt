package com.example.motoguardian.features.mileageexpense

import com.example.motoguardian.core.database.entity.FuelLog
import com.example.motoguardian.core.database.entity.FuelLogWithSession
import com.example.motoguardian.core.database.entity.MaintenanceTask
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

    enum class Severity { SUMMARY, CELEBRATE, DANGER, WARNING, SUGGEST, GOOD, INFO, OBSERVE }
    enum class Season { WINTER, SUMMER, MONSOON, POST_MONSOON }
    enum class TrendDirection { DROPPING, STABLE, RISING }
    enum class ImpactLevel { HIGH, MEDIUM, LOW }
    enum class CorrelationConfidence { HIGH, MEDIUM, LOW, NONE }

    data class SmartInsight(
        val title: String,
        val message: String,
        val severity: Severity,
        val confidence: Float
    ) : Comparable<SmartInsight> {
        override fun compareTo(other: SmartInsight): Int = this.severity.ordinal.compareTo(other.severity.ordinal)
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
        val rangeKm: Int,
        val percentage: Float,
        val rangeCityKm: Int = 0,
        val rangeHighwayKm: Int = 0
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
        val tripProfile: TripProfile = TripProfile.UNKNOWN,
        val harshAccelCount: Int = 0
    )

    data class TrendResult(
        val direction: TrendDirection,
        val consecutiveDropCount: Int,
        val diffFromBaselinePct: Float,
        val diffFromLastPct: Float
    )

    data class CauseCandidate(
        val componentName: String,
        val kmSinceLastService: Int,
        val normalIntervalKm: Int,
        val overdueByKm: Int,
        val mileageImpact: ImpactLevel,
        val suggestionMessage: String
    )

    data class CorrelationResult(
        val primaryCause: CauseCandidate?,
        val secondaryCauses: List<CauseCandidate>,
        val confidence: CorrelationConfidence,
        val recentServiceCompleted: Boolean
    )

    private fun getSeasonFromDate(date: Date): Season {
        val cal = Calendar.getInstance().apply { time = date }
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
                    val costPerLitre = prevFullLog.costPerLiter?.toFloat() ?: if (prevFullLog.totalCost != null && prevFullLog.fuelAdded > 0) (prevFullLog.totalCost / prevFullLog.fuelAdded).toFloat() else 0f
                    val tripProfile = currSession?.let { if (it.isSaved) { try { TripProfile.valueOf(it.tripProfile) } catch (e: IllegalArgumentException) { TripProfile.UNKNOWN } } else TripProfile.UNKNOWN } ?: TripProfile.UNKNOWN

                    trips.add(
                        ValidTrip(
                            date = currFullLog.date,
                            distance = distance,
                            fuel = totalFuel,
                            mileage = mileage,
                            costPerLitre = costPerLitre,
                            pumpName = prevFullLog.pumpName,
                            brand = prevFullLog.fuelBrand,
                            type = prevFullLog.fuelType,
                            density = prevFullLog.fuelDensity,
                            season = getSeasonFromDate(currFullLog.date),
                            tripProfile = tripProfile,
                            harshAccelCount = currSession?.harshAccelerationCount ?: 0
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
                estimatedFuelRemaining = safeCapacity - (distanceSinceAnchor / validCombined) + sortedLogs.filter { it.date.time > anchorLog.date.time && !it.isFullTank }.sumOf { it.fuelAdded }
            } else {
                val firstLog = sortedLogs.lastOrNull()
                if (firstLog != null) {
                    estimatedFuelRemaining = sortedLogs.sumOf { it.fuelAdded } - ((currentOdo - firstLog.odometerReading).coerceAtLeast(0.0) / validCombined)
                }
            }

            estimatedFuelRemaining = estimatedFuelRemaining.coerceIn(0.0, safeCapacity)
            return GaugeState(
                fuelRemainingLitres = estimatedFuelRemaining,
                rangeKm = (estimatedFuelRemaining * validCombined).toInt(),
                percentage = ((estimatedFuelRemaining / safeCapacity) * 100).toFloat(),
                rangeCityKm = (estimatedFuelRemaining * validCity).toInt(),
                rangeHighwayKm = (estimatedFuelRemaining * validHighway).toInt()
            )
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
                val deviation = if (i > 0) abs(trips[i].mileage - ewma) / ewma else 0f
                if (deviation > 0.45f) continue

                ewma = (alpha * trips[i].mileage) + ((1 - alpha) * ewma)
                totalDistance += trips[i].distance
                totalFuel += trips[i].fuel
                validMileages.add(trips[i].mileage)
            }

            if (validMileages.isEmpty()) return null

            val variance = if (validMileages.size > 1) validMileages.sumOf { (it - ewma).toDouble().pow(2) } / validMileages.size else 0.0

            return VehicleLearningProfile(
                baselineMileage = ewma,
                mileageStdDev = sqrt(variance).toFloat(),
                averageTripDistance = (totalDistance / validMileages.size).toFloat(),
                fuelConsumptionRate = if (totalDistance > 0) (totalFuel / totalDistance).toFloat() else 0f,
                totalTanks = validMileages.size,
                confidenceScore = (1 - 1.0 / (1 + validMileages.size / 10.0)).toFloat()
            )
        }
    }

    class SegmentedBaselineLearner(private val alpha: Float = EWMA_ALPHA) {
        fun learn(trips: List<ValidTrip>, overallProfile: VehicleLearningProfile): SegmentedBaseline {
            val safeTrips = trips.filter { abs(it.mileage - overallProfile.baselineMileage) / overallProfile.baselineMileage <= 0.45f }
            val cityTrips = safeTrips.filter { it.tripProfile.isCityType && it.tripProfile.isReliableForBaseline }
            val highwayTrips = safeTrips.filter { it.tripProfile.isHighwayType && it.tripProfile.isReliableForBaseline }

            fun computeEwmaAndStdDev(subTrips: List<ValidTrip>, seed: Float): Pair<Float, Float> {
                if (subTrips.isEmpty()) return Pair(seed, overallProfile.mileageStdDev)
                var ewma = subTrips.first().mileage
                for (trip in subTrips) ewma = (alpha * trip.mileage) + ((1 - alpha) * ewma)
                val variance = subTrips.map { (it.mileage - ewma).toDouble().pow(2) }.average()
                return Pair(ewma, sqrt(variance).toFloat())
            }

            val (cityEwma, cityStdDev) = computeEwmaAndStdDev(cityTrips, overallProfile.baselineMileage)
            val (highwayEwma, highwayStdDev) = computeEwmaAndStdDev(highwayTrips, overallProfile.baselineMileage)

            return SegmentedBaseline(overallProfile.baselineMileage, overallProfile.mileageStdDev, cityEwma, cityStdDev, highwayEwma, highwayStdDev, cityTrips.size, highwayTrips.size)
        }
    }

    class TrendAnalyzer {
        fun analyze(trips: List<ValidTrip>, baseline: SegmentedBaseline): TrendResult {
            if (trips.isEmpty()) return TrendResult(TrendDirection.STABLE, 0, 0f, 0f)

            val current = trips.last()
            val prev = if (trips.size > 1) trips[trips.size - 2] else null

            val diffFromLast = if (prev != null && prev.mileage > 0) ((current.mileage - prev.mileage) / prev.mileage) * 100f else 0f
            val relevantBaseline = baseline.baselineFor(current.tripProfile)
            val diffFromBaseline = if (relevantBaseline > 0) ((current.mileage - relevantBaseline) / relevantBaseline) * 100f else 0f

            var consecutiveDrops = 0
            for (i in trips.size - 1 downTo 1) {
                if (trips[i].mileage < trips[i-1].mileage) consecutiveDrops++ else break
            }

            val dir = when {
                diffFromBaseline <= -3f -> TrendDirection.DROPPING
                diffFromBaseline >= 3f -> TrendDirection.RISING
                else -> TrendDirection.STABLE
            }
            return TrendResult(dir, consecutiveDrops, diffFromBaseline, diffFromLast)
        }
    }

    class MaintenanceMileageCorrelationEngine {
        fun analyze(tasks: List<MaintenanceTask>, currentOdo: Double): CorrelationResult {
            val candidates = mutableListOf<CauseCandidate>()
            var recentService = false

            val priorities = listOf(
                Triple("SPARK_PLUG", listOf("spark", "plug", "iridium"), 15000 to ImpactLevel.HIGH),
                Triple("AIR_FILTER", listOf("air filter", "air cleaner"), 8000 to ImpactLevel.HIGH),
                Triple("ENGINE_OIL", listOf("oil change", "engine oil", "oil service", "oil"), 3000 to ImpactLevel.MEDIUM),
                Triple("CHAIN", listOf("chain", "chain lube", "chain adjustment", "sprocket"), 1000 to ImpactLevel.MEDIUM),
                Triple("FUEL_INJECTOR", listOf("injector", "carb", "carburetor"), 20000 to ImpactLevel.LOW),
                Triple("BRAKE", listOf("brake", "disc", "pad"), 10000 to ImpactLevel.LOW)
            )

            for ((_, keywords, specs) in priorities) {
                val (defaultInterval, impact) = specs
                val task = tasks.find { t -> keywords.any { k -> t.name.contains(k, true) || t.category.name.contains(k, true) } }

                if (task != null) {
                    val interval = if (task.intervalKilometers != null && task.intervalKilometers > 0) task.intervalKilometers else defaultInterval
                    val lastOdo = task.lastCompletedOdometer
                    if (lastOdo > 0) {
                        val kmSince = (currentOdo - lastOdo).toInt()
                        val overdueBy = kmSince - interval
                        val ratio = kmSince.toFloat() / interval.toFloat()

                        if (kmSince < 500) recentService = true

                        if (ratio > 0.7f) {
                            val msg = when {
                                ratio > 1.2f -> "Overdue by ${overdueBy}km."
                                ratio > 0.9f -> "Due very soon."
                                else -> "Approaching due date."
                            }
                            candidates.add(CauseCandidate(task.name, kmSince, interval, overdueBy, impact, msg))
                        }
                    }
                }
            }

            candidates.add(CauseCandidate("Tyre Pressure", 0, 0, 0, ImpactLevel.MEDIUM, "Quick free check."))
            val sorted = candidates.sortedByDescending { it.kmSinceLastService.toFloat() / it.normalIntervalKm.toFloat().coerceAtLeast(1f) }

            val primary = sorted.firstOrNull { it.kmSinceLastService.toFloat() / it.normalIntervalKm.toFloat().coerceAtLeast(1f) > 0.9f }
            val confidence = when {
                primary == null -> CorrelationConfidence.NONE
                primary.kmSinceLastService.toFloat() / primary.normalIntervalKm > 1.2f -> CorrelationConfidence.HIGH
                primary.kmSinceLastService.toFloat() / primary.normalIntervalKm > 0.9f -> CorrelationConfidence.MEDIUM
                else -> CorrelationConfidence.LOW
            }

            return CorrelationResult(primary, sorted.filter { it != primary }, confidence, recentService)
        }
    }

    class WhyEngine {
        fun explain(currentTrip: ValidTrip, prevTrip: ValidTrip?, trend: TrendResult, correlation: CorrelationResult): Pair<String, String> {
            val diffFromBaseline = trend.diffFromBaselinePct

            val whyBuilder = StringBuilder()
            val actionBuilder = StringBuilder()

            // Gate: Check if this was a manually logged trip without real GPS data
            val hasTelemetry = currentTrip.tripProfile != TripProfile.UNKNOWN && currentTrip.tripProfile != TripProfile.SHORT_ERRAND

            if (hasTelemetry) {
                val profileStr = currentTrip.tripProfile.name.lowercase(Locale.getDefault()).replace("_", " ")
                whyBuilder.append("Ride Profile: ")
                if (currentTrip.tripProfile.isCityType) {
                    whyBuilder.append("Mostly $profileStr. Stop-start traffic inherently reduces efficiency. ")
                } else if (currentTrip.tripProfile.isHighwayType) {
                    whyBuilder.append("Mostly $profileStr. Steady cruising speeds boosted efficiency. ")
                } else {
                    whyBuilder.append("Mixed riding conditions. ")
                }

                if (currentTrip.harshAccelCount > 0) {
                    whyBuilder.append("Telemetry logged ${currentTrip.harshAccelCount} harsh accelerations, increasing fuel burn. ")
                } else {
                    whyBuilder.append("Telemetry shows smooth throttle control. ")
                }
            } else {
                whyBuilder.append("Manual Log: No GPS telemetry was attached to this trip. ")
            }

            val currLocation = listOfNotNull(currentTrip.brand, currentTrip.pumpName).filter { it.isNotBlank() }.joinToString(" - ")

            if (currLocation.isNotEmpty()) {
                whyBuilder.append("Fuel Source: You burned fuel from $currLocation for this trip. ")
            }

            if (currentTrip.density != null && currentTrip.density > 0) {
                if (currentTrip.density < 720.0) {
                    whyBuilder.append("Recorded fuel density was low (${currentTrip.density} kg/m³), leading to faster burn. ")
                } else if (currentTrip.density in 730.0..755.0) {
                    whyBuilder.append("Recorded fuel density was optimal (${currentTrip.density} kg/m³). ")
                }
            }

            if (diffFromBaseline < 0f && correlation.primaryCause != null && correlation.primaryCause.componentName != "Tyre Pressure") {
                val cause = correlation.primaryCause
                whyBuilder.append("Mechanical: ${cause.componentName} was last serviced ${cause.kmSinceLastService} km ago. ")
            } else if (diffFromBaseline < 0f && correlation.recentServiceCompleted) {
                whyBuilder.append("Mechanical: Fresh parts/oil from your recent service are breaking in. ")
            }

            if (diffFromBaseline < 0f) {
                if (correlation.primaryCause != null && correlation.primaryCause.componentName != "Tyre Pressure") {
                    val cause = correlation.primaryCause
                    actionBuilder.append("Action Required: A worn ${cause.componentName} drastically increases drag or hurts combustion. ${cause.suggestionMessage}")
                } else if (diffFromBaseline < -5f) {
                    actionBuilder.append("Suggestion: No tracked parts are due. A drop this large usually points to under-inflated tyres, bad fuel, or dirty injectors. Check pressures first.")
                } else {
                    actionBuilder.append("Suggestion: Minor efficiency dip. A quick, free tyre pressure check can easily recover 2-3% mileage.")
                }
            } else {
                if (diffFromBaseline > 4f) {
                    actionBuilder.append("Keep it up: Your smooth riding style and current fuel choice are delivering peak engine performance.")
                } else {
                    actionBuilder.append("Status: Your engine is performing consistently in line with your learned baseline.")
                }
            }

            return Pair(whyBuilder.toString().trim(), actionBuilder.toString().trim())
        }
    }

    class ToneDecider {
        fun decide(trend: TrendResult, currentTrip: ValidTrip): Severity {
            val drop = trend.diffFromBaselinePct
            val effectiveDrop = if (currentTrip.tripProfile.isCityType || currentTrip.harshAccelCount >= 3 || currentTrip.pumpName != null) drop + 3f else drop

            return when {
                effectiveDrop >= 5f -> Severity.CELEBRATE
                effectiveDrop >= -3f -> Severity.OBSERVE
                effectiveDrop >= -7f -> Severity.SUGGEST
                effectiveDrop >= -12f -> Severity.WARNING
                else -> Severity.DANGER
            }
        }
    }

    class MasterInsightBuilder(
        private val whyEngine: WhyEngine = WhyEngine(),
        private val toneDecider: ToneDecider = ToneDecider()
    ) {
        fun build(currentTrip: ValidTrip, prevTrip: ValidTrip?, trend: TrendResult, correlation: CorrelationResult): SmartInsight {
            val severity = toneDecider.decide(trend, currentTrip)
            val (whyText, actionText) = whyEngine.explain(currentTrip, prevTrip, trend, correlation)

            val diffText = if (trend.diffFromLastPct >= 0) "up ${String.format(Locale.US, "%.1f", trend.diffFromLastPct)}%" else "down ${String.format(Locale.US, "%.1f", abs(trend.diffFromLastPct))}%"

            val msgBuilder = StringBuilder()
            msgBuilder.append("Completed Tank\n")
            msgBuilder.append("${String.format(Locale.US, "%.1f", currentTrip.mileage)} km/l → $diffText from last tank.\n\n")
            msgBuilder.append(whyText)

            if (actionText.isNotEmpty()) {
                msgBuilder.append("\n\n").append(actionText)
            }

            val title = when (severity) {
                Severity.CELEBRATE -> "Excellent Efficiency \uD83C\uDF89"
                Severity.OBSERVE -> "Efficiency Update \uD83D\uDCC8"
                Severity.SUGGEST -> "Mileage Drop Analysis \uD83D\uDD0D"
                Severity.WARNING -> "Mileage Warning ⚠️"
                Severity.DANGER -> "Critical Mileage Drop \uD83D\uDEA8"
                else -> "Tank Summary"
            }

            return SmartInsight(title, msgBuilder.toString().trim(), severity, 1.0f)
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
                if (trip.mileage >= baseline.baselineFor(trip.tripProfile)) {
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
                result.currentGoodStreak >= 2 && result.isNewRecord -> SmartInsight("New Record!", "Completed Tank\n${result.currentGoodStreak} tanks in a row above your average.\n\nYour previous best was ${result.bestEverStreak - 1}.", Severity.CELEBRATE, confidence)
                result.currentGoodStreak >= 2 -> SmartInsight("Tank Streak!", "Completed Tank\nYour last ${result.currentGoodStreak} fill-ups have been above average.\n\nBest ever streak: ${result.bestEverStreak} tanks", Severity.CELEBRATE, confidence)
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
                    val saved = expectedFuel - trip.fuel.toFloat()
                    savedLiters += saved
                    savedMoney += (saved * trip.costPerLitre)
                }
            }
            return EcoSavingsResult(abs(savedLiters), abs(savedMoney), savedLiters >= 0)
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
                    message = "Mileage dropped severely by ${String.format(java.util.Locale.US, "%.1f", devPct)}% below your $tripLabel baseline.",
                    severity = Severity.DANGER,
                    confidence = confidence
                )
                zScore < -2f -> SmartInsight(
                    title = "Unusual Mileage Drop",
                    message = "Mileage is ${String.format(java.util.Locale.US, "%.1f", devPct)}% below your $tripLabel baseline.",
                    severity = Severity.WARNING,
                    confidence = confidence
                )
                else -> null
            }
        }
    }

    class AlertSuppressor {
        fun shouldSuppress(
            insight: SmartInsight,
            currentTrip: ValidTrip,
            baseline: SegmentedBaseline
        ): Boolean {
            val profile = currentTrip.tripProfile
            if (insight.severity == Severity.DANGER) return false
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
            return when {
                diff >= SIGNIFICANT_DIFF_THRESHOLD_PCT -> {
                    SmartInsight("Highly Efficient Tank", "Completed Tank gave ${String.format(java.util.Locale.US, "%.1f", diff)}% better mileage than baseline.", Severity.GOOD, confidence)
                }
                diff <= -SIGNIFICANT_DIFF_THRESHOLD_PCT -> {
                    SmartInsight("Subpar Mileage", "Completed Tank gave ${String.format(java.util.Locale.US, "%.1f", abs(diff))}% worse mileage than baseline.", Severity.WARNING, confidence)
                }
                else -> null
            }
        }
    }

    class InsightEngine(
        private val vehicleLearningEngine: VehicleLearningEngine = VehicleLearningEngine(),
        private val segmentedBaselineLearner: SegmentedBaselineLearner = SegmentedBaselineLearner(),
        private val liveStateEngine: LiveStateEngine = LiveStateEngine(),
        private val trendAnalyzer: TrendAnalyzer = TrendAnalyzer(),
        private val maintenanceEngine: MaintenanceMileageCorrelationEngine = MaintenanceMileageCorrelationEngine(),
        private val masterInsightBuilder: MasterInsightBuilder = MasterInsightBuilder(),
        private val streakEngine: StreakEngine = StreakEngine(),
        private val ecoSavingsEngine: EcoSavingsEngine = EcoSavingsEngine(),
        private val pumpLearningEngine: PumpLearningEngine = PumpLearningEngine(),
        private val mileageAnalyticsEngine: MileageAnalyticsEngine = MileageAnalyticsEngine(),
        private val fuelQualityEngine: FuelQualityEngine = FuelQualityEngine(),
        private val tankEfficiencyEngine: TankEfficiencyEngine = TankEfficiencyEngine(),
        private val alertSuppressor: AlertSuppressor = AlertSuppressor()
    ) {

        fun analyze(
            logsWithSession: List<FuelLogWithSession>,
            currentOdo: Double,
            tankCapacity: Double,
            maintenanceTasks: List<MaintenanceTask> = emptyList()
        ): DashboardState {
            val validTrips = getValidTrips(logsWithSession)
            val profile = vehicleLearningEngine.learn(validTrips)
            val baseline = if (profile != null) segmentedBaselineLearner.learn(validTrips, profile) else null

            val gauge = liveStateEngine.calculate(currentOdo, tankCapacity, logsWithSession.map { it.fuelLog }, baseline)
            val insights = mutableListOf<SmartInsight>()

            if (validTrips.isNotEmpty() && profile != null && baseline != null) {
                val currentTrip = validTrips.last()
                val prevTrip = if (validTrips.size > 1) validTrips[validTrips.size - 2] else null

                if (validTrips.size < 2) {
                    insights.add(
                        SmartInsight(
                            title = "Baseline Established \uD83C\uDFAF",
                            message = "Completed Tank\n${String.format(Locale.US, "%.1f", currentTrip.mileage)} km/l\n\nYou've logged your first complete trip! Keep logging full tanks to unlock smart trends, telemetry analysis, and maintenance predictions.",
                            severity = Severity.INFO,
                            confidence = 1.0f
                        )
                    )
                } else {
                    val trend = trendAnalyzer.analyze(validTrips, baseline)
                    val correlation = maintenanceEngine.analyze(maintenanceTasks, currentOdo)
                    val masterInsight = masterInsightBuilder.build(currentTrip, prevTrip, trend, correlation)

                    insights.add(masterInsight)

                    streakEngine.analyze(validTrips, baseline, profile.confidenceScore)?.let { insights.add(it) }
                }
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