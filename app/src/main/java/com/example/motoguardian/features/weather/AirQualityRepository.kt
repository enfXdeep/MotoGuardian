package com.example.motoguardian.features.weather

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Masks
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.ui.graphics.Color
import com.example.motoguardian.core.network.AqiLocation
import com.example.motoguardian.core.network.AqiRequest
import com.example.motoguardian.core.network.GoogleAqiService
import com.example.motoguardian.features.rides.AqiUiModel
import javax.inject.Inject

class AirQualityRepository @Inject constructor(
    private val aqiService: GoogleAqiService
) {

    private val apiKey = com.example.motoguardian.BuildConfig.WEATHER_API_KEY

    suspend fun getSmartAqi(lat: Double, lng: Double): AqiUiModel? {
        return try {
            // 1. Request LOCAL_AQI explicitly
            val request = AqiRequest(
                location = AqiLocation(lat, lng),
                extraComputations = listOf("LOCAL_AQI")
            )

            val response = aqiService.getAqi(apiKey, request)

            // 2. Prioritize the LOCAL index (e.g., "usa_epa", "india_cpcb")
            // If "uaqi" is the only thing returned, fallback to it.
            val index = response.indexes?.find { it.code != "uaqi" }
                ?: response.indexes?.firstOrNull()
                ?: return null

            // 3. Map data to UI
            val categoryText = index.category ?: "Unknown"

            // 4. Thresholds for Standard AQI (0-500 Scale like US EPA)
            val (suggestion, icon, color) = when {
                index.aqi <= 50 -> Triple(
                    "Great air quality! Enjoy the ride.",
                    Icons.Rounded.ThumbUp,
                    Color(0xFF4CAF50) // Green
                )
                index.aqi <= 100 -> Triple(
                    "Air is acceptable. Sensitive riders take care.",
                    Icons.Rounded.Warning,
                    Color(0xFFFFC107) // Yellow
                )
                index.aqi <= 150 -> Triple(
                    "Unhealthy for sensitive groups. Wear a mask.",
                    Icons.Rounded.Masks,
                    Color(0xFFFF9800) // Orange
                )
                index.aqi <= 200 -> Triple(
                    "Unhealthy air. Avoid long rides.",
                    Icons.Rounded.Warning,
                    Color(0xFFF44336) // Red
                )
                else -> Triple(
                    "Hazardous ($categoryText). Do not ride.",
                    Icons.Rounded.Warning,
                    Color(0xFF8E24AA) // Purple
                )
            }

            AqiUiModel(
                aqiIndex = index.aqi,
                category = categoryText,
                suggestion = suggestion,
                color = color,
                icon = icon
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}