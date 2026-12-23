package com.universalgamepad.app.ui.controller

import org.junit.Assert.assertEquals
import org.junit.Test

class GyroAimTest {

    @Test
    fun `turning left moves the mouse left and the other landscape mirrors the axes`() {
        // Positive rotation about the phone's x axis is a left turn in normal landscape.
        val (dx, dy) = gyroToMouse(1f, 0f, 0.01f, flipped = false, sensitivity = 1f)
        assertEquals(-9f, dx, 0.001f)
        assertEquals(0f, dy, 0.001f)
        val (flippedDx, _) = gyroToMouse(1f, 0f, 0.01f, flipped = true, sensitivity = 1f)
        assertEquals(9f, flippedDx, 0.001f)
    }

    @Test
    fun `a still hand does not drift`() {
        val (dx, dy) = gyroToMouse(0.01f, -0.015f, 0.01f, flipped = false, sensitivity = 3f)
        assertEquals(0f, dx, 0f)
        assertEquals(0f, dy, 0f)
    }
}
