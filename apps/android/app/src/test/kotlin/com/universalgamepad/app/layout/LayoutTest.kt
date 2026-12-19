package com.universalgamepad.app.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {

    @Test
    fun `a layout with one of every control type round trips through json`() {
        val layout = newLayout(profileId = "demo", name = "On Foot").copy(
            controls = listOf(
                newButton("JUMP", 10f, 20f),
                newStick("MOVE", 30f, 40f),
                newDpad("DPAD", 50f, 60f),
                newTrigger("AIM", 70f, 80f),
            )
        )
        val json = layout.toJson()
        val decoded = layoutFromJson(json)
        assertEquals(layout, decoded)
    }

    @Test
    fun `malformed layout json returns null instead of throwing`() {
        assertNull(layoutFromJson("{ this is not valid json"))
        assertNull(layoutFromJson("""{"id":"x"}""")) // missing required fields
    }

    @Test
    fun `duplicated control gets a new id and an offset position`() {
        val original = newButton("JUMP", 100f, 100f)
        val dup = original.duplicated()
        assertNotEquals(original.id, dup.id)
        assertTrue(dup.style.x > original.style.x)
        assertTrue(dup.style.y > original.style.y)
        assertEquals(original.action, (dup as Control.ButtonControl).action)
    }

    @Test
    fun `dpad expands one base action into four directional actions`() {
        val dpad = newDpad("MOVE", 0f, 0f)
        assertEquals("MOVE_UP", dpad.upAction)
        assertEquals("MOVE_DOWN", dpad.downAction)
        assertEquals("MOVE_LEFT", dpad.leftAction)
        assertEquals("MOVE_RIGHT", dpad.rightAction)
    }

    @Test
    fun `withStyle preserves the control's own fields`() {
        val button = newButton("FIRE", 0f, 0f)
        val moved = button.withStyle(button.style.copy(x = 999f)) as Control.ButtonControl
        assertEquals("FIRE", moved.action)
        assertEquals(999f, moved.style.x)
    }

    @Test
    fun `two freshly created controls never collide on id`() {
        val a = newButton("A", 0f, 0f)
        val b = newButton("A", 0f, 0f)
        assertNotEquals(a.id, b.id)
    }
}
