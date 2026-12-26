package com.gunnarss.kaleidoscope

import kotlin.concurrent.Volatile
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * How the device is held and moved. Axes are Android's: x to the right of the screen, y to its top and
 * z out of it. Sensor callbacks write from their thread, and [Scene] reads from the render thread.
 */
class Motion {
    /** Accelerometer reading in m/s², so a device standing upright and still reads (0, 9.8, 0). */
    @Volatile
    private var acceleration = Acceleration(0f, STANDARD_GRAVITY)

    /** Rotation around z in rad/s, or null on a device without a gyroscope. */
    @Volatile
    private var gyroscope: Float? = null

    private var lastRoll: Float? = null

    fun onAcceleration(x: Float, y: Float) {
        acceleration = Acceleration(x, y)
    }

    fun onRotationRate(z: Float) {
        gyroscope = z
    }

    /** Which way loose pieces are pulled, in g. Shaking shows up here too, since they lag behind the device. */
    val pullX: Float get() = -acceleration.x / STANDARD_GRAVITY
    val pullY: Float get() = -acceleration.y / STANDARD_GRAVITY

    /** Radians that the device turned around z over the last [dt] seconds. Call once per frame. */
    fun takeTurn(dt: Float): Float {
        gyroscope?.let { return it * dt }

        // Without a gyroscope, gravity gives the angle, except when the device lies flat.
        val (x, y) = acceleration
        if (hypot(x, y) < 2f) {
            lastRoll = null
            return 0f
        }
        val roll = atan2(x, y)
        val turn = lastRoll?.let { wrapAngle(roll - it) } ?: 0f
        lastRoll = roll
        return turn
    }

    private data class Acceleration(val x: Float, val y: Float)

    private companion object {
        const val STANDARD_GRAVITY = 9.81f
    }
}

internal const val TAU = (2 * PI).toFloat()

internal fun wrapAngle(angle: Float): Float {
    val wrapped = angle.mod(TAU)
    return if (wrapped > TAU / 2) wrapped - TAU else wrapped
}
