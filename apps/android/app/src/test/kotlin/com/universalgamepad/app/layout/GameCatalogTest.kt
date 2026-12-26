package com.universalgamepad.app.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GameCatalogTest {

    private fun loadCatalog(): GameCatalogFile {
        val candidates = listOf(
            "src/main/assets/games.json",
            "app/src/main/assets/games.json",
            "apps/android/app/src/main/assets/games.json",
        )
        val path = candidates.firstOrNull { File(it).isFile }
            ?: error("games.json not found from ${File("").absolutePath}")
        val catalog = parseGameCatalog(File(path).readText())
        assertTrue("games.json must parse", catalog != null)
        return catalog!!
    }

    private val catalog by lazy { loadCatalog() }

    @Test
    fun `catalog json parses in full`() {
        assertEquals(1, catalog.version)
        assertEquals(81, catalog.games.size)
    }

    @Test
    fun `malformed catalog json returns null instead of throwing`() {
        assertNull(parseGameCatalog("{ not json"))
        assertNull(parseGameCatalog("""{"games": [{"id": 3}]}"""))
    }

    @Test
    fun `ids are unique and well formed`() {
        val ids = catalog.games.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        ids.forEach { id ->
            assertTrue("$id must be lowercase slug", id.matches(Regex("[a-z0-9-]+")))
        }
    }

    @Test
    fun `every game uses an existing template and every template is used`() {
        assertEquals(15, GENRE_TEMPLATES.size)
        val templateIds = GENRE_TEMPLATES.map { it.id }.toSet()
        catalog.games.forEach { entry ->
            assertTrue("${entry.id} uses unknown template ${entry.template}", entry.template in templateIds)
        }
        assertEquals(templateIds, catalog.games.map { it.template }.toSet())
    }

    @Test
    fun `every entry carries a real source`() {
        catalog.games.forEach { entry ->
            assertTrue("${entry.id} source_url", entry.sourceUrl.startsWith("https://"))
            assertTrue("${entry.id} source_name", entry.sourceName.isNotBlank())
        }
    }

    @Test
    fun `the whole catalog validates clean`() {
        assertEquals(emptyList<String>(), validateGameCatalog(catalog))
    }

    @Test
    fun `template defaults themselves use only valid actions`() {
        for (template in GENRE_TEMPLATES) {
            val slotIds = template.slots.map { it.id }
            assertEquals("$template duplicate slot ids", slotIds.size, slotIds.toSet().size)
            for (slot in template.slots) {
                // An optional slot has no key until a game gives it one.
                if (slot.optional) continue
                val valid = when (slot.kind) {
                    TemplateSlotKind.BUTTON -> isValidButtonAction(slot.action)
                    TemplateSlotKind.STICK -> isValidStickAction(slot.action)
                }
                assertTrue("${template.id}/${slot.id} default action ${slot.action}", valid)
                assertTrue("${template.id}/${slot.id} label", slot.label.isNotBlank())
            }
        }
    }

    @Test
    fun `action validators accept what the pc understands and reject what it drops`() {
        assertTrue(isValidButtonAction("KEY_SPACE"))
        assertTrue(isValidButtonAction("KEY_LSHIFT"))
        assertTrue(isValidButtonAction("KEY_NUMPAD5"))
        assertTrue(isValidButtonAction("SYS_CLICK_LEFT"))
        assertTrue(!isValidButtonAction("KEY_NOT_A_KEY"))
        assertTrue(!isValidButtonAction("SYS_WASD"))
        assertTrue(!isValidButtonAction("SYS_CLICK_MIDDLE"))
        assertTrue(isValidStickAction("SYS_WASD"))
        assertTrue(isValidStickAction("SYS_ARROWS"))
        assertTrue(isValidStickAction("SYS_MOUSE"))
        assertTrue(!isValidStickAction("KEY_SPACE"))
    }

    @Test
    fun `built layouts stay on a narrow screen without overlapping`() {
        val sizes = listOf(640f to 360f, 760f to 360f, 915f to 412f, 420f to 240f)
        for ((widthDp, heightDp) in sizes) {
            val density = 2f
            for (entry in catalog.games) {
                val layout = buildGameLayout(entry, widthDp * density, heightDp * density, density)
                assertEquals(entry.id, layout.profileId, gameLayoutProfileId(entry.id))
                assertTrue("${entry.id} has controls", layout.controls.isNotEmpty())
                val controlIds = layout.controls.map { it.id }
                assertEquals("${entry.id} control ids", controlIds.size, controlIds.toSet().size)

                // style.x/y are pixels; style.width/height are dp (see presetControls).
                val rects = layout.controls.map { control ->
                    val s = control.style
                    Rect(s.x / density, s.y / density, s.x / density + s.width, s.y / density + s.height)
                }
                rects.forEachIndexed { i, rect ->
                    val label = layout.controls[i].style.label
                    assertTrue(
                        "${entry.id} $label inside ${widthDp}x$heightDp",
                        rect.left >= 0f && rect.top >= 0f && rect.right <= widthDp && rect.bottom <= heightDp,
                    )
                }
                for (i in rects.indices) {
                    for (j in i + 1 until rects.size) {
                        val a = rects[i]
                        val b = rects[j]
                        val apart = a.right <= b.left || b.right <= a.left ||
                            a.bottom <= b.top || b.bottom <= a.top
                        // Round buttons may share box corners, not their circles.
                        val dx = (a.left + a.right) / 2 - (b.left + b.right) / 2
                        val dy = (a.top + a.bottom) / 2 - (b.top + b.bottom) / 2
                        val round = layout.controls[i] is Control.ButtonControl &&
                            layout.controls[j] is Control.ButtonControl &&
                            dx * dx + dy * dy >= (a.right - a.left + b.right - b.left) *
                            (a.right - a.left + b.right - b.left) / 4
                        assertTrue(
                            "${entry.id} ${layout.controls[i].style.label} overlaps " +
                                "${layout.controls[j].style.label} at ${widthDp}x$heightDp",
                            apart || round,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `built controls only ever send valid actions`() {
        for (entry in catalog.games) {
            val layout = buildGameLayout(entry, 760f * 2f, 360f * 2f, 2f)
            for (control in layout.controls) {
                when (control) {
                    is Control.ButtonControl -> {
                        // A combination button sends the keys of its macro steps.
                        val sent = if (control.action == MACRO_ACTION) control.steps.flatMap { it.keys }
                        else listOf(control.action)
                        assertTrue(
                            "${entry.id}/${control.style.label}",
                            sent.isNotEmpty() && sent.all { isValidButtonAction(it) },
                        )
                    }
                    is Control.StickControl -> assertTrue(
                        "${entry.id}/${control.style.label}", isValidStickAction(control.action),
                    )
                    else -> Unit
                }
            }
        }
    }

    @Test
    fun `overrides rename and hide template slots and swipe look follows the genre`() {
        val minecraft = catalog.games.single { it.id == "minecraft" }
        val layout = buildGameLayout(minecraft, 800f * 2f, 360f * 2f, 2f)
        val buttons = layout.controls.filterIsInstance<Control.ButtonControl>()
        assertTrue(buttons.any { it.action == "KEY_E" && it.style.label == "Inventory" })
        assertTrue(buttons.any { it.action == "KEY_LCTRL" && it.style.label == "Sprint" })
        assertTrue(layout.swipeLook)

        val f1 = catalog.games.single { it.id == "f1-24" }
        val f1Layout = buildGameLayout(f1, 800f * 2f, 360f * 2f, 2f)
        assertTrue(f1Layout.controls.none { it is Control.StickControl })
        assertTrue(!f1Layout.swipeLook)
        val f1Buttons = f1Layout.controls.filterIsInstance<Control.ButtonControl>()
        assertTrue(f1Buttons.any { it.action == "KEY_A" && it.style.label == "Gas" })
    }

    @Test
    fun `every game gets its own profile and a distinct layout instance`() {
        val first = buildGameLayout(catalog.games.first(), 760f * 2f, 360f * 2f, 2f)
        val second = buildGameLayout(catalog.games.first(), 760f * 2f, 360f * 2f, 2f)
        assertEquals(first.profileId, second.profileId)
        assertNotEquals(first.id, second.id)
        assertEquals("game_minecraft", gameLayoutProfileId("minecraft"))
        assertEquals("minecraft", gameIdFromProfileId("game_minecraft"))
        assertNull(gameIdFromProfileId("pad_xbox360"))
        assertNull(gameIdFromProfileId("my_custom"))
    }

    @Test
    fun `search matches names aliases and genre words`() {
        val games = catalog.games
        assertEquals(games.size, filterGameCatalog(games, "", null).size)
        assertEquals(listOf("counter-strike-2"), filterGameCatalog(games, "cs2", null).map { it.id })
        assertEquals(listOf("league-of-legends"), filterGameCatalog(games, "lol", null).map { it.id })
        assertEquals(listOf("apex-legends"), filterGameCatalog(games, "apex", null).map { it.id })
        assertTrue(filterGameCatalog(games, "witcher", null).any { it.id == "the-witcher-3" })
        // Every word must match somewhere.
        assertEquals(listOf("counter-strike-2", "blood-strike"), filterGameCatalog(games, "strike fps", null).map { it.id })
        assertTrue(filterGameCatalog(games, "no-such-game-xyz", null).isEmpty())
        // Case and surrounding space do not matter.
        assertEquals(listOf("valorant"), filterGameCatalog(games, "  VALO ", null).map { it.id })
    }

    @Test
    fun `genre filter returns only that genre and combines with search`() {
        val games = catalog.games
        val racing = filterGameCatalog(games, "", "racing")
        assertEquals(5, racing.size)
        assertTrue(racing.all { genreTemplate(it.template)?.genre == "racing" })
        val fpsSearch = filterGameCatalog(games, "apex", "fps")
        assertEquals(listOf("apex-legends"), fpsSearch.map { it.id })
        assertTrue(filterGameCatalog(games, "apex", "racing").isEmpty())
        // Filtering never reorders the catalog.
        assertEquals(
            games.filter { genreTemplate(it.template)?.genre == "fps" }.map { it.id },
            filterGameCatalog(games, "", "fps").map { it.id },
        )
    }

    @Test
    fun `unverified entries are those with doubtful sources or missing core actions`() {
        val unverified = catalog.games.filter { !it.verified }.map { it.id }.toSet()
        assertEquals(
            setOf(
                "call-of-duty-warzone",
                "valorant",
                "apex-legends",
                "the-witcher-3",
                "free-fire",
                "star-wars-jedi-fallen-order",
                "red-dead-redemption-2",
                "elden-ring",
                "ea-sports-fc-25",
                "rocket-league",
                "tekken-8",
                "ark-survival-ascended",
                "pubg-battlegrounds",
                "fortnite",
                "rainbow-six-siege",
                "roblox",
                "pubg-mobile",
                "call-of-duty-mobile",
                "mobile-legends",
                "warframe",
                "destiny-2",
                "helldivers-2",
                "palworld",
                "path-of-exile-2",
                "the-finals",
                "delta-force",
                "honor-of-kings",
                "blood-strike",
                "black-myth-wukong",
                "monster-hunter-wilds",
                "arc-raiders",
                "escape-from-tarkov",
                "world-of-warcraft",
                "sekiro",
            ),
            unverified,
        )
    }

    private data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float)
}
