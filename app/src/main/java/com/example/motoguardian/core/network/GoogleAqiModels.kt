package com.example.motoguardian.core.network

import com.google.gson.annotations.SerializedName

// The request body we send to Google
data class AqiRequest(
    val location: AqiLocation,
    // 👇 THIS IS THE MISSING KEY to get the Local (29) instead of Universal (80)
    val extraComputations: List<String> = listOf("LOCAL_AQI")
)

data class AqiLocation(
    val latitude: Double,
    val longitude: Double
)

// The response we get back
data class GoogleAqiResponse(
    @SerializedName("indexes") val indexes: List<AqiIndexResponse>?
)

data class AqiIndexResponse(
    @SerializedName("code") val code: String,       // e.g. "uaqi", "usa_epa"
    @SerializedName("displayName") val displayName: String,
    @SerializedName("aqi") val aqi: Int,            // The number (0-500)
    @SerializedName("category") val category: String?, // "Good", "Moderate"
    @SerializedName("dominantPollutant") val dominantPollutant: String?,
    @SerializedName("color") val color: AqiColorResponse?
)

data class AqiColorResponse(
    val red: Float?,
    val green: Float?,
    val blue: Float?
)