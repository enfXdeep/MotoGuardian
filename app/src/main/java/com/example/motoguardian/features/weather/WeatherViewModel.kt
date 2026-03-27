package com.example.motoguardian.features.weather

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.util.Log
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dagger.hilt.android.lifecycle.HiltViewModel
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.logging.*
import io.ktor.client.request.*
import io.ktor.serialization.kotlinx.json.*
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.SerialName
import kotlin.math.roundToInt

// --- DATA CLASSES ---

@Serializable
data class CurrentConditions(
    @SerialName("temperature") val temperature: TemperatureData? = null,
    @SerialName("feelsLikeTemperature") val feelsLike: TemperatureData? = null,
    @SerialName("wind") val wind: WindData? = null,
    @SerialName("weatherCondition") val condition: WeatherCondition? = null
)

@Serializable
data class WeatherCondition(
    @SerialName("description") val description: ConditionDescription? = null
)

@Serializable
data class ConditionDescription(
    @SerialName("text") val text: String? = null
)

@Serializable
data class TemperatureData(
    @SerialName("degrees") val degrees: Double? = null
)

@Serializable
data class WindData(
    @SerialName("speed") val speed: SpeedData? = null
)

@Serializable
data class SpeedData(
    @SerialName("value") val value: Double? = null
)

@Serializable
data class DailyForecastResponse(
    @SerialName("forecastDays") val forecastDays: List<ForecastDay>? = null
)

@Serializable
data class ForecastDay(
    @SerialName("daytimeForecast") val daytimeForecast: DaytimeForecast? = null
)

@Serializable
data class DaytimeForecast(
    @SerialName("precipitation") val precipitation: PrecipitationData? = null
)

@Serializable
data class PrecipitationData(
    @SerialName("probability") val probability: ProbabilityData? = null
)

@Serializable
data class ProbabilityData(
    @SerialName("percent") val percent: Int? = null
)

// --- UI STATE MODEL ---

data class WeatherData(
    val temperature: String = "--",
    val condition: String = "Loading...",
    val conditionIcon: ImageVector = Icons.Default.Refresh,
    val feelsLike: String = "--",
    val rainChance: String = "--",
    val windSpeed: String = "--",
    val location: String = "Loading..."
)

@HiltViewModel
class WeatherViewModel @Inject constructor(
    application: Application,
    private val airQualityRepository: AirQualityRepository
) : AndroidViewModel(application) {

    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(application)

    // Now secure!
    private val apiKey = com.example.motoguardian.BuildConfig.WEATHER_API_KEY

    private val _weatherData = MutableStateFlow(WeatherData())
    val weatherData: StateFlow<WeatherData> = _weatherData

    private val _aqiData = MutableStateFlow<com.example.motoguardian.features.rides.AqiUiModel?>(null)
    val aqiData: StateFlow<com.example.motoguardian.features.rides.AqiUiModel?> = _aqiData.asStateFlow()

    private val client = HttpClient(CIO) {
        install(ContentNegotiation) {
            json(Json {
                prettyPrint = true
                isLenient = true
                ignoreUnknownKeys = true
            })
        }
        install(Logging) {
            logger = Logger.DEFAULT
            level = LogLevel.BODY
        }
    }

    // --- UPDATED: Smarter Location Name Logic ---
    private fun getCityName(context: Context, location: Location): String {
        return try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = geocoder.getFromLocation(location.latitude, location.longitude, 1)
            val address = addresses?.firstOrNull()

            if (address != null) {
                // Try to get City, otherwise fallback to Sub-Admin Area (District)
                val city = address.locality ?: address.subAdminArea ?: "Unknown City"

                // Try to get State/Province, otherwise fallback to Country
                val region = address.adminArea ?: address.countryName

                // Combine them: "Mountain View, California" or "Kolkata, West Bengal"
                if (!region.isNullOrEmpty()) {
                    "$city, $region"
                } else {
                    city
                }
            } else {
                "Unknown Location"
            }
        } catch (e: Exception) {
            Log.e("WeatherViewModel", "Failed to get city name", e)
            "Location Error"
        }
    }

    fun fetchWeatherAndAqi(context: Context) {
        viewModelScope.launch {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                try {
                    var location = fusedLocationClient.lastLocation.await()
                    if (location == null) {
                        location = fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
                    }

                    if (location != null) {
                        val lat = location.latitude
                        val lng = location.longitude

                        val currentUrl = "https://weather.googleapis.com/v1/currentConditions:lookup?location.latitude=$lat&location.longitude=$lng&key=$apiKey"
                        val forecastUrl = "https://weather.googleapis.com/v1/forecast/days:lookup?location.latitude=$lat&location.longitude=$lng&days=1&key=$apiKey"

                        val currentDeferred = async {
                            try { client.get(currentUrl).body<CurrentConditions>() } catch(e: Exception) { null }
                        }
                        val forecastDeferred = async {
                            try { client.get(forecastUrl).body<DailyForecastResponse>() } catch(e: Exception) { null }
                        }

                        val currentResponse = currentDeferred.await()
                        val forecastResponse = forecastDeferred.await()

                        if (currentResponse != null) {
                            val cityName = getCityName(getApplication(), location)
                            val conditionText = currentResponse.condition?.description?.text ?: "Clear"
                            val windVal = currentResponse.wind?.speed?.value?.roundToInt()
                            val rainChanceVal = forecastResponse?.forecastDays?.firstOrNull()
                                ?.daytimeForecast?.precipitation?.probability?.percent

                            _weatherData.value = WeatherData(
                                temperature = "${currentResponse.temperature?.degrees?.roundToInt() ?: "--"}°C",
                                condition = conditionText,
                                conditionIcon = mapWeatherIcon(conditionText),
                                feelsLike = "${currentResponse.feelsLike?.degrees?.roundToInt() ?: "--"}°C",
                                rainChance = "${rainChanceVal ?: 0}%",
                                windSpeed = "${windVal ?: "--"} km/h",
                                location = cityName
                            )
                        } else {
                            _weatherData.value = _weatherData.value.copy(condition = "Service Unavailable")
                        }

                        val aqiResult = airQualityRepository.getSmartAqi(location.latitude, location.longitude)
                        _aqiData.value = aqiResult

                    } else {
                        _weatherData.value = _weatherData.value.copy(condition = "Location unavailable")
                    }
                } catch (e: Exception) {
                    Log.e("WeatherViewModel", "Fetch failed: ${e.message}", e)
                    _weatherData.value = _weatherData.value.copy(condition = "Error: Check Logs")
                }
            } else {
                _weatherData.value = _weatherData.value.copy(condition = "Permission needed")
            }
        }
    }

    private fun mapWeatherIcon(condition: String): ImageVector {
        val c = condition.lowercase()
        return when {
            c.contains("sunny") || c.contains("clear") -> Icons.Default.WbSunny
            c.contains("cloudy") || c.contains("overcast") -> Icons.Default.Cloud
            c.contains("rain") || c.contains("drizzle") -> Icons.Default.WaterDrop
            c.contains("storm") || c.contains("thunder") -> Icons.Default.Thunderstorm
            c.contains("haze") || c.contains("fog") || c.contains("mist") -> Icons.Default.FilterHdr
            c.contains("snow") || c.contains("ice") -> Icons.Default.AcUnit
            else -> Icons.Default.WbSunny
        }
    }

    override fun onCleared() {
        super.onCleared()
        client.close()
    }
}
