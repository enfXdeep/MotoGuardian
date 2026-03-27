package com.example.motoguardian.core.ride

import android.os.Handler
import android.os.Looper
import com.example.motoguardian.core.database.entity.RideSession
import com.example.motoguardian.core.database.entity.SpeedSample
import com.example.motoguardian.core.location.LocationProvider
import com.example.motoguardian.core.repository.RideSessionRepository
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.pow
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class RideSessionManager(
    private val locationProvider: LocationProvider,
    private val repository: RideSessionRepository,
    private val classifier: TripClassifier
) {
    private val _rideState = MutableStateFlow<RideState>(RideState.Idle)
    val rideState: StateFlow<RideState> = _rideState.asStateFlow()

    private val _liveStats = MutableStateFlow<LiveRideStats?>(null)
    val liveStats: StateFlow<LiveRideStats?> = _liveStats.asStateFlow()

    private val activeSamples = mutableListOf<SpeedSample>()
    private var sessionStartTime = 0L
    private var harshAccelerationCount = 0
    private var lastSpeedKmh = 0f
    private val handler = Handler(Looper.getMainLooper())
    private val gson = Gson()
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    companion object {
        private const val MIN_INTERVAL_MS = 10_000L
        private const val MAX_INTERVAL_MS = 30_000L
        private const val MID_INTERVAL_MS = 20_000L
        private const val HIGH_SPEED_CHANGE = 25f
        private const val LOW_SPEED_CHANGE = 10f
        private const val MAX_ACCEPTABLE_ACCURACY_METERS = 25f
    }

    sealed class RideState {
        object Idle : RideState()
        object Active : RideState()
        data class Completed(val session: RideSession) : RideState()
        data class Error(val message: String) : RideState()
    }

    data class LiveRideStats(
        val durationMinutes: Float,
        val distanceKm: Float,           // NEW: Live Distance
        val currentSpeedKmh: Float,
        val avgSpeedKmh: Float,
        val maxSpeedKmh: Float,
        val trafficRatio: Float,
        val sampleCount: Int,
        val tripProfile: TripProfile
    )

    fun startRide() {
        if (_rideState.value is RideState.Active) return

        activeSamples.clear()
        sessionStartTime = System.currentTimeMillis()
        harshAccelerationCount = 0
        lastSpeedKmh = 0f
        _rideState.value = RideState.Active
        _liveStats.value = null

        scheduleSample(MIN_INTERVAL_MS)
    }

    fun stopRide() {
        handler.removeCallbacksAndMessages(null)
        val endTime = System.currentTimeMillis()
        val durationMinutes = (endTime - sessionStartTime) / 60_000f

        if (activeSamples.size < 5 || durationMinutes < 10f) {
            _rideState.value = RideState.Idle
            _liveStats.value = null
            return
        }

        val session = buildSession(endTime)

        // Put state into completed so UI can grab the session for the Summary Popup
        _rideState.value = RideState.Completed(session)
        _liveStats.value = null
    }

    fun resetState() {
        _rideState.value = RideState.Idle
    }

    private fun scheduleSample(delayMs: Long) {
        if (_rideState.value !is RideState.Active) return

        handler.postDelayed({
            locationProvider.getCurrentLocation(
                onSuccess = { location ->
                    if (location.accuracy <= MAX_ACCEPTABLE_ACCURACY_METERS) {
                        val sample = SpeedSample(
                            speedKmh = location.speed * 3.6f,
                            lat = location.latitude,
                            lng = location.longitude,
                            timestamp = System.currentTimeMillis(),
                            accuracyMeters = location.accuracy
                        )
                        activeSamples.add(sample)
                        updateLiveStats(sample)
                    }
                    scheduleSample(getNextInterval())
                },
                onFailure = {
                    scheduleSample(MIN_INTERVAL_MS)
                }
            )
        }, delayMs)
    }

    private fun getNextInterval(): Long {
        if (activeSamples.size < 3) return MIN_INTERVAL_MS

        val recentSpeeds = activeSamples.takeLast(3).map { it.speedKmh }
        val speedChange = (recentSpeeds.maxOrNull() ?: 0f) - (recentSpeeds.minOrNull() ?: 0f)
        val currentSpeed = recentSpeeds.last()

        return when {
            speedChange > HIGH_SPEED_CHANGE -> MIN_INTERVAL_MS
            speedChange in LOW_SPEED_CHANGE..HIGH_SPEED_CHANGE -> MID_INTERVAL_MS
            speedChange < LOW_SPEED_CHANGE && currentSpeed > 50f -> MAX_INTERVAL_MS
            speedChange < LOW_SPEED_CHANGE && currentSpeed < 15f -> MAX_INTERVAL_MS
            else -> MID_INTERVAL_MS
        }
    }

    // --- MATHEMATICAL DISTANCE CALCULATION ---
    private fun calculateDistanceKm(): Float {
        var distance = 0f
        for (i in 0 until activeSamples.size - 1) {
            val s1 = activeSamples[i]
            val s2 = activeSamples[i + 1]
            distance += haversine(s1.lat, s1.lng, s2.lat, s2.lng)
        }
        return distance
    }

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val r = 6371.0 // Earth radius in km
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return (r * c).toFloat()
    }

    private fun updateLiveStats(latestSample: SpeedSample) {
        val speedDiff = latestSample.speedKmh - lastSpeedKmh
        if (speedDiff > 20f && activeSamples.size > 1) {
            harshAccelerationCount++
        }
        lastSpeedKmh = latestSample.speedKmh

        val durationMinutes = (System.currentTimeMillis() - sessionStartTime) / 60_000f
        val speeds = activeSamples.map { it.speedKmh }
        val avgSpeed = speeds.filter { it > 2f }.average().toFloat()
        val maxSpeed = speeds.maxOrNull() ?: 0f
        val trafficRatio = activeSamples.count { it.speedKmh in 1f..15f }.toFloat() / activeSamples.size

        val liveProfile = classifier.classifyFromValues(
            avgSpeedKmh = avgSpeed,
            speedVariance = calculateVariance(speeds),
            trafficRatio = trafficRatio,
            durationMinutes = durationMinutes,
            sampleCount = activeSamples.size
        )

        val currentDistance = calculateDistanceKm()

        _liveStats.value = LiveRideStats(
            durationMinutes = durationMinutes,
            distanceKm = currentDistance, // Updates live in UI
            currentSpeedKmh = latestSample.speedKmh,
            avgSpeedKmh = avgSpeed,
            maxSpeedKmh = maxSpeed,
            trafficRatio = trafficRatio,
            sampleCount = activeSamples.size,
            tripProfile = liveProfile
        )
    }

    private fun buildSession(endTime: Long): RideSession {
        val speeds = activeSamples.map { it.speedKmh }
        val movingSpeeds = speeds.filter { it > 2f }
        val avgSpeed = if (movingSpeeds.isNotEmpty()) movingSpeeds.average().toFloat() else 0f
        val maxSpeed = speeds.maxOrNull() ?: 0f
        val variance = calculateVariance(speeds)

        val trafficRatio = activeSamples.count { it.speedKmh in 1f..15f }.toFloat() / activeSamples.size
        val idleRatio = activeSamples.count { it.speedKmh < 1f }.toFloat() / activeSamples.size
        val durationMinutes = (endTime - sessionStartTime) / 60_000f

        val profile = classifier.classifyFromValues(
            avgSpeedKmh = avgSpeed,
            speedVariance = variance,
            trafficRatio = trafficRatio,
            durationMinutes = durationMinutes,
            sampleCount = activeSamples.size
        )

        val samplesJson = gson.toJson(activeSamples)
        val finalDistance = calculateDistanceKm()

        return RideSession(
            startTime = sessionStartTime,
            endTime = endTime,
            durationMinutes = durationMinutes,
            distanceKm = finalDistance, // Saved to DB
            avgSpeedKmh = avgSpeed,
            maxSpeedKmh = maxSpeed,
            speedVariance = variance,
            trafficRatio = trafficRatio,
            idleRatio = idleRatio,
            tripProfile = profile.name,
            harshAccelerationCount = harshAccelerationCount,
            samplesJson = samplesJson
        )
    }

    private fun calculateVariance(speeds: List<Float>): Float {
        if (speeds.size < 2) return 0f
        val mean = speeds.average().toFloat()
        return speeds.map { (it - mean).pow(2) }.average().toFloat()
    }
}