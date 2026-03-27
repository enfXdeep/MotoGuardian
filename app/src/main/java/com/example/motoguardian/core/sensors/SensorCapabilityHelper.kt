package com.example.motoguardian.core.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager

/**
 * Enum representing the potential accuracy of the crash detection system
 * based on the availability of on-device motion sensors.
 */
enum class DetectionAccuracy {
    /** All key sensors are available for the most reliable detection. */
    HIGH,
    /** A reduced set of sensors is available, providing moderate reliability. */
    MEDIUM,
    /** Only the basic sensor is available, providing low reliability. */
    LOW,
    /** The necessary sensors for detection are not available on this device. */
    UNAVAILABLE
}

/**
 * A helper class to check the availability of motion sensors on the device
 * and determine a resulting accuracy level for crash detection.
 *
 * @param context The application context to access system services.
 */
class SensorCapabilityHelper(context: Context) {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    /**
     * Checks for the availability of key motion sensors.
     * @return A [DetectionAccuracy] enum value representing the reliability of detection.
     */
    fun getDetectionAccuracyLevel(): DetectionAccuracy {
        val hasAccelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        val hasGyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
        val hasGravity = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY) != null
        val hasLinearAcceleration = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION) != null

        // If the most basic sensor is missing, detection is not possible.
        if (!hasAccelerometer) {
            return DetectionAccuracy.UNAVAILABLE
        }

        // Use either gravity or linear acceleration as a key secondary sensor.
        val hasSecondarySensor = hasGravity || hasLinearAcceleration

        return when {
            // High accuracy requires the full suite for cross-validation.
            hasGyroscope && hasSecondarySensor -> DetectionAccuracy.HIGH
            // Medium accuracy can work without the gyroscope but needs gravity/linear acceleration.
            hasSecondarySensor -> DetectionAccuracy.MEDIUM
            // Low accuracy is a fallback to just the accelerometer.
            else -> DetectionAccuracy.LOW
        }
    }
}
