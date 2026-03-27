package com.example.motoguardian.core.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.pow // Ensuring kotlin.math.pow is explicitly imported

data class SensorData(val x: Float, val y: Float, val z: Float, val timestamp: Long = System.currentTimeMillis())

// Private extension function for Float.pow for convenience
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

    init {
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        detectionAccuracy = sensorCapabilityHelper.getDetectionAccuracyLevel()
    }

    fun startListening(crashCallback: () -> Unit) {
        onCrashDetected = crashCallback
        accelerometer?.also { acc ->
            sensorManager.registerListener(this, acc, SensorManager.SENSOR_DELAY_NORMAL)
        }
        gyroscope?.also { gyro ->
            sensorManager.registerListener(this, gyro, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    fun stopListening() {
        sensorManager.unregisterListener(this)
        onCrashDetected = null
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return

        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val data = SensorData(x, y, z)
                _accelerometerData.value = data
                
                // Basic crash detection logic (placeholder)
                // This logic is now adaptive based on sensor availability.
                when (detectionAccuracy) {
                    DetectionAccuracy.HIGH, DetectionAccuracy.MEDIUM -> {
                        // FUTURE: Implement a more advanced algorithm using gyroscope/gravity data.
                        // For now, we use the same reliable accelerometer-based detection.
                        val magnitude = kotlin.math.sqrt(x.pow(2) + y.pow(2) + z.pow(2))
                        if (magnitude > 30f) {
                            onCrashDetected?.invoke()
                        }
                    }
                    DetectionAccuracy.LOW -> {
                        // Basic fallback for devices with only an accelerometer.
                        val magnitude = kotlin.math.sqrt(x.pow(2) + y.pow(2) + z.pow(2))
                        if (magnitude > 30f) {
                            onCrashDetected?.invoke()
                        }
                    }
                    DetectionAccuracy.UNAVAILABLE -> { /* Do nothing, as this case is handled in the ViewModel */ }
                }
            }
            Sensor.TYPE_GYROSCOPE -> {
                val data = SensorData(event.values[0], event.values[1], event.values[2])
                _gyroscopeData.value = data
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Can be used to handle changes in sensor accuracy if needed
    }
}
