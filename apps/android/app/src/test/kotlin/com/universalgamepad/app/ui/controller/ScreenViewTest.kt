package com.universalgamepad.app.ui.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenViewTest {
    // A 100x50 picture in a 200x200 view: twice the size, with 50 px black bars above and below.
    private val view = ScreenView(200f, 200f, 100f, 50f)

    @Test
    fun mapsTouchesInsideThePictureAndRejectsTheBars() {
        assertEquals(0f to 0f, view.toPc(0f, 50f))
        assertEquals(0.5f to 0.5f, view.toPc(100f, 100f))
        assertEquals(1f to 1f, view.toPc(200f, 150f))
        assertNull(view.toPc(100f, 20f))
        assertEquals(0.5f to 0f, view.toPcClamped(100f, 20f))
    }

    @Test
    fun zoomKeepsThePointUnderTheFingers() {
        val zoomed = view.pinched(2f, 150f, 100f, 0f, 0f)
        assertEquals(2f, zoomed.zoom, 0f)
        assertEquals(view.toPc(150f, 100f), zoomed.toPc(150f, 100f))
    }

    @Test
    fun zoomAndPanStayInBounds() {
        val far = view.pinched(100f, 100f, 100f, 10_000f, 10_000f)
        assertEquals(MAX_SCREEN_ZOOM, far.zoom, 0f)
        assertEquals(0f to 0f, far.toPc(0f, 0f))
        assertEquals(view, far.pinched(0.001f, 100f, 100f, 50f, 50f))
    }
}
