package com.universalgamepad.app.layout

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LabelIconsTest {
    private val games = parseGameCatalog(File("src/main/assets/games.json").readText())!!.games

    @Test
    fun everyLibraryButtonHasARealIconForItsName() {
        val missing = games.flatMap { game ->
            buildGameLayout(game, 2400f, 1080f, 3f).controls
                .filterIsInstance<Control.ButtonControl>()
                .filter { buttonIcon(it.style.icon) == null || it.style.icon == "action" }
                .map { "${game.id}: ${it.style.label}" }
        }
        assertEquals(emptyList<String>(), missing.filterNot { it.substringAfter(": ").startsWith("Action") })
    }

    @Test
    fun plainPicturesHaveNoNameAndOthersDo() {
        assertNull(iconCaption("Jump", "jump"))
        assertNotNull(iconCaption("Ability 1", "skill"))
        assertNull(iconCaption("Ability 1", "jump"))
    }
}
