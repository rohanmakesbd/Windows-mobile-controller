package com.universalgamepad.app.layout

import org.junit.Assert.assertEquals
import org.junit.Test

class ButtonIconsTest {
    @Test
    fun iconIdsAreUnique() {
        assertEquals(buttonIcons.size, buttonIcons.map { it.id }.toSet().size)
    }

    @Test
    fun chosenIconSurvivesSaveAndKeepsTheAction() {
        val button = newButton("KEY_SPACE", 0f, 0f)
        val changed = button.copy(style = button.style.copy(icon = "jump"))
        val layout = newLayout("p", "n").copy(controls = listOf(changed))
        val loaded = layoutFromJson(layout.toJson())!!.controls.single() as Control.ButtonControl
        assertEquals("jump", loaded.style.icon)
        assertEquals("KEY_SPACE", loaded.action)
    }
}
