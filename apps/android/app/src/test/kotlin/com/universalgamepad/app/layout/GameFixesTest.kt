package com.universalgamepad.app.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GameFixesTest {

    private val games by lazy {
        val path = listOf("src/main/assets/games.json", "app/src/main/assets/games.json")
            .first { File(it).isFile }
        parseGameCatalog(File(path).readText())!!.games
    }

    private fun entry(id: String) = games.single { it.id == id }

    private fun layout(id: String, widthDp: Float = 800f) = buildGameLayout(entry(id), widthDp * 2f, 360f * 2f, 2f)

    private fun Layout.buttons() = controls.filterIsInstance<Control.ButtonControl>()
    private fun Layout.button(action: String) = buttons().single { it.action == action }
    private fun Layout.sticks() = controls.filterIsInstance<Control.StickControl>()
    private fun Layout.combos() = buttons().filter { it.action == MACRO_ACTION }.map { it.steps.single().keys }

    /** Centre of a control, as a share of the 800 x 360 dp screen. */
    private fun Control.centre() = (style.x / 2f + style.width / 2f) / 800f to (style.y / 2f + style.height / 2f) / 360f

    @Test
    fun `keyboard steered racers have steering under the left thumb and pedals under the right`() {
        for (id in listOf("f1-24", "assetto-corsa-competizione")) {
            val built = layout(id)
            val left = built.button("KEY_COMMA")
            val right = built.button("KEY_PERIOD")
            for (steer in listOf(left, right)) {
                val (x, y) = steer.centre()
                assertTrue("$id steer on the left, low", x < 0.3f && y > 0.7f)
            }
            val gap = right.style.x / 2f - (left.style.x / 2f + left.style.width)
            assertTrue("$id steer buttons together", gap in 0f..24f)
            for (pedal in listOf(built.button("KEY_A"), built.button("KEY_Z"))) {
                val (x, y) = pedal.centre()
                assertTrue("$id pedal on the right, low", x > 0.65f && y > 0.7f)
            }
        }
    }

    @Test
    fun `f1 has drs and overtake`() {
        val built = layout("f1-24")
        built.button("KEY_F")
        built.button("KEY_M")
    }

    @Test
    fun `acc sends its two key controls as one button`() {
        val combos = layout("assetto-corsa-competizione").combos()
        assertTrue(listOf("KEY_LSHIFT", "KEY_I") in combos)
        assertTrue(listOf("KEY_LALT", "KEY_L") in combos)
        assertTrue(listOf("KEY_LALT", "KEY_R") in combos)
    }

    @Test
    fun `optional slots a game does not fill are not drawn`() {
        // F1 has no third to fifth extra control.
        assertTrue(layout("f1-24").buttons().none { it.style.label.startsWith("Extra") })
    }

    @Test
    fun `smite aims with the mouse`() {
        val built = layout("smite")
        assertTrue(built.swipeLook)
        assertEquals(setOf("SYS_WASD", "SYS_MOUSE"), built.sticks().map { it.action }.toSet())
        for (action in listOf(
            "SYS_CLICK_LEFT", "SYS_CLICK_RIGHT", "KEY_1", "KEY_2", "KEY_3", "KEY_4",
            "KEY_F", "KEY_G", "KEY_B", "KEY_SPACE",
        )) built.button(action)
    }

    @Test
    fun `free fire is an emulator game with cursor toggle skill and gloo wall`() {
        val game = entry("free-fire")
        assertEquals("BlueStacks", game.emulator)
        val built = layout("free-fire")
        assertTrue(built.swipeLook)
        for (action in listOf("KEY_F1", "KEY_E", "KEY_Q", "SYS_CLICK_LEFT", "SYS_CLICK_RIGHT", "KEY_SPACE")) {
            built.button(action)
        }
        assertEquals(listOf("free-fire"), filterGameCatalog(games, "free fire", "fps").map { it.id })
    }

    private fun assertSends(id: String, vararg actions: String) {
        val sent = layout(id).buttons().map { it.action }
        for (action in actions) assertTrue("$id must send $action", action in sent)
    }

    @Test
    fun `shooters have the abilities and actions they were missing`() {
        assertSends("overwatch-2", "KEY_E", "KEY_Q", "KEY_LSHIFT", "KEY_V", "KEY_2")
        assertSends("valorant", "KEY_Q", "KEY_E", "KEY_C", "KEY_X", "KEY_4")
        assertSends("apex-legends", "KEY_Q", "KEY_Z", "KEY_V", "KEY_G", "SYS_SCROLL_DOWN")
        assertSends("counter-strike-2", "KEY_B", "KEY_Q", "KEY_G", "KEY_5")
        assertSends("the-witcher-3", "KEY_LALT", "KEY_Q", "KEY_1", "KEY_2")
    }

    @Test
    fun `the newest mobile games run on an emulator`() {
        for (id in listOf("pubg-mobile", "call-of-duty-mobile", "mobile-legends")) {
            assertEquals(id, "BlueStacks", entry(id).emulator)
        }
        assertSends("mobile-legends", "KEY_Q", "KEY_E", "KEY_R", "KEY_G", "KEY_SPACE")
    }

    @Test
    fun `no game sends the same key from two buttons with the same label`() {
        for (game in games) {
            val labels = layout(game.id).buttons().map { it.style.label }
            assertEquals("${game.id} labels", labels.distinct(), labels)
        }
    }

    @Test
    fun `genre filter covers the extra templates of a genre`() {
        assertTrue(filterGameCatalog(games, "", "racing").any { it.id == "f1-24" })
        assertTrue(filterGameCatalog(games, "", "moba").any { it.id == "smite" })
        val chips = GENRE_TEMPLATES.filter { it.id == it.genre }.map { it.displayName }
        assertEquals(chips.distinct(), chips)
    }

    @Test
    fun `tilt uses the game's own steering keys or is not offered`() {
        fun steering(id: String) = tiltChoices(gameLayoutProfileId(id), games).drop(1).map { it.left to it.right }
        assertEquals(listOf("KEY_COMMA" to "KEY_PERIOD"), steering("f1-24"))
        assertEquals(listOf("KEY_COMMA" to "KEY_PERIOD"), steering("assetto-corsa-competizione"))
        assertEquals(listOf("KEY_A" to "KEY_D"), steering("forza-horizon-5"))
        assertEquals(listOf("KEY_A" to "KEY_D"), steering("need-for-speed-heat"))
        assertEquals(listOf("KEY_A" to "KEY_D"), steering("rocket-league"))
        assertEquals(listOf(TiltChoice.OFF), tiltChoices(gameLayoutProfileId("smite"), games))
        // A library game that has left the catalog gets no guessed keys either.
        assertEquals(listOf(TiltChoice.OFF), tiltChoices(gameLayoutProfileId("gone"), games))
        // The pads and the user's own controllers keep both choices.
        assertEquals(listOf(TiltChoice.OFF, TiltChoice.AD, TiltChoice.ARROWS), tiltChoices("pad_xbox360", games))
    }

    @Test
    fun `an untouched saved layout receives catalog fixes and keeps its id`() {
        val old = layout("f1-24")
        val fixed = buildGameLayout(entry("f1-24").copy(name = "F1 24 fixed"), 1600f, 720f, 2f)
        val result = refreshedGameLayout(old, fixed)
        assertEquals(old.id, result.id)
        assertEquals("F1 24 fixed", result.name)
    }

    @Test
    fun `an untouched layout survives a save and load unchanged`() {
        val saved = layoutFromJson(layout("assetto-corsa-competizione").toJson())!!
        assertSame(saved, refreshedGameLayout(saved, layout("assetto-corsa-competizione")))
    }

    @Test
    fun `an edited layout is never replaced`() {
        val old = layout("f1-24")
        assertNotNull(old.catalogStamp)
        val fixed = buildGameLayout(entry("f1-24").copy(name = "F1 24 fixed"), 1600f, 720f, 2f)
        val moved = old.moved(old.controls.first().id, 10f, 0f, 2000f, 2000f)
        val deleted = old.copy(controls = old.controls.drop(1))
        val camera = old.copy(lookSensitivity = 2f)
        for (edited in listOf(moved, deleted, camera)) assertSame(edited, refreshedGameLayout(edited, fixed))
    }

    @Test
    fun `a layout saved without a stamp is left alone`() {
        val old = layout("f1-24").copy(catalogStamp = null)
        assertNull(old.catalogStamp)
        assertSame(old, refreshedGameLayout(old, layout("smite")))
    }

    @Test
    fun `validation rejects bad combos tilt keys and source links`() {
        val good = entry("assetto-corsa-competizione")
        fun errors(game: GameEntry) = validateGameCatalog(GameCatalogFile(games = listOf(game)))
        assertEquals(emptyList<String>(), errors(good))
        val badCombo = good.copy(overrides = listOf(GameKeyOverride("extra1", label = "X", keys = listOf("KEY_NOPE"))))
        assertTrue(errors(badCombo).isNotEmpty())
        assertTrue(errors(good.copy(tilt = TiltSpec("KEY_NOPE", "KEY_A", "https://x"))).isNotEmpty())
        assertTrue(errors(good.copy(tilt = TiltSpec("KEY_A", "KEY_D", ""))).isNotEmpty())
        assertTrue(errors(good.copy(moreSources = listOf("http://x"))).isNotEmpty())
    }

    @Test
    fun `valorant has a buy menu button`() {
        assertEquals("Buy Menu", layout("valorant").button("KEY_B").style.label)
    }

    @Test
    fun `batch 4 games keep their special buttons`() {
        assertEquals("Stratagem (hold)", layout("helldivers-2").button("KEY_LCTRL").style.label)
        assertTrue(listOf("KEY_LCTRL", "KEY_Z") in layout("path-of-exile-2").combos())
        layout("hogwarts-legacy").button("KEY_CAPSLOCK")
        assertTrue(entry("honor-of-kings").emulator.isNotEmpty())
        assertTrue(entry("blood-strike").emulator.isNotEmpty())
    }

    @Test
    fun `batch 5 games keep their special buttons`() {
        assertSends("black-myth-wukong", "KEY_LCTRL", "KEY_SPACE", "KEY_R")
        assertSends("monster-hunter-wilds", "KEY_F", "KEY_E", "KEY_LALT", "SYS_SCROLL_UP")
        assertSends("battlefield-6", "KEY_Q", "KEY_F", "KEY_F6")
        assertSends("arc-raiders", "KEY_LALT", "SYS_SCROLL_DOWN")
        assertTrue(listOf("KEY_LALT", "KEY_T") in layout("escape-from-tarkov").combos())
        assertSends("world-of-warcraft", "KEY_TAB", "KEY_MINUS", "KEY_EQUALS")
        assertSends("final-fantasy-xiv", "KEY_NUMPAD0", "KEY_EQUALS")
        assertSends("sekiro", "KEY_LCTRL", "KEY_F", "KEY_Q")
        assertSends("black-desert", "KEY_PERIOD", "KEY_V")
    }

    @Test
    fun `euro truck simulator 2 steers drives and tilts`() {
        assertSends(
            "euro-truck-simulator-2",
            "KEY_A", "KEY_D", "KEY_W", "KEY_S", "KEY_LSHIFT", "KEY_LCTRL",
            "KEY_LBRACKET", "KEY_RBRACKET", "KEY_ENTER", "KEY_L", "KEY_P",
        )
        val choices = tiltChoices(gameLayoutProfileId("euro-truck-simulator-2"), games).drop(1)
        assertEquals(listOf("KEY_A" to "KEY_D"), choices.map { it.left to it.right })
    }
}
