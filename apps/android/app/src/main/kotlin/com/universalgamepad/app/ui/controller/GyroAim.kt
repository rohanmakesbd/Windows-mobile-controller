package com.universalgamepad.app.ui.controller

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import kotlin.math.abs

/** Mouse pixels for one radian of phone rotation at 100% camera speed. */
private const val PIXELS_PER_RADIAN = 900f
/** Rotation slower than this (rad/s) is sensor noise or an unsteady hand. */
private const val STILL = 0.02f

/**
 * Turns gyroscope rates (rad/s around the phone's own x and y axes) over [seconds] into mouse
 * movement, for a phone held in landscape. [flipped] is the other landscape, top to the right.
 */
fun gyroToMouse(rateX: Float, rateY: Float, seconds: Float, flipped: Boolean, sensitivity: Float): Pair<Float, Float> {
    val x = if (abs(rateX) < STILL) 0f else rateX
    val y = if (abs(rateY) < STILL) 0f else rateY
    val side = if (flipped) -1f else 1f
    val scale = PIXELS_PER_RADIAN * sensitivity * seconds * side
    return Pair(-x * scale, y * scale)
}

fun hasGyroscope(context: Context): Boolean =
    (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager)
        .getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null

/** While on screen, turning the phone moves the PC mouse. */
@Composable
fun GyroAim(sensitivity: Float, onMove: (Float, Float) -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val speed by rememberUpdatedState(sensitivity)
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val listener = object : SensorEventListener {
            private var lastNanos = 0L

            override fun onSensorChanged(event: SensorEvent) {
                val seconds = (event.timestamp - lastNanos) / 1_000_000_000f
                val first = lastNanos == 0L
                lastNanos = event.timestamp
                // A long gap means the sensor was paused; moving now would jump.
                if (first || seconds > 0.1f) return
                val flipped = view.display?.rotation == Surface.ROTATION_270
                val (dx, dy) = gyroToMouse(event.values[0], event.values[1], seconds, flipped, speed)
                if (dx != 0f || dy != 0f) onMove(dx, dy)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let {
            manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose { manager.unregisterListener(listener) }
    }
}
