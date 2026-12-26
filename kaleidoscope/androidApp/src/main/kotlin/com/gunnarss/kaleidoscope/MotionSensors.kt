package com.gunnarss.kaleidoscope

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface

/** Feeds the accelerometer and gyroscope into a [Motion]. */
class MotionSensors(private val context: Context, private val motion: Motion) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)

    fun start() {
        listOf(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE)
            .mapNotNull(manager::getDefaultSensor)
            .forEach { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() = manager.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        when (event.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> motion.onRotationRate(z)
            // Sensor axes stay with the device, so turn them along with the screen.
            Sensor.TYPE_ACCELEROMETER -> when (context.display.rotation) {
                Surface.ROTATION_90 -> motion.onAcceleration(-y, x)
                Surface.ROTATION_180 -> motion.onAcceleration(-x, -y)
                Surface.ROTATION_270 -> motion.onAcceleration(y, -x)
                else -> motion.onAcceleration(x, y)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
}
