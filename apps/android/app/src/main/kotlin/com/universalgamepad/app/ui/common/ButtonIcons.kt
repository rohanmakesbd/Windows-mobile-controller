package com.universalgamepad.app.ui.common

/**
 * Game button pictures, drawn for this app. Each is SVG-style path data on a
 * 24x24 grid, painted as a 2-wide round stroke. [id] is what a layout saves.
 */
data class ButtonIcon(val id: String, val name: String, val path: String)

private fun circle(x: Float, y: Float, r: Float) =
    "M${x - r} ${y}a$r $r 0 1 0 ${r * 2} 0a$r $r 0 1 0 ${-r * 2} 0z"

private val head = circle(14f, 4f, 2f)

val BUTTON_ICONS: List<ButtonIcon> = listOf(
    ButtonIcon("jump", "Jump", circle(12f, 4f, 2f) + "M12 8v6M5 5l7 5 7-5M12 14l-5 3 1 4M12 14l5 3-1 4"),
    ButtonIcon("crouch", "Crouch", circle(12f, 6f, 2f) + "M11 10l-3 5 7 1-1 5M8 15l-2 6M11 11l6 2"),
    ButtonIcon("prone", "Lie down", circle(19f, 12f, 2f) + "M3 17h7l5-3M15 14l2 4h4M3 21h18"),
    ButtonIcon("run", "Run", head + "M13 8l-3 6 5 3-1 5M10 14l-3 4H3M12 9L8 8 6 11M13 9l3 3h4"),
    ButtonIcon("walk", "Walk", circle(13f, 4f, 2f) + "M12 8v7l4 6M12 15l-3 6M12 9l-4 3v3M12 9l4 4"),
    ButtonIcon("climb", "Climb", circle(9f, 5f, 2f) + "M20 2v20M9 9v6l-4 6M9 15l5 2v4M9 10l11-5"),
    ButtonIcon("fire", "Fire", "M9 21V10c0-4 1.5-6 3-7 1.5 1 3 3 3 7v11zM9 17h6"),
    ButtonIcon("aim", "Aim", circle(12f, 12f, 7f) + "M12 2v6M12 16v6M2 12h6M16 12h6"),
    ButtonIcon("scope", "Scope", circle(10f, 10f, 7f) + "M15 15l6 6M10 6v8M6 10h8"),
    ButtonIcon("reload", "Reload", "M20 12a8 8 0 1 1-3-6.2M17 2v4h-4"),
    ButtonIcon("gun", "Gun", "M3 7h18v5h-9l-1 3H9l-2 6H3l2-7-2-2zM12 12v3h-2"),
    ButtonIcon("swap", "Swap weapon", "M4 8h15M15 4l4 4-4 4M20 16H5M9 12l-4 4 4 4"),
    ButtonIcon("grenade", "Grenade", circle(11f, 15f, 6f) + "M9 9V6h4v3M13 6h3l2 5"),
    ButtonIcon("knife", "Knife", "M21 3c-6 1-10 6-12 10l3 3c4-3 8-7 9-13zM7 11l7 7M9 16l-5 5"),
    ButtonIcon("punch", "Punch", "M6 11V7a2 2 0 0 1 4 0V5a2 2 0 0 1 4 0v2a2 2 0 0 1 4 0v7c0 3-2 4-3 5v3H8v-4l-4-5c0-3 2-3 4-1M10 7v4M14 7v4"),
    ButtonIcon("heal", "Heal", "M9 3h6v6h6v6h-6v6H9v-6H3V9h6z"),
    ButtonIcon("shield", "Shield / wall", "M12 2l8 3v7c0 5-4 8-8 10-4-2-8-5-8-10V5z"),
    ButtonIcon("skill", "Skill", "M14 2L5 14h6l-1 8 9-12h-6z"),
    ButtonIcon("interact", "Pick up / use", "M8 13V5a1.5 1.5 0 0 1 3 0v6V3.5a1.5 1.5 0 0 1 3 0V11V5a1.5 1.5 0 0 1 3 0v7-4a1.5 1.5 0 0 1 3 0v7c0 4-3 7-7 7s-5-2-9-8c0-2 2-3 4 0"),
    ButtonIcon("bag", "Bag", "M5 9a4 4 0 0 1 4-4h6a4 4 0 0 1 4 4v12H5zM9 5V3h6v2M8 14h8v7"),
    ButtonIcon("map", "Map", "M3 6l6-3 6 3 6-3v15l-6 3-6-3-6 3zM9 3v15M15 6v15"),
    ButtonIcon("car", "Vehicle", "M3 17v-5l3-6h12l3 6v5zM3 12h18M6 17v3M18 17v3"),
    ButtonIcon("parachute", "Parachute", "M3 10a9 8 0 0 1 18 0zM3 10l9 10 9-10M12 10v10"),
    ButtonIcon("eye", "Look", "M2 12c5-9 15-9 20 0-5 9-15 9-20 0z" + circle(12f, 12f, 3f)),
    ButtonIcon("light", "Torch", "M7 2h10v4l-2 4v12H9V10L7 6zM7 6h10M12 13v3"),
    ButtonIcon("chat", "Chat", "M3 4h18v13H9l-5 4v-4H3zM8 10h.1M12 10h.1M16 10h.1"),
    ButtonIcon("mic", "Mic", "M9 5a3 3 0 0 1 6 0v6a3 3 0 0 1-6 0zM5 11a7 7 0 0 0 14 0M12 18v4M8 22h8"),
    ButtonIcon("pause", "Menu", "M4 6h16M4 12h16M4 18h16"),
)

fun buttonIcon(id: String?): ButtonIcon? = BUTTON_ICONS.find { it.id == id }
