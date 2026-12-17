package com.brand.screenrec.recorder.engine

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import kotlin.math.sqrt

/**
 * Accelerometer-based shake-to-stop detector with configurable g-force sensitivity and debounce.
 */
class ShakeDetector(
    context: Context,
    private val onShakeDetected: () -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var thresholdG = 1.8f
    private var lastTriggerMs = 0L
    private var consecutivePeaks = 0
    private var registered = false

    fun start(sensitivityG: Float) {
        thresholdG = sensitivityG.coerceIn(1.1f, 3.5f)
        if (registered || accelerometer == null) return
        consecutivePeaks = 0
        registered = sensorManager?.registerListener(
            this,
            accelerometer,
            SensorManager.SENSOR_DELAY_GAME
        ) ?: false
        Log.i(TAG, "ShakeDetector started (threshold=${thresholdG}G, registered=$registered)")
    }

    fun updateSensitivity(sensitivityG: Float) {
        thresholdG = sensitivityG.coerceIn(1.1f, 3.5f)
    }

    fun stop() {
        if (!registered) return
        sensorManager?.unregisterListener(this)
        registered = false
        consecutivePeaks = 0
        Log.i(TAG, "ShakeDetector stopped")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return

        val x = event.values[0] / SensorManager.GRAVITY_EARTH
        val y = event.values[1] / SensorManager.GRAVITY_EARTH
        val z = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(x * x + y * y + z * z)

        val now = System.currentTimeMillis()
        if (gForce >= thresholdG) {
            consecutivePeaks++
            if (consecutivePeaks >= REQUIRED_PEAKS && (now - lastTriggerMs) > COOLDOWN_MS) {
                lastTriggerMs = now
                consecutivePeaks = 0
                Log.i(TAG, "Shake-to-stop triggered at ${gForce}G (threshold=${thresholdG}G)")
                onShakeDetected()
            }
        } else if (gForce < thresholdG * 0.75f) {
            consecutivePeaks = 0
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val TAG = "ShakeDetector"
        const val REQUIRED_PEAKS = 2
        const val COOLDOWN_MS = 1_500L
    }
}
