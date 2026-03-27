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
        val scoreTrend: Int, // Positive means improving, negative means declining
        val label: String,
        val bestTimeLabel: String,
        val bestTimeReason: String,
        val topRouteLabel: String,
        val topRouteDetail: String
    )

    fun analyzeRider(sessions: List<RideSession>): RidingProfile {
        if (sessions.isEmpty()) {
            return RidingProfile(
                score = 0,
                scoreTrend = 0,
                label = "No Data Yet",
                bestTimeLabel = "Keep riding!",
                bestTimeReason = "We need more data to find your best times.",
                topRouteLabel = "No Routes",
                topRouteDetail = "Ride more to detect favorite routes."
            )
        }

        // 1. RIDING STYLE SCORE & TREND
        val recentSessions = sessions.sortedByDescending { it.startTime }.take(20)
        val scores = recentSessions.map { session ->
            var score = 100f
            // Deduct for chaotic acceleration/braking (variance)
            if (session.speedVariance > 60f) score -= (session.speedVariance - 60f) * 0.15f
            // Deduct for excessive stop-and-go (idle)
            if (session.idleRatio > 0.1f) score -= (session.idleRatio * 100) * 0.4f
            // Deduct for heavy traffic crawling
            if (session.trafficRatio > 0.15f) score -= (session.trafficRatio * 100) * 0.3f
            // Deduct heavily for aggressive throttle twists (5 pts per event)
            if (session.harshAccelerationCount > 0) score -= (session.harshAccelerationCount * 5f)

            score.coerceIn(40f, 100f).toInt()
        }

        val finalScore = if (scores.isNotEmpty()) scores.take(5).average().toInt() else 0
        val previousScore = if (scores.size > 5) scores.drop(5).take(5).average().toInt() else finalScore
        val scoreTrend = finalScore - previousScore

        val label = when {
            finalScore >= 90 -> "Silky Smooth Rider"
            finalScore >= 75 -> "Balanced & Steady"
            finalScore >= 60 -> "Aggressive / Fast"
            else -> "Heavy Traffic Crawler"
        }

        // 2. BEST TIME TO RIDE
        val cal = Calendar.getInstance()
        val timeSlots = sessions.groupBy {
            cal.timeInMillis = it.startTime
            when (cal.get(Calendar.HOUR_OF_DAY)) {
                in 5..9 -> "Morning (5am - 9am)"
                in 10..15 -> "Mid-day (10am - 3pm)"
                in 16..19 -> "Evening (4pm - 7pm)"
                else -> "Night (8pm - 4am)"
            }
        }

        // Find the slot with lowest traffic ratio and highest average speed
        val bestSlot = timeSlots.mapValues { entry ->
            val avgTraffic = entry.value.map { it.trafficRatio }.average()
            val avgSpeed = entry.value.map { it.avgSpeedKmh }.average()
            (avgTraffic * 100) - avgSpeed // Lower score is better
        }.minByOrNull { it.value }

        val bestTimeLabel = bestSlot?.key ?: "Unknown"
        val bestTimeReason = "Based on your history, this time yields the least traffic and best flow."

        // 3. FAVORITE ROUTES (GPS Grid Grouping)
        val gson = Gson()
        val type = object : TypeToken<List<SpeedSample>>() {}.type

        val routes = mutableMapOf<String, MutableList<RideSession>>()

        for (session in sessions) {
            try {
                val samples: List<SpeedSample> = gson.fromJson(session.samplesJson, type)
                if (samples.size >= 2) {
                    val start = samples.first()
                    val end = samples.last()

                    // Round coordinates to 2 decimal places (creates a ~1.1km geographical bucket)
                    // This perfectly groups commutes together without heavy math!
                    val startGrid = "${String.format(Locale.US, "%.2f", start.lat)},${String.format(Locale.US, "%.2f", start.lng)}"
                    val endGrid = "${String.format(Locale.US, "%.2f", end.lat)},${String.format(Locale.US, "%.2f", end.lng)}"

                    // Treat A->B and B->A as the same route
                    val isReturn = routes.keys.contains("$endGrid to $startGrid")
                    val routeKey = if (isReturn) "$endGrid to $startGrid" else "$startGrid to $endGrid"

                    routes.getOrPut(routeKey) { mutableListOf() }.add(session)
                }
            } catch (e: Exception) {
                // Ignore parse errors for analytics
            }
        }

        val topRoute = routes.entries.filter { it.value.size > 1 }.maxByOrNull { it.value.size }
        val topRouteLabel = if (topRoute != null) {
            "Frequent Commute (${topRoute.value.size} trips)"
        } else {
            "Exploring New Roads"
        }

        val topRouteDetail = if (topRoute != null) {
            val avgSpd = topRoute.value.map { it.avgSpeedKmh }.average().toInt()
            val avgTraffic = topRoute.value.map { it.trafficRatio }.average()
            val trafficText = if (avgTraffic > 0.2) "heavy traffic" else "clear roads"
            "You average $avgSpd km/h on this route with mostly $trafficText."
        } else {
            "Ride the same route multiple times to unlock commute analytics."
        }

        return RidingProfile(finalScore, scoreTrend, label, bestTimeLabel, bestTimeReason, topRouteLabel, topRouteDetail)
    }
}