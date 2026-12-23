package com.universalgamepad.app.ui.controller

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class TiltSteerTest {
    /** Accelerometer reading of an upright landscape phone turned right by [degrees]. */
    private fun direction(degrees: Double, current: Int = 0, flipped: Boolean = false): Int {
        val side = if (flipped) -1f else 1f
        val x = side * (9.81 * cos(Math.toRadians(degrees))).toFloat()
        val y = side * (9.81 * sin(Math.toRadians(degrees))).toFloat()
        return tiltDirection(x, y, 0f, flipped, current)
    }

    @Test
    fun smallTiltDoesNothing() = assertEquals(0, direction(5.0))

    @Test
    fun tiltingPressesThatSide() {
        assertEquals(1, direction(20.0))
        assertEquals(-1, direction(-20.0))
        assertEquals(1, direction(20.0, flipped = true))
    }

    @Test
    fun heldKeyStaysUntilNearlyStraight() {
        assertEquals(1, direction(10.0, current = 1))
        assertEquals(0, direction(10.0))
        assertEquals(0, direction(5.0, current = 1))
    }

    @Test
    fun pressAngleCanBeChanged() {
        // About 9 degrees of tilt.
        assertEquals(0, tiltDirection(9.68f, 1.53f, 0f, false, 0))
        assertEquals(1, tiltDirection(9.68f, 1.53f, 0f, false, 0, pressDegrees = 6f))
        assertEquals(0, tiltDirection(9.68f, 1.53f, 0f, false, 1, pressDegrees = 30f))
    }

    @Test
    fun leaningThePhoneBackDoesNotNeedABiggerTurn() {
        // Leaned 60 degrees back from upright, then turned like a wheel by 16 degrees.
        val g = 9.81 * cos(Math.toRadians(60.0))
        val x = (g * cos(Math.toRadians(16.0))).toFloat()
        val y = (g * sin(Math.toRadians(16.0))).toFloat()
        val z = (9.81 * sin(Math.toRadians(60.0))).toFloat()
        assertEquals(1, tiltDirection(x, y, z, false, 0))
        assertEquals(-1, tiltDirection(x, -y, z, false, 0))
        assertEquals(1, tiltDirection(-x, -y, z, true, 0))
    }

    @Test
    fun flatPhoneStillSteersByRaisingOneSide() {
        val y = (9.81 * sin(Math.toRadians(20.0))).toFloat()
        val z = (9.81 * cos(Math.toRadians(20.0))).toFloat()
        assertEquals(1, tiltDirection(0f, y, z, false, 0))
        assertEquals(0, tiltDirection(0f, 0f, 9.81f, false, 0))
    }
}
