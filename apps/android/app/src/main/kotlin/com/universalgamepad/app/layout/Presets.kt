package com.universalgamepad.app.layout

/**
 * Ready-made controllers laid out like popular gamepads. The PC gets keyboard and
 * mouse input from them, so a game sees keys, not a real controller.
 */
data class PadPreset(val id: String, val name: String, val spots: (Float, Float) -> List<PadSpot>)

enum class SpotKind { BUTTON, STICK, DPAD }

/** One control, in dp from the top left of a landscape screen. */
data class PadSpot(
    val kind: SpotKind,
    val label: String,
    /** The action of a button or stick; a d-pad always presses the arrow keys. */
    val action: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
)

private enum class Family { XBOX, PLAYSTATION, NINTENDO, RETRO_SNES, RETRO_SEGA }

/** Places controls on a 760 x 360 design that shrinks to fit a smaller screen. */
internal class Board(private val width: Float, private val height: Float) {
    private val scale = minOf(1f, width / 760f, height / 360f)
    val spots = mutableListOf<PadSpot>()

    /** [x] below zero counts from the right edge, [y] below zero from the bottom. */
    fun add(kind: SpotKind, label: String, action: String, x: Float, y: Float, w: Float, h: Float = w) {
        val left = if (x < 0) width + (x - w) * scale else x * scale
        val top = if (y < 0) height + (y - h) * scale else y * scale
        spots += PadSpot(kind, label, action, left, top, w * scale, h * scale)
    }

    fun button(label: String, action: String, x: Float, y: Float, w: Float = 52f, h: Float = w) =
        add(SpotKind.BUTTON, label, action, x, y, w, h)
}

private fun modern(
    family: Family,
    shoulders: List<String>,
    faces: List<String>,
    centre: List<Pair<String, String>>,
): (Float, Float) -> List<PadSpot> = { width, height ->
    Board(width, height).apply {
        val (l1, l2, r1, r2) = shoulders
        button(l2, "SYS_CLICK_RIGHT", 8f, 8f, 68f, 44f)
        button(l1, "KEY_Q", 84f, 8f, 68f, 44f)
        button(r1, "KEY_F", -84f, 8f, 68f, 44f)
        button(r2, "SYS_CLICK_LEFT", -8f, 8f, 68f, 44f)

        // PlayStation has the d-pad above the left stick; the others swap them.
        if (family == Family.PLAYSTATION) {
            add(SpotKind.DPAD, "D-pad", "", 24f, 64f, 120f)
            add(SpotKind.STICK, "L", "SYS_WASD", 150f, -12f, 120f)
            button("L3", "KEY_LSHIFT", 80f, -20f, 44f)
        } else {
            add(SpotKind.STICK, "L", "SYS_WASD", 24f, 64f, 120f)
            add(SpotKind.DPAD, "D-pad", "", 150f, -12f, 120f)
            button("L3", "KEY_LSHIFT", 80f, -20f, 44f)
        }
        add(SpotKind.STICK, "R", "SYS_MOUSE", -150f, -12f, 120f)
        button("R3", "KEY_V", -80f, -20f, 44f)

        // Top, left, right, bottom of the diamond.
        val (top, left, right, bottom) = faces
        button(top, "KEY_E", -64f, 62f)
        button(left, "KEY_R", -112f, 108f)
        button(right, "KEY_C", -16f, 108f)
        button(bottom, "KEY_SPACE", -64f, 154f)

        // Small buttons in the middle, in rows of two.
        val middle = width / 2f / minOf(1f, width / 760f, height / 360f)
        centre.forEachIndexed { i, (label, action) ->
            val x = if (i % 2 == 0) middle - 52f else middle + 4f
            button(label, action, x, -12f - 52f * (i / 2), 48f, 40f)
        }
    }.spots
}

