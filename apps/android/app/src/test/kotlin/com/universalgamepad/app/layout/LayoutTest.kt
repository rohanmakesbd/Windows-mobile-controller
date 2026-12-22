package com.universalgamepad.app.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {

    @Test
    fun `mouse buttons aim while held unless switched off`() {
        assertTrue(newButton("SYS_CLICK_LEFT", 0f, 0f).aimsWhileHeld)
        assertTrue(!newButton("KEY_SPACE", 0f, 0f).aimsWhileHeld)
        assertTrue(!newButton("SYS_CLICK_LEFT", 0f, 0f).copy(dragLook = false).aimsWhileHeld)
    }

    @Test
    fun `old layouts get swipe to look switched on`() {
        val old = layoutFromJson("""{"id":"a","profile_id":"demo","name":"Default"}""")!!
        assertTrue(old.swipeLook)
        assertEquals(1.0f, old.lookSensitivity)
    }

    @Test
    fun `fps set has both mouse buttons and stays on a small screen`() {
        val controls = fpsControls(widthPx = 1280f, heightPx = 720f, density = 2f)
        val actions = controls.filterIsInstance<Control.ButtonControl>().map { it.action }
        assertTrue(actions.containsAll(listOf("SYS_CLICK_LEFT", "SYS_CLICK_RIGHT")))
        controls.forEach {
            assertTrue(it.style.x >= 0f && it.style.x + it.style.width * 2f <= 1280f)
            assertTrue(it.style.y >= 0f && it.style.y + it.style.height * 2f <= 720f)
        }
    }

    @Test
    fun `dragging accumulates and stays on screen`() {
        val button = newButton("JUMP", 100f, 100f)
        var layout = newLayout("demo", "Default").copy(controls = listOf(button))
        repeat(3) { layout = layout.moved(button.id, 10f, -5f, 500f, 500f) }
        assertEquals(130f, layout.controls.single().style.x)
        assertEquals(85f, layout.controls.single().style.y)
        layout = layout.moved(button.id, 9999f, -9999f, 500f, 500f)
        assertEquals(500f, layout.controls.single().style.x)
        assertEquals(0f, layout.controls.single().style.y)
    }

    @Test
    fun `resizing keeps the shape and respects limits`() {
        val trigger = newTrigger("AIM", 0f, 0f)
        val layout = newLayout("demo", "Default").copy(controls = listOf(trigger))
        val bigger = layout.resized(trigger.id, 30f).controls.single().style
        assertEquals(150f, bigger.width)
        assertEquals(75f, bigger.height)
        assertEquals(MIN_CONTROL_DP, layout.resized(trigger.id, -999f).controls.single().style.width)
    }

    @Test
    fun `keyboard keys use the reserved action prefix`() {
        assertEquals("KEY_SPACE", KeyDef("SPACE", "Space").action)
        assertEquals("KEY_UP", arrowPad(0f, 0f).upAction)
    }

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
