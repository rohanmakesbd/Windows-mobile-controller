package com.universalgamepad.app.ui.common

import androidx.compose.ui.graphics.vector.PathParser
import com.universalgamepad.app.layout.layoutFromJson
import com.universalgamepad.app.layout.newButton
import com.universalgamepad.app.layout.newLayout
import com.universalgamepad.app.layout.toJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ButtonIconsTest {

    @Test
    fun `every icon has a unique id and a readable path`() {
        assertEquals(BUTTON_ICONS.size, BUTTON_ICONS.map { it.id }.toSet().size)
        BUTTON_ICONS.forEach { assertTrue(it.id, PathParser().parsePathString(it.path).toNodes().isNotEmpty()) }
    }

    @Test
    fun `buttons show text by default and a chosen icon survives saving`() {
        val button = newButton("KEY_SPACE", 0f, 0f)
        assertNull(button.style.icon)
        val jump = button.withStyle(button.style.copy(icon = "jump"))
        val layout = newLayout("demo", "Default").copy(controls = listOf(jump))
        assertEquals("jump", layoutFromJson(layout.toJson())!!.controls.single().style.icon)
    }
}