private fun retro(family: Family): (Float, Float) -> List<PadSpot> = { width, height ->
    Board(width, height).apply {
        add(SpotKind.DPAD, "D-pad", "", 32f, -40f, 180f)
        if (family == Family.RETRO_SNES) {
            button("L", "KEY_Q", 8f, 8f, 96f, 44f)
            button("R", "KEY_F", -8f, 8f, 96f, 44f)
            button("X", "KEY_E", -96f, -188f, 64f)
            button("Y", "KEY_R", -164f, -120f, 64f)
            button("A", "KEY_C", -28f, -120f, 64f)
            button("B", "KEY_SPACE", -96f, -52f, 64f)
        } else {
            listOf("A" to "KEY_SPACE", "B" to "KEY_C", "C" to "KEY_R").forEachIndexed { i, (l, a) ->
                button(l, a, -176f + 76f * i, -48f, 64f)
            }
            listOf("X" to "KEY_Q", "Y" to "KEY_E", "Z" to "KEY_F").forEachIndexed { i, (l, a) ->
                button(l, a, -176f + 76f * i, -128f, 64f)
            }
            button("Mode", "KEY_TAB", -8f, 8f, 96f, 44f)
        }
        val middle = width / 2f / minOf(1f, width / 760f, height / 360f)
        if (family == Family.RETRO_SNES) button("Select", "KEY_TAB", middle - 72f, -16f, 68f, 40f)
        button("Start", "KEY_ESC", middle + 4f, -16f, 68f, 40f)
    }.spots
}

private val XBOX_SHOULDERS = listOf("LB", "LT", "RB", "RT")
private val XBOX_FACES = listOf("Y", "X", "B", "A")
private val PS_SHOULDERS = listOf("L1", "L2", "R1", "R2")
private val PS_FACES = listOf("△", "□", "○", "✕")

private fun xbox(vararg centre: Pair<String, String>) = modern(Family.XBOX, XBOX_SHOULDERS, XBOX_FACES, centre.toList())

private fun playStation(vararg centre: Pair<String, String>) =
    modern(Family.PLAYSTATION, PS_SHOULDERS, PS_FACES, centre.toList())

val PAD_PRESETS: List<PadPreset> = listOf(
    PadPreset("xbox", "Xbox (original)", xbox("Back" to "KEY_TAB", "Start" to "KEY_ESC", "White" to "KEY_G", "Black" to "KEY_H")),
    PadPreset("xbox360", "Xbox 360", xbox("Back" to "KEY_TAB", "Start" to "KEY_ESC")),
    PadPreset("xboxone", "Xbox One", xbox("View" to "KEY_TAB", "Menu" to "KEY_ESC")),
    PadPreset("xboxseries", "Xbox Series X|S", xbox("View" to "KEY_TAB", "Menu" to "KEY_ESC", "Share" to "KEY_F12")),
    PadPreset("ps1ps2", "PS1 / PS2", playStation("Select" to "KEY_TAB", "Start" to "KEY_ESC")),
    PadPreset("ps3", "PS3", playStation("Select" to "KEY_TAB", "Start" to "KEY_ESC")),
    PadPreset("ps4", "PS4", playStation("Share" to "KEY_F12", "Options" to "KEY_ESC", "Pad" to "KEY_TAB")),
    PadPreset("ps5", "PS5", playStation("Create" to "KEY_F12", "Options" to "KEY_ESC", "Pad" to "KEY_TAB", "Mute" to "KEY_M")),
    PadPreset(
        "switch",
        "Switch Pro",
        modern(
            Family.NINTENDO,
            listOf("L", "ZL", "R", "ZR"),
            listOf("X", "Y", "A", "B"),
            listOf("−" to "KEY_TAB", "+" to "KEY_ESC", "Capture" to "KEY_F12"),
        ),
    ),
    PadPreset("snes", "SNES", retro(Family.RETRO_SNES)),
    PadPreset("sega", "Sega 6-button", retro(Family.RETRO_SEGA)),
)

fun padPreset(id: String): PadPreset? = PAD_PRESETS.find { it.id == id }
