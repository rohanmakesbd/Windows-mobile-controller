package com.universalgamepad.app.layout

import androidx.compose.ui.graphics.vector.PathParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ButtonIconsTest {
    @Test
    fun iconIdsAreUnique() {
        assertEquals(buttonIcons.size, buttonIcons.map { it.id }.toSet().size)
    }

    @Test
    fun everyIconHasANameAndAParseableVectorPath() {
        buttonIcons.forEach { icon ->
            assertTrue("Blank icon id", icon.id.isNotBlank())
            assertTrue("Blank icon name for ${icon.id}", icon.name.isNotBlank())
            assertFalse("Blank vector path for ${icon.id}", icon.path.isBlank())
            val nodes = PathParser().parsePathString(icon.path).toNodes()
            assertNotNull("Vector path did not parse for ${icon.id}", nodes)
            assertTrue("Vector path is empty for ${icon.id}", nodes.isNotEmpty())
        }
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
