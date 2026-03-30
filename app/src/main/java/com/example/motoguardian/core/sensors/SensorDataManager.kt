package com.example.motoguardian.core.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.pow
import kotlin.math.sqrt

data class SensorData(
    val x: Float,
    val y: Float,
    val z: Float,
    val timestamp: Long = System.currentTimeMillis()
)

private fun Float.pow(n: Int): Float = this.toDouble().pow(n.toDouble()).toFloat()

class SensorDataManager(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensorCapabilityHelper = SensorCapabilityHelper(context)
    private val detectionAccuracy: DetectionAccuracy

    private var accelerometer: Sensor? = null
    private var gyroscope: Sensor? = null

    private val _accelerometerData = MutableStateFlow<SensorData?>(null)
    val accelerometerData: StateFlow<SensorData?> = _accelerometerData

    private val _gyroscopeData = MutableStateFlow<SensorData?>(null)
    val gyroscopeData: StateFlow<SensorData?> = _gyroscopeData

    private var onCrashDetected: (() -> Unit)? = null

    // ── Speed gate — updated externally by RideSessionManager via SosViewModel ──
    @Volatile var currentSpeedKmh: Float = 0f

    // ── Sensitivity — 1=Low, 2=Medium, 3=High ────────────────────────────────
    var sensitivityLevel: Int = 2

    // ── Two-phase detection state ─────────────────────────────────────────────
    private var freeFallDetectedAt: Long = 0L
    private var impactDetectedAt: Long = 0L
    private val postImpactSamples = mutableListOf<Float>()

    // ── Gyroscope roll tracking ───────────────────────────────────────────────
    private var highRotationDetectedAt: Long = 0L

    // ── Impact threshold based on sensitivity ─────────────────────────────────
    private val impactThreshold: Float
        get() = when (sensitivityLevel) {
            1 -> 35f    // Low — only severe crashes
            3 -> 22f    // High — catches lighter crashes
            else -> 28f // Medium — default
        }

    companion object {
        private const val FREE_FALL_THRESHOLD = 3f       // Near-zero G = likely free fall
        private const val FREE_FALL_WINDOW_MS = 500L     // Impact must follow within 500ms
        private const val GYRO_ROLL_THRESHOLD = 4f       // rad/s = significant tumble
        private const val GYRO_ROLL_WINDOW_MS = 800L     // Sustained roll window ms
        private const val POST_IMPACT_SAMPLES = 5        // Samples to collect after impact
        private const val STILLNESS_MAX = 12f            // Upper bound for "phone is still"
        private const val STILLNESS_MIN = 7f             // Lower bound for "phone is still"
        private const val MIN_SPEED_KMH = 10f            // Below this: ignore detection entirely
        private const val LOW_SPEED_THRESHOLD_KMH = 30f  // Raise bar in low-speed zone
    }

    init {
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        detectionAccuracy = sensorCapabilityHelper.getDetectionAccuracyLevel()
    }

    fun startListening(crashCallback: () -> Unit) {
        onCrashDetected = crashCallback
        resetDetectionState()

        // Use SENSOR_DELAY_GAME for faster response than SENSOR_DELAY_NORMAL
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        gyroscope?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stopListening() {
        sensorManager.unregisterListener(this)
        onCrashDetected = null
        resetDetectionState()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> handleAccelerometer(event)
            Sensor.TYPE_GYROSCOPE -> handleGyroscope(event)
        }
    }

    private fun handleAccelerometer(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val magnitude = sqrt(x.pow(2) + y.pow(2) + z.pow(2))

        _accelerometerData.value = SensorData(x, y, z)

        // ── Speed gate ────────────────────────────────────────────────────────
        // A crash at standstill is impossible on a moving vehicle.
        // Ignore all detection when moving below minimum speed.
        if (currentSpeedKmh < MIN_SPEED_KMH) {
            resetDetectionState()
            return
        }

        val now = System.currentTimeMillis()

        // ── Collecting post-impact stillness samples ──────────────────────────
        // Once we have a candidate impact, collect a few more readings
        // to decide if the phone actually stopped (crash) or kept moving (bump).
        if (impactDetectedAt > 0L) {
            postImpactSamples.add(magnitude)
            if (postImpactSamples.size >= POST_IMPACT_SAMPLES) {
                evaluatePostImpact()
            }
            return
        }

        // ── Phase 1: Free fall detection ──────────────────────────────────────
        // During a fall, the phone is briefly weightless → magnitude near zero.
        if (magnitude < FREE_FALL_THRESHOLD) {
            freeFallDetectedAt = now
            return
        }

        // ── Phase 2: Impact spike after free fall ─────────────────────────────
        // A real crash = free fall immediately followed by a hard impact.
        // Speed bumps and potholes produce impact without the free fall phase.
        val effectiveThreshold = if (currentSpeedKmh < LOW_SPEED_THRESHOLD_KMH) {
            impactThreshold + 8f  // Raise bar at lower speeds — harder to trigger
        } else {
            impactThreshold
        }

        if (freeFallDetectedAt > 0L
            && magnitude > effectiveThreshold
            && (now - freeFallDetectedAt) < FREE_FALL_WINDOW_MS
        ) {
            // Candidate impact detected — start collecting stillness samples
            impactDetectedAt = now
            postImpactSamples.clear()
            return
        }

        // Reset free fall phase if window has expired without an impact
        if (freeFallDetectedAt > 0L && (now - freeFallDetectedAt) >= FREE_FALL_WINDOW_MS) {
            freeFallDetectedAt = 0L
        }
    }

    private fun handleGyroscope(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val rotationRate = sqrt(x.pow(2) + y.pow(2) + z.pow(2))

        _gyroscopeData.value = SensorData(x, y, z)

        // Gyroscope roll detection only meaningful at HIGH accuracy
        // and only after we already have a candidate impact
        if (detectionAccuracy != DetectionAccuracy.HIGH) return
        if (impactDetectedAt == 0L) return

        val now = System.currentTimeMillis()

        // Sustained high rotation after impact = bike is tumbling
        // This is the strongest signal of a real motorcycle crash
        if (rotationRate > GYRO_ROLL_THRESHOLD) {
            if (highRotationDetectedAt == 0L) {
                highRotationDetectedAt = now
            } else if ((now - highRotationDetectedAt) > GYRO_ROLL_WINDOW_MS) {
                // Confirmed sustained tumble — fire immediately, don't wait for stillness check
                fireCrashDetected()
            }
        } else {
            highRotationDetectedAt = 0L
        }
    }

    private fun evaluatePostImpact() {
        // A real crash → phone comes to rest → magnitude returns near 9.8 (gravity only)
        // A speed bump → bike keeps moving → magnitude stays erratic
        val avgMagnitude = postImpactSamples.average().toFloat()
        val isPhoneStill = avgMagnitude in STILLNESS_MIN..STILLNESS_MAX

        if (isPhoneStill) {
            fireCrashDetected()
        } else {
            // Phone still moving — likely a bump, not a crash
            resetDetectionState()
        }
    }

    private fun fireCrashDetected() {
        // Null out callback immediately to prevent double-firing
        val callback = onCrashDetected
        onCrashDetected = null
        resetDetectionState()
        callback?.invoke()
    }

    private fun resetDetectionState() {
        freeFallDetectedAt = 0L
        impactDetectedAt = 0L
        postImpactSamples.clear()
        highRotationDetectedAt = 0L
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}