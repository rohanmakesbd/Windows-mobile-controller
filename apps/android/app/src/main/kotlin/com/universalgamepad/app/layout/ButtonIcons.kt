package com.universalgamepad.app.layout

/** A picture a button can show: an SVG path on a 24 x 24 grid, drawn as a line. */
data class ButtonIcon(val id: String, val name: String, val path: String)

val buttonIcons: List<ButtonIcon> = listOf(
    ButtonIcon("jump", "Jump", "M11 4a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M7 7L11 9L13 8L18 5M12 9L11 14L16 14L15 18M11 14L8 18L4 17M7 22H17"),
    ButtonIcon("crouch", "Crouch", "M12 6a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M12 9L9 15L15 14L14 21H17M9 15L11 19L5 21"),
    ButtonIcon("prone", "Prone", "M17 11a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M16 13L9 16L3 16M14 14L16 18H20M2 20H22"),
    ButtonIcon("run", "Run", "M13 4a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M13 7L10 13L14 16L13 22M10 13L8 18L3 19M13 8L8 8L6 11M13 8L16 11L20 11"),
    ButtonIcon("walk", "Walk", "M11 4a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M12 7L12 14L15 22M12 14L9 22M12 8L8 12M12 8L16 12"),
    ButtonIcon("slide", "Slide", "M5 7a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M9 10L12 16L21 15M12 16L17 19M9 11L5 16M2 21H20"),
    ButtonIcon("climb", "Climb", "M7 7a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M9 10V15L6 21M9 15L14 14V18M9 11L14 4M15 2V22"),
    ButtonIcon("swim", "Swim", "M14 8a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M4 13L10 9L14 13M2 17q3 -3 5 0t5 0t5 0t5 0"),
    ButtonIcon("roll", "Roll", "M20 12a8 8 0 1 1 -3 -6.2M17 2V6H13M10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0"),
    ButtonIcon("fire", "Fire", "M9 21V10Q9 4 12 2Q15 4 15 10V21ZM9 17H15"),
    ButtonIcon("aim", "Aim", "M5 12a7 7 0 1 0 14 0a7 7 0 1 0 -14 0M12 2V8M12 16V22M2 12H8M16 12H22"),
    ButtonIcon("scope", "Scope", "M3 10a7 7 0 1 0 14 0a7 7 0 1 0 -14 0M15 15L21 21M10 6V14M6 10H14"),
    ButtonIcon("reload", "Reload", "M19 8A8 8 0 0 0 5 8M5 3V8H10M5 16A8 8 0 0 0 19 16M19 21V16H14"),
    ButtonIcon("gun", "Gun", "M3 6H21V11H13L12 14H10L8 20H4L6 11H3ZM13 11V14H11"),
    ButtonIcon("switch", "Switch weapon", "M3 8H19M15 4L19 8L15 12M21 16H5M9 12L5 16L9 20"),
    ButtonIcon("knife", "Knife", "M4 20L9 15M7 13L11 17M9 15L13 7L21 3L17 11Z"),
    ButtonIcon("punch", "Punch", "M5 11V7H9V6H13V7H17V8H20V15L16 19H8L5 15ZM9 7V12M13 7V12M17 8V12"),
    ButtonIcon("grenade", "Grenade", "M4 14a7 7 0 1 0 14 0a7 7 0 1 0 -14 0M9 7V3H14L19 9"),
    ButtonIcon("heal", "Heal", "M9 3H15V9H21V15H15V21H9V15H3V9H9Z"),
    ButtonIcon("shield", "Shield", "M12 2L20 5V11Q20 18 12 22Q4 18 4 11V5Z"),
    ButtonIcon("bag", "Bag", "M5 9Q5 6 8 6H16Q19 6 19 9V21H5ZM9 6V3H15V6M8 13H16V17H8Z"),
    ButtonIcon("use", "Use / pick up", "M8 12V5a1.5 1.5 0 0 1 3 0V11V4a1.5 1.5 0 0 1 3 0V11V6a1.5 1.5 0 0 1 3 0V15Q17 22 11 22Q8 22 4 14Q5 11 8 15Z"),
    ButtonIcon("door", "Open door", "M5 22V3H19V22M2 22H22M15 12V13"),
    ButtonIcon("map", "Map", "M3 6L9 3L15 6L21 3V18L15 21L9 18L3 21ZM9 3V18M15 6V21"),
    ButtonIcon("chat", "Chat", "M3 4H21V17H11L6 21V17H3Z"),
    ButtonIcon("mic", "Mic", "M9 6a3 3 0 0 1 6 0V11a3 3 0 0 1 -6 0ZM5 11a7 7 0 0 0 14 0M12 18V22M8 22H16"),
    ButtonIcon("car", "Drive", "M3 17V12L6 6H18L21 12V17ZM3 12H21M6 17V20M18 17V20"),
    ButtonIcon("brake", "Brake", "M6 12a6 6 0 1 0 12 0a6 6 0 1 0 -12 0M12 9V13M12 15.5V16M3 5Q0 12 3 19M21 5Q24 12 21 19"),
    ButtonIcon("horn", "Horn", "M3 9H8L16 4V20L8 15H3ZM19 9Q21 12 19 15"),
    ButtonIcon("light", "Flashlight", "M3 9H11L15 6V18L11 15H3ZM18 12H22M18 7L21 5M18 17L21 19"),
    ButtonIcon("build", "Build", "M14 3L21 10L18 13L11 6ZM14 9L4 19L6 21L16 11"),
    ButtonIcon("skill", "Skill", "M13 2L4 14H11L10 22L20 9H13Z"),
    ButtonIcon("magic", "Special", "M12 2L15 9L22 9L16.5 14L19 21L12 17L5 21L7.5 14L2 9L9 9Z"),
    ButtonIcon("eye", "Look", "M2 12Q12 1 22 12Q12 23 2 12ZM9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0"),
    ButtonIcon("pause", "Pause", "M8 4V20M16 4V20"),
    ButtonIcon("menu", "Menu", "M3 6H21M3 12H21M3 18H21"),
    ButtonIcon("up", "Up", "M4 15L12 7L20 15"),
    ButtonIcon("down", "Down", "M4 9L12 17L20 9"),
    ButtonIcon("left", "Left", "M15 4L7 12L15 20"),
    ButtonIcon("right", "Right", "M9 4L17 12L9 20"),
)

/** Null for "show the text", and for ids saved by a newer version of the app. */
fun buttonIcon(id: String): ButtonIcon? = buttonIcons.find { it.id == id }
