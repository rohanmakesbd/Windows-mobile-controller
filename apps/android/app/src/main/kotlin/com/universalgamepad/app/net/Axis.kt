package com.universalgamepad.app.net

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Converts a raw stick drag offset (in Compose's coordinate space, where
 * +y points DOWN the screen) into the wire protocol's convention, where
 * `y = +1.0` means UP, matching docs/STATUS.md's pinned design decision.
 *
 * [rawX]/[rawY] are the touch offset from the stick's center, in pixels.
 * [radiusPx] is the draggable radius of the stick (pixels). The result is
 * clamped to the unit circle so the magnitude never exceeds 1.0.
 */
fun invertStickAxis(rawX: Float, rawY: Float, radiusPx: Float): Pair<Float, Float> {
    if (radiusPx <= 0f) return 0f to 0f
    val nx = rawX / radiusPx
    // Compose: down is positive Y. Protocol: up is positive Y. Invert the sign.
    val ny = -(rawY / radiusPx)
    val mag = sqrt(nx * nx + ny * ny)
    return if (mag > 1f) (nx / mag) to (ny / mag) else nx to ny
}

/** Clamps a value into -1.0..=1.0, as the wire protocol requires for Axis messages. */
fun clampAxis(v: Float): Float = max(-1f, min(1f, v))
