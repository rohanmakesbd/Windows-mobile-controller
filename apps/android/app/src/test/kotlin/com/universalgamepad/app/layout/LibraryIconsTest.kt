package com.universalgamepad.app.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LibraryIconsTest {

    @Test
    fun `common actions get an icon and others keep their text`() {
        assertEquals(
            listOf("jump", "reload", "", "", ""),
            libraryIcons(listOf("Jump", "Reload", "Gadget 1", "Hotbar 5", "Aim / Block")),
        )
    }

    @Test
    fun `two buttons that would look the same both keep their text`() {
        assertEquals(listOf("", "", "map"), libraryIcons(listOf("Sprint", "Run", "Map")))
    }

    @Test
    fun `every icon the library uses exists`() {
        val labels = listOf(
            "Jump", "Crouch", "Prone", "Sprint", "Walk", "Climb", "Roll", "Fire", "Aim", "Reload",
            "Switch Weapon", "Knife", "Melee", "Grenade", "Heal", "Block", "Inventory", "Interact",
            "Map", "Chat", "Voice", "Brake", "Horn", "Flashlight", "Pause", "Menu",
        )
        for (icon in libraryIcons(labels)) assertNotNull(icon, buttonIcon(icon))
    }
}
