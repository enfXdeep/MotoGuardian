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

class RideSessionManager(
    private val locationProvider: LocationProvider,
    private val repository: RideSessionRepository,
    private val classifier: TripClassifier
) {
    // ── State exposed to UI ───────────────────────────────────────
    private val _rideState = MutableStateFlow<RideState>(RideState.Idle)
    val rideState: StateFlow<RideState> = _rideState.asStateFlow()

    private val _liveStats = MutableStateFlow<LiveRideStats?>(null)
    val liveStats: StateFlow<LiveRideStats?> = _liveStats.asStateFlow()

    // ── Internal state ────────────────────────────────────────────
    private val activeSamples = mutableListOf<SpeedSample>()
    private var sessionStartTime = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val gson = Gson()
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    // ── Interval bounds ───────────────────────────────────────────
    companion object {
        private const val MIN_INTERVAL_MS = 10_000L    // 10 seconds
        private const val MAX_INTERVAL_MS = 30_000L    // 30 seconds
        private const val MID_INTERVAL_MS = 20_000L    // 20 seconds

        // Speed change thresholds to decide interval
        private const val HIGH_SPEED_CHANGE = 25f
        private const val LOW_SPEED_CHANGE = 10f

        // GPS accuracy threshold — ignore noisy readings
        private const val MAX_ACCEPTABLE_ACCURACY_METERS = 25f
    }

    // ── Sealed state classes ──────────────────────────────────────
    sealed class RideState {
        object Idle : RideState()
        object Active : RideState()
        data class Completed(val session: RideSession) : RideState()
        data class Error(val message: String) : RideState()
    }

    // ── Live stats shown on Dashboard during ride ─────────────────
    data class LiveRideStats(
        val durationMinutes: Float,
        val distanceKm: Float,
        val currentSpeedKmh: Float,
        val avgSpeedKmh: Float,
        val maxSpeedKmh: Float,
        val trafficRatio: Float,
        val sampleCount: Int,
        val tripProfile: TripProfile
    )

    // ═════════════════════════════════════════════════════════════
    // PUBLIC API
    // ═════════════════════════════════════════════════════════════

    fun startRide() {
        if (_rideState.value is RideState.Active) return  // guard double tap

        activeSamples.clear()
        sessionStartTime = System.currentTimeMillis()
        _rideState.value = RideState.Active
        _liveStats.value = null

        // First sample immediately so UI shows data fast
        scheduleSample(MIN_INTERVAL_MS)
    }

    fun stopRide() {
        handler.removeCallbacksAndMessages(null)
        val endTime = System.currentTimeMillis()
        val durationMinutes = (endTime - sessionStartTime) / 60_000f

        // FIX: Lowered sample requirement to 2 (Since our interval can be up to 30s,
        // a 1-minute ride might perfectly legally only collect 2 samples!)
        if (activeSamples.size < 2 || durationMinutes < 1f) {
            _rideState.value = RideState.Idle
            _liveStats.value = null
            return
        }

        val session = buildSession(endTime)

        // Save to database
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
    // INTERNAL — SAMPLING
    // ═════════════════════════════════════════════════════════════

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

    // ═════════════════════════════════════════════════════════════
    // INTERNAL — ADAPTIVE INTERVAL
    // ═════════════════════════════════════════════════════════════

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

    // ═════════════════════════════════════════════════════════════
    // INTERNAL — LIVE STATS + SESSION BUILDER
    // ═════════════════════════════════════════════════════════════

    private fun updateLiveStats(latestSample: SpeedSample) {
        val durationMinutes = (System.currentTimeMillis() - sessionStartTime) / 60_000f
        val speeds = activeSamples.map { it.speedKmh }

        // FIX: Prevent NaN by ensuring the list isn't empty before calling .average()
        val movingSpeeds = speeds.filter { it > 2f }
        val avgSpeed = if (movingSpeeds.isNotEmpty()) movingSpeeds.average().toFloat() else 0f
        val maxSpeed = speeds.maxOrNull() ?: 0f

        val trafficRatio = activeSamples.count { it.speedKmh in 1f..15f }.toFloat() / activeSamples.size

        val distanceKm = avgSpeed * (durationMinutes / 60f)

        val liveProfile = classifier.classifyFromValues(
            avgSpeedKmh = avgSpeed,
            speedVariance = calculateVariance(speeds),
            trafficRatio = trafficRatio,
            durationMinutes = durationMinutes,
            sampleCount = activeSamples.size
        )

        _liveStats.value = LiveRideStats(
            durationMinutes = durationMinutes,
            distanceKm = distanceKm,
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

        val distanceKm = avgSpeed * (durationMinutes / 60f)

        var harshAccelCount = 0
        for (i in 1 until activeSamples.size) {
            val speedDiff = activeSamples[i].speedKmh - activeSamples[i - 1].speedKmh
            if (speedDiff > 15f) harshAccelCount++
        }

        val profile = classifier.classifyFromValues(
            avgSpeedKmh = avgSpeed,
            speedVariance = variance,
            trafficRatio = trafficRatio,
            durationMinutes = durationMinutes,
            sampleCount = activeSamples.size
        )

        val samplesJson = gson.toJson(activeSamples)

        return RideSession(
            startTime = sessionStartTime,
            endTime = endTime,
            durationMinutes = durationMinutes,
            distanceKm = distanceKm,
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