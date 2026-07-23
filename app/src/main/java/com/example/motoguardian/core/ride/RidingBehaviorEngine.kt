package com.example.motoguardian.core.ride

import com.example.motoguardian.core.database.entity.RideSession
import com.example.motoguardian.core.database.entity.SpeedSample
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Calendar
import java.util.Locale

object RidingBehaviorEngine {

    data class RidingProfile(
        val score: Int,
        val scoreTrend: Int,        // Positive = improving, negative = declining, 0 = stable
        val label: String,
        val bestTimeLabel: String,
        val bestTimeReason: String,
        val topRouteLabel: String,
        val topRouteDetail: String,
        val topSpeedKmh: Int,
        val longestTripKm: Float,   // Float so we don't lose precision e.g. 12.4 km
        val saddleTimeHours: Int,
        val saddleTimeMinutes: Int  // Remainder minutes for display e.g. "14h 32m"
    )

    // ── Score thresholds ──────────────────────────────────────────────────────
    // Only things the rider controls are penalised.
    // Traffic and idle are environment factors — not penalised.
    private const val HARSH_ACCEL_PENALTY   = 6f   // per event
    private const val VARIANCE_THRESHOLD    = 80f  // below this = smooth
    private const val VARIANCE_PENALTY      = 0.12f // per unit above threshold
    private const val SCORE_MIN             = 20f
    private const val SCORE_MAX             = 100f

    // ── Trend window ──────────────────────────────────────────────────────────
    // Compare last 3 sessions vs previous 3 so trend shows up early
    private const val TREND_WINDOW         = 3

    fun analyzeRider(sessions: List<RideSession>): RidingProfile {
        if (sessions.isEmpty()) {
            return RidingProfile(
                score = 0,
                scoreTrend = 0,
                label = "No Data Yet",
                bestTimeLabel = "Keep riding!",
                bestTimeReason = "We need more data to find your best times.",
                topRouteLabel = "No Routes Yet",
                topRouteDetail = "Ride the same route multiple times to unlock commute analytics.",
                topSpeedKmh = 0,
                longestTripKm = 0f,
                saddleTimeHours = 0,
                saddleTimeMinutes = 0
            )
        }

        // ── 1. Riding Style Score ─────────────────────────────────────────────
        // Only penalise rider-controlled behaviour:
        //   → harsh acceleration (detected by accelerometer)
        //   → high speed variance (erratic throttle, lane weaving)
        // Traffic and idle are NOT penalised — they are environment, not rider behaviour.
        val recentSessions = sessions.sortedByDescending { it.startTime }.take(20)

        val scores = recentSessions.map { session ->
            var score = SCORE_MAX

            // Erratic speed changes — rider controlled
            if (session.speedVariance > VARIANCE_THRESHOLD) {
                score -= (session.speedVariance - VARIANCE_THRESHOLD) * VARIANCE_PENALTY
            }

            // Harsh acceleration events — rider controlled
            if (session.harshAccelerationCount > 0) {
                score -= session.harshAccelerationCount * HARSH_ACCEL_PENALTY
            }

            score.coerceIn(SCORE_MIN, SCORE_MAX).toInt()
        }

        // Current score = average of last 3 sessions (or fewer if not enough data)
        val currentWindow  = scores.take(TREND_WINDOW)
        val previousWindow = scores.drop(TREND_WINDOW).take(TREND_WINDOW)

        val finalScore    = currentWindow.average().toInt()
        val previousScore = if (previousWindow.isNotEmpty()) {
            previousWindow.average().toInt()
        } else {
            finalScore // No trend data yet
        }
        val scoreTrend = finalScore - previousScore

        // Labels now correctly align with score range SCORE_MIN(20) to SCORE_MAX(100)
        val label = when {
            finalScore >= 90 -> "Silky Smooth Rider 🏆"
            finalScore >= 75 -> "Balanced & Steady 👍"
            finalScore >= 60 -> "Spirited Rider ⚡"
            finalScore >= 40 -> "Aggressive Style 🔥"
            else             -> "Very Aggressive 🚨"
        }

        // ── 2. Best Time to Ride ──────────────────────────────────────────────
        // Find the time slot where traffic ratio is lowest relative to riding activity.
        // Uses normalised scoring so traffic (0-1) and speed (0-120+) don't clash.
        val cal = Calendar.getInstance()
        val timeSlots = sessions.groupBy {
            cal.timeInMillis = it.startTime
            when (cal.get(Calendar.HOUR_OF_DAY)) {
                in 5..9   -> "Morning (5am–9am)"
                in 10..15 -> "Mid-day (10am–3pm)"
                in 16..19 -> "Evening (4pm–7pm)"
                else      -> "Night (8pm–4am)"
            }
        }

        // Score each slot: lower traffic + higher avg speed = better
        // Normalise both to 0-1 range before combining
        val slotStats = timeSlots.mapValues { entry ->
            val avgTraffic = entry.value.map { it.trafficRatio }.average()   // already 0-1
            val avgSpeed   = entry.value.map { it.avgSpeedKmh.toDouble() }.average()
            // Normalise speed: assume 80 km/h is excellent open road
            val normSpeed  = (avgSpeed / 80.0).coerceIn(0.0, 1.0)
            // Combined: lower traffic + higher speed = lower score = better slot
            avgTraffic - normSpeed
        }

        val bestSlot = slotStats.minByOrNull { it.value }
        val worstSlot = slotStats.maxByOrNull { it.value }

        val bestTimeLabel  = bestSlot?.key ?: "Not enough data"
        val bestTimeReason = if (bestSlot != null && worstSlot != null && bestSlot.key != worstSlot.key) {
            val bestTraffic = timeSlots[bestSlot.key]?.map { it.trafficRatio }?.average() ?: 0.0
            val trafficPct  = (bestTraffic * 100).toInt()
            "Traffic is typically ${trafficPct}% lower in this window based on your riding history."
        } else {
            "Based on your history, this time yields the clearest roads."
        }

        // ── 3. Favourite Routes ───────────────────────────────────────────────
        // Canonical route key: always sort the two grid endpoints alphabetically
        // so A→B and B→A always produce the same key regardless of direction.
        val gson  = Gson()
        val type  = object : TypeToken<List<SpeedSample>>() {}.type
        val routes = mutableMapOf<String, MutableList<RideSession>>()

        for (session in sessions) {
            try {
                val samples: List<SpeedSample> = gson.fromJson(session.samplesJson, type)
                if (samples.size >= 2) {
                    val start = samples.first()
                    val end   = samples.last()

                    // Round to 2 decimal places ≈ 1.1km bucket
                    val startGrid = "${String.format(Locale.US, "%.2f", start.lat)}," +
                            "${String.format(Locale.US, "%.2f", start.lng)}"
                    val endGrid   = "${String.format(Locale.US, "%.2f", end.lat)}," +
                            "${String.format(Locale.US, "%.2f", end.lng)}"

                    // Canonical key — alphabetically smaller string always goes first
                    // This makes A→B and B→A resolve to the same bucket every time
                    val routeKey = if (startGrid <= endGrid) {
                        "$startGrid → $endGrid"
                    } else {
                        "$endGrid → $startGrid"
                    }

                    routes.getOrPut(routeKey) { mutableListOf() }.add(session)
                }
            } catch (e: Exception) {
                // Ignore parse errors — analytics should never crash the app
            }
        }

        // Only surfaces routes ridden more than once
        val topRoute = routes.entries
            .filter { it.value.size > 1 }
            .maxByOrNull { it.value.size }

        val topRouteLabel = if (topRoute != null) {
            "Frequent Commute · ${topRoute.value.size} trips"
        } else {
            "Exploring New Roads 🗺️"
        }

        val topRouteDetail = if (topRoute != null) {
            val avgSpd     = topRoute.value.map { it.avgSpeedKmh.toDouble() }.average().toInt()
            val avgTraffic = topRoute.value.map { it.trafficRatio }.average()
            val trafficText = when {
                avgTraffic > 0.3 -> "heavy traffic"
                avgTraffic > 0.15 -> "moderate traffic"
                else -> "clear roads"
            }
            val avgMileage = topRoute.value
                .filter { it.distanceKm > 0 }
                .map { it.distanceKm.toDouble() }
                .average()
                .let { if (it.isNaN()) null else it.toInt() }

            buildString {
                append("You average $avgSpd km/h on this route with $trafficText.")
                if (avgMileage != null) append(" Typical distance: ${avgMileage} km.")
            }
        } else {
            "Ride the same route multiple times to unlock commute analytics."
        }

        // ── 4. Trophy Room ────────────────────────────────────────────────────
        val topSpeedKmh   = sessions.maxOfOrNull { it.maxSpeedKmh }?.toInt() ?: 0
        val longestTripKm = sessions.maxOfOrNull { it.distanceKm } ?: 0f

        val totalMinutes      = sessions.sumOf { it.durationMinutes.toDouble() }
        val saddleTimeHours   = (totalMinutes / 60.0).toInt()
        val saddleTimeMinutes = (totalMinutes % 60.0).toInt()

        return RidingProfile(
            score            = finalScore,
            scoreTrend       = scoreTrend,
            label            = label,
            bestTimeLabel    = bestTimeLabel,
            bestTimeReason   = bestTimeReason,
            topRouteLabel    = topRouteLabel,
            topRouteDetail   = topRouteDetail,
            topSpeedKmh      = topSpeedKmh,
            longestTripKm    = longestTripKm,
            saddleTimeHours  = saddleTimeHours,
            saddleTimeMinutes = saddleTimeMinutes
        )
    }
}