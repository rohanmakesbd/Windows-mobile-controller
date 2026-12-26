package com.universalgamepad.app.layout

/**
 * Which library buttons start with a picture instead of text. Only whole labels
 * of common, instantly recognised actions are listed: anything else ("Gadget 1",
 * "Hotbar 5", "Aim / Block") keeps its text, because an icon would hide which
 * button it is. The player can still choose "Use text" in the layout editor.
 */
private val LIBRARY_ICON_BY_LABEL: Map<String, String> = mapOf(
    "jump" to "jump",
    "crouch" to "crouch",
    "crouch (toggle)" to "crouch",
    "prone" to "prone",
    "sprint" to "run",
    "run" to "run",
    "walk" to "walk",
    "climb" to "climb",
    "roll" to "roll",
    "dodge" to "roll",
    "dodge roll" to "roll",
    "evade" to "roll",
    "fire" to "fire",
    "aim" to "aim",
    "reload" to "reload",
    "switch weapon" to "switch",
    "swap weapon" to "switch",
    "weapon swap" to "switch",
    "knife" to "knife",
    "melee" to "punch",
    "grenade" to "grenade",
    "heal" to "heal",
    "block" to "shield",
    "guard" to "shield",
    "inventory" to "bag",
    "backpack" to "bag",
    "interact" to "use",
    "map" to "map",
    "chat" to "chat",
    "voice" to "mic",
    "brake" to "brake",
    "horn" to "horn",
    "flashlight" to "light",
    "pause" to "pause",
    "menu" to "menu",
)

/**
 * The icon id for each of a layout's button [labels], in order; empty means show
 * the text. Two buttons that would get the same picture both keep their text,
 * so they can still be told apart.
 */
fun libraryIcons(labels: List<String>): List<String> {
    val icons = labels.map { LIBRARY_ICON_BY_LABEL[it.lowercase()].orEmpty() }
    val repeated = icons.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    return icons.map { if (it in repeated) "" else it }
}
