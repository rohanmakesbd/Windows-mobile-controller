package com.universalgamepad.app.net

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs

class AxisTest {

    private fun near(a: Float, b: Float, eps: Float = 0.001f) = abs(a - b) < eps

    @Test
    fun `dragging straight up on screen (negative compose y) yields positive protocol y`() {
        // Compose: finger moves up => rawY is negative (toward smaller y).
        val (x, y) = invertStickAxis(rawX = 0f, rawY = -50f, radiusPx = 50f)
        assertEquals(0f, x)
        assertEquals(true, near(1.0f, y))
    }

    @Test
    fun `dragging straight down on screen yields negative protocol y`() {
        val (x, y) = invertStickAxis(rawX = 0f, rawY = 50f, radiusPx = 50f)
        assertEquals(0f, x)
        assertEquals(true, near(-1.0f, y))
    }

    @Test
    fun `dragging past the radius is clamped to the unit circle, not just each axis`() {
        val (x, y) = invertStickAxis(rawX = 100f, rawY = -100f, radiusPx = 50f)
        val mag = kotlin.math.sqrt(x * x + y * y)
        assertEquals(true, near(1.0f, mag, 0.01f))
    }

    @Test
    fun `zero radius never divides by zero`() {
        val (x, y) = invertStickAxis(rawX = 10f, rawY = 10f, radiusPx = 0f)
        assertEquals(0f, x)
        assertEquals(0f, y)
    }

    @Test
    fun `clampAxis keeps values inside -1 to 1`() {
        assertEquals(1f, clampAxis(5f))
        assertEquals(-1f, clampAxis(-5f))
        assertEquals(0.3f, clampAxis(0.3f))
    }
}
