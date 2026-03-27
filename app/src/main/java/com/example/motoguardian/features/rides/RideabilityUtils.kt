package com.example.motoguardian.features.rides

import androidx.compose.ui.graphics.Color
import com.example.motoguardian.features.weather.WeatherData

data class RideScore(
    val score: Int, // 0 to 100
    val label: String, // "Perfect", "Good", "Risky", "Do Not Ride"
    val color: Color,
    val reasons: List<String> // Why the score is low (e.g., "High Rain Chance")
)

object RideabilityCalculator {

    fun calculate(weather: WeatherData, aqi: Int?): RideScore {
        var score = 100
        val reasons = mutableListOf<String>()

        // 1. RAIN CHECK (Critical Factor)
        // Format usually: "10%" -> Remove % and parse
        val rainChance = weather.rainChance.replace("%", "").toIntOrNull() ?: 0
        if (rainChance >= 70) {
            score = 10
            reasons.add("Heavy Rain Expected")
        } else if (rainChance >= 40) {
            score -= 40
            reasons.add("High Chance of Rain")
        } else if (rainChance >= 20) {
            score -= 15
            reasons.add("Slight Rain Risk")
        }

        // 2. AQI CHECK
        if (aqi != null) {
            if (aqi > 200) {
                score -= 40
                reasons.add("Hazardous Air Quality")
            } else if (aqi > 150) {
                score -= 25
                reasons.add("Poor Air Quality")
            } else if (aqi > 100) {
                score -= 10
                reasons.add("Moderate Pollution")
            }
        }

        // 3. TEMPERATURE CHECK (Comfort)
        val temp = weather.temperature.replace("°", "").replace("C", "").trim().toIntOrNull() ?: 25
        if (temp > 40) {
            score -= 20
            reasons.add("Extreme Heat")
        } else if (temp < 5) {
            score -= 30
            reasons.add("Freezing Cold")
        } else if (temp < 12) {
            score -= 10
            reasons.add("Chilly Weather")
        }

        // 4. WIND CHECK
        val wind = weather.windSpeed.replace("km/h", "").trim().toIntOrNull() ?: 0
        if (wind > 50) {
            score -= 50
            reasons.add("Dangerous Winds")
        } else if (wind > 30) {
            score -= 20
            reasons.add("Strong Crosswinds")
        }

        // Clamp score between 0 and 100
        score = score.coerceIn(0, 100)

        // Determine Label & Color
        val (label, color) = when {
            score >= 90 -> "Perfect Condition" to Color(0xFF4CAF50) // Green
            score >= 75 -> "Good to Ride" to Color(0xFF8BC34A) // Light Green
            score >= 50 -> "Caution Advised" to Color(0xFFFFC107) // Amber
            score >= 30 -> "Risky Conditions" to Color(0xFFFF9800) // Orange
            else -> "Not Recommended" to Color(0xFFF44336) // Red
        }

        return RideScore(score, label, color, reasons)
    }
}