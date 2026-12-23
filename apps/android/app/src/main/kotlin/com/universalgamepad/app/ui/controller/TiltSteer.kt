package com.universalgamepad.app.ui.controller

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt

/** Which keys tilting presses. */
enum class TiltKeys(val label: String, val left: String?, val right: String?) {
    OFF("Tilt: Off", null, null),
    AD("Tilt: A/D", "KEY_A", "KEY_D"),
    ARROWS("Tilt: ◀▶", "KEY_LEFT", "KEY_RIGHT"),
}

/** Degrees of tilt that press a key; the player can change it within the range. */
const val DEFAULT_TILT_DEGREES = 12
val TILT_DEGREES_RANGE = 6..30
const val TILT_STEP = 2

/** The key is let go at this share of the press angle, which stops flickering. */
private const val RELEASE_SHARE = 2f / 3f

/** Smallest share of gravity used as the wheel's "down" when the phone is close to flat. */
private const val FLAT_FLOOR = 0.5f

/**
 * Steering direction (-1 left, 0 straight, 1 right) from the accelerometer of a phone held in
 * landscape. [flipped] is the other landscape, top to the right. [current] is the direction held now and [pressDegrees] the tilt that
 * presses a key.
 */
fun tiltDirection(
    x: Float,
    y: Float,
    z: Float,
    flipped: Boolean,
    current: Int,
    pressDegrees: Float = DEFAULT_TILT_DEGREES.toFloat(),
): Int {
    val release = pressDegrees * RELEASE_SHARE
    val side = if (flipped) -1f else 1f
    // The turn of the wheel is measured in the screen's own plane, so leaning the phone back does
    // not shrink it. The floor keeps a nearly flat phone, where x is close to zero, from jumping.
    val floor = sqrt(x * x + y * y + z * z) * FLAT_FLOOR
    val degrees = Math.toDegrees(atan2(side * y, max(abs(x), floor)).toDouble()).toFloat()
    return when {
        degrees > pressDegrees -> 1
        degrees < -pressDegrees -> -1
        current == 1 && degrees > release -> 1
        current == -1 && degrees < -release -> -1
        else -> 0
    }
}

fun hasAccelerometer(context: Context): Boolean =
    (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager)
        .getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null

/** While on screen, tilting the phone like a steering wheel holds the left or right key. */
@Composable
fun TiltSteer(keys: TiltKeys, pressDegrees: Float, onButton: (String, Boolean) -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val send by rememberUpdatedState(onButton)
    DisposableEffect(keys, pressDegrees, lifecycle) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        var held = 0

        fun steer(next: Int) {
            if (next == held) return
            fun keyFor(direction: Int) = when (direction) {
                -1 -> keys.left
                1 -> keys.right
                else -> null
            }
            keyFor(held)?.let { send(it, false) }
            keyFor(next)?.let { send(it, true) }
            held = next
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val flipped = view.display?.rotation == Surface.ROTATION_270
                steer(tiltDirection(event.values[0], event.values[1], event.values[2], flipped, held, pressDegrees))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        // Never leave a key held on the PC while the app is in the background.
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                sensor?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                manager.unregisterListener(listener)
                steer(0)
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            manager.unregisterListener(listener)
            steer(0)
        }
    }
}
