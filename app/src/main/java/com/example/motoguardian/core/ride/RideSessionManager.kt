package com.example.motoguardian.core.ride

import com.example.motoguardian.core.database.entity.RideSession
import com.example.motoguardian.core.database.entity.SpeedSample
import com.example.motoguardian.core.location.LocationProvider
import com.example.motoguardian.core.repository.RideSessionRepository
import com.example.motoguardian.core.sensors.SensorData
import com.example.motoguardian.core.sensors.SensorDataManager
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

class RideSessionManager(
    private val locationProvider: LocationProvider,
    private val repository: RideSessionRepository,
    private val classifier: TripClassifier,
    private val sensorDataManager: SensorDataManager
) {
    private val _rideState = MutableStateFlow<RideState>(RideState.Idle)
    val rideState: StateFlow<RideState> = _rideState.asStateFlow()

    private val _liveStats = MutableStateFlow<LiveRideStats?>(null)
    val liveStats: StateFlow<LiveRideStats?> = _liveStats.asStateFlow()

    private val activeSamples = mutableListOf<SpeedSample>()

    // ── Time & Distance Tracking Variables ──
    private var sessionStartTime = 0L
    private var totalPausedTimeMs = 0L
    private var pauseStartTime = 0L
    private var accumulatedDistanceKm = 0f // OPTIMIZATION: Running total to save battery
    private var smoothedSpeedKmh = 0f      // OPTIMIZATION: Low-pass filter for UI

    // ── Physics Tracking Variables ──
    private var sensorJob: Job? = null
    private var harshAccelCount = 0
    private var harshBrakeCount = 0
    private var totalGForceDeviation = 0f
    private var gForceSampleCount = 0
    private var lastHarshEventTime = 0L

    private val gson = Gson()
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    companion object {
        private const val MAX_ACCEPTABLE_ACCURACY_METERS = 25f
    }

    sealed class RideState {
        object Idle : RideState()
        object Active : RideState()
        object Paused : RideState()
        data class Completed(val session: RideSession) : RideState()
        data class Error(val message: String) : RideState()
    }

    data class LiveRideStats(
        val durationMinutes: Float,
        val distanceKm: Float,
        val currentSpeedKmh: Float,
        val avgSpeedKmh: Float,
        val maxSpeedKmh: Float,
        val trafficRatio: Float,
        val sampleCount: Int,
        val tripProfile: TripProfile,
        val harshAccelCount: Int,
        val harshBrakeCount: Int,
        val roadQuality: String
    )

    // ═════════════════════════════════════════════════════════════
    // PUBLIC API
    // ═════════════════════════════════════════════════════════════

    fun startRide() {
        if (_rideState.value is RideState.Active || _rideState.value is RideState.Paused) return

        activeSamples.clear()
        sessionStartTime = System.currentTimeMillis()
        totalPausedTimeMs = 0L
        pauseStartTime = 0L
        accumulatedDistanceKm = 0f
        smoothedSpeedKmh = 0f

        harshAccelCount = 0
        harshBrakeCount = 0
        totalGForceDeviation = 0f
        gForceSampleCount = 0

        _rideState.value = RideState.Active
        _liveStats.value = null

        startContinuousTracking()
        startPhysicsEngine()
    }

    fun pauseRide() {
        if (_rideState.value !is RideState.Active) return

        locationProvider.stopLocationUpdates()
        stopPhysicsEngine()

        pauseStartTime = System.currentTimeMillis()
        smoothedSpeedKmh = 0f // Snap to 0 when paused
        _rideState.value = RideState.Paused

        _liveStats.value = _liveStats.value?.copy(currentSpeedKmh = 0f)
    }

    fun resumeRide() {
        if (_rideState.value !is RideState.Paused) return

        totalPausedTimeMs += (System.currentTimeMillis() - pauseStartTime)
        pauseStartTime = 0L
        _rideState.value = RideState.Active

        startContinuousTracking()
        startPhysicsEngine()
    }

    fun stopRide() {
        locationProvider.stopLocationUpdates()
        stopPhysicsEngine()

        val endTime = System.currentTimeMillis()
        val durationMinutes = getActiveDurationMinutes(endTime)

        if (activeSamples.size < 2 || durationMinutes < 1f) {
            _rideState.value = RideState.Idle
            _liveStats.value = null
            return
        }

        val session = buildSession(endTime, durationMinutes)

        coroutineScope.launch {
            repository.saveSession(session)
        }

        _rideState.value = RideState.Completed(session)
        _liveStats.value = null
    }

    fun resetState() {
        _rideState.value = RideState.Idle
    }

    // ═════════════════════════════════════════════════════════════
    // INTERNAL — TRACKING ENGINES
    // ═════════════════════════════════════════════════════════════

    private fun startContinuousTracking() {
        locationProvider.startLocationUpdates(
            intervalMs = 1000L,
            onUpdate = { location ->
                if (location.accuracy <= MAX_ACCEPTABLE_ACCURACY_METERS) {
                    val rawSpeed = if (location.hasSpeed()) location.speed * 3.6f else 0f
                    val speedKmh = if (rawSpeed < 3f) 0f else rawSpeed

                    // SMOOTHING: Low-pass filter for buttery smooth UI updates
                    smoothedSpeedKmh = if (smoothedSpeedKmh == 0f || speedKmh == 0f) {
                        speedKmh // Snap instantly if we are just starting or stopping
                    } else {
                        (smoothedSpeedKmh * 0.7f) + (speedKmh * 0.3f)
                    }

                    // ACCUMULATION: Calculate distance dynamically (O(1)) instead of looping (O(n))
                    if (activeSamples.isNotEmpty()) {
                        val lastSample = activeSamples.last()
                        accumulatedDistanceKm += haversine(
                            lastSample.lat, lastSample.lng,
                            location.latitude, location.longitude
                        )
                    }

                    val sample = SpeedSample(
                        speedKmh = speedKmh, // Save true raw speed for backend logic
                        lat = location.latitude,
                        lng = location.longitude,
                        timestamp = System.currentTimeMillis(),
                        accuracyMeters = location.accuracy
                    )
                    activeSamples.add(sample)
                    updateLiveStats(sample, smoothedSpeedKmh)
                }
            },
            onFailure = {
                // Tracking failed temporarily, keep going
            }
        )
    }

    private fun startPhysicsEngine() {
        sensorJob = coroutineScope.launch {
            sensorDataManager.accelerometerData.collect { data ->
                data?.let { processSensorData(it) }
            }
        }
    }

    private fun stopPhysicsEngine() {
        sensorJob?.cancel()
    }

    private fun processSensorData(data: SensorData) {
        val magnitude = sqrt(data.x.pow(2) + data.y.pow(2) + data.z.pow(2))
        val gForce = magnitude / 9.81f
        val deviation = abs(gForce - 1f)

        // Always accumulate deviation for the overall "Road Quality" calculation
        totalGForceDeviation += deviation
        gForceSampleCount++

        if (deviation > 0.3f) {
            val now = System.currentTimeMillis()
            if (now - lastHarshEventTime > 3000) {

                val recentSpeeds = activeSamples.takeLast(2)
                if (recentSpeeds.size == 2) {
                    val currentSpeed = recentSpeeds.last().speedKmh
                    val prevSpeed = recentSpeeds.first().speedKmh
                    val speedDiff = currentSpeed - prevSpeed

                    // FIX 1: The "Parked Guard". If the bike is basically stopped (under 5 km/h),
                    // ignore G-force spikes. This prevents phone taps or mounting from registering!
                    if (currentSpeed < 5f && prevSpeed < 5f) {
                        return
                    }

                    // FIX 2: Cross-reference the IMU G-Force spike with the actual GPS speed delta.
                    if (abs(speedDiff) > 4f) {
                        lastHarshEventTime = now
                        if (speedDiff > 0) harshAccelCount++ else harshBrakeCount++
                    }
                }
                // FIX 3: Removed the flawed `else { harshAccelCount++ }` fallback.
                // If we don't have enough GPS data to prove we are moving, we ignore the physical bump.
            }
        }
    }

    private fun getRoadQuality(): String {
        val avgDev = if (gForceSampleCount > 0) totalGForceDeviation / gForceSampleCount else 0f
        return when {
            avgDev < 0.06f -> "Smooth"
            avgDev < 0.15f -> "Normal"
            else -> "Bumpy"
        }
    }

    // ═════════════════════════════════════════════════════════════
    // INTERNAL — HAVERSINE DISTANCE MATH
    // ═════════════════════════════════════════════════════════════

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val r = 6371.0 // Earth radius in kilometers
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
                kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
                kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
        val c = 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
        return (r * c).toFloat()
    }

    // ═════════════════════════════════════════════════════════════
    // INTERNAL — LIVE STATS + SESSION BUILDER
    // ═════════════════════════════════════════════════════════════

    private fun getActiveDurationMinutes(currentTime: Long): Float {
        var pausedSoFar = totalPausedTimeMs
        if (_rideState.value is RideState.Paused) {
            pausedSoFar += (currentTime - pauseStartTime)
        }
        val activeMs = (currentTime - sessionStartTime) - pausedSoFar
        return activeMs / 60_000f
    }

    private fun updateLiveStats(latestSample: SpeedSample, displaySpeed: Float) {
        val durationMinutes = getActiveDurationMinutes(System.currentTimeMillis())
        val speeds = activeSamples.map { it.speedKmh }

        val movingSpeeds = speeds.filter { it > 2f }
        val avgSpeed = if (movingSpeeds.isNotEmpty()) movingSpeeds.average().toFloat() else 0f
        val maxSpeed = speeds.maxOrNull() ?: 0f

        val trafficRatio = activeSamples.count { it.speedKmh in 1f..15f }.toFloat() / activeSamples.size

        val liveProfile = classifier.classifyFromValues(
            avgSpeedKmh = avgSpeed,
            speedVariance = calculateVariance(speeds),
            trafficRatio = trafficRatio,
            durationMinutes = durationMinutes,
            sampleCount = activeSamples.size
        )

        _liveStats.value = LiveRideStats(
            durationMinutes = durationMinutes,
            distanceKm = accumulatedDistanceKm, // Fast O(1) lookup
            currentSpeedKmh = displaySpeed,     // Smooth UI speed
            avgSpeedKmh = avgSpeed,
            maxSpeedKmh = maxSpeed,
            trafficRatio = trafficRatio,
            sampleCount = activeSamples.size,
            tripProfile = liveProfile,
            harshAccelCount = harshAccelCount,
            harshBrakeCount = harshBrakeCount,
            roadQuality = getRoadQuality()
        )
    }

    private fun buildSession(endTime: Long, activeDurationMinutes: Float): RideSession {
        val speeds = activeSamples.map { it.speedKmh }
        val movingSpeeds = speeds.filter { it > 2f }
        val avgSpeed = if (movingSpeeds.isNotEmpty()) movingSpeeds.average().toFloat() else 0f
        val maxSpeed = speeds.maxOrNull() ?: 0f
        val variance = calculateVariance(speeds)

        val trafficRatio = activeSamples.count { it.speedKmh in 1f..15f }.toFloat() / activeSamples.size
        val idleRatio = activeSamples.count { it.speedKmh < 1f }.toFloat() / activeSamples.size

        val profile = classifier.classifyFromValues(
            avgSpeedKmh = avgSpeed,
            speedVariance = variance,
            trafficRatio = trafficRatio,
            durationMinutes = activeDurationMinutes,
            sampleCount = activeSamples.size
        )

        val samplesJson = gson.toJson(activeSamples)

        return RideSession(
            startTime = sessionStartTime,
            endTime = endTime,
            durationMinutes = activeDurationMinutes,
            distanceKm = accumulatedDistanceKm, // Fast O(1) lookup
            avgSpeedKmh = avgSpeed,
            maxSpeedKmh = maxSpeed,
            speedVariance = variance,
            trafficRatio = trafficRatio,
            idleRatio = idleRatio,
            tripProfile = profile.name,
            harshAccelerationCount = harshAccelCount,
            isSaved = true,
            samplesJson = samplesJson
        )
    }

    private fun calculateVariance(speeds: List<Float>): Float {
        if (speeds.size < 2) return 0f
        val mean = speeds.average().toFloat()
        return speeds.map { (it - mean).pow(2) }.average().toFloat()
    }
}