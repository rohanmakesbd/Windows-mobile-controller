package com.universalgamepad.app.layout

/** A keyboard key the PC understands. [name] matches crates/core/src/keys.rs. */
data class KeyDef(val name: String, val label: String = name, val weight: Float = 1f) {
    /** The reserved action the Windows agent turns into this key press. */
    val action: String get() = "KEY_$name"
}

private fun keys(names: String) = names.split(" ").map { KeyDef(it) }

val KEYBOARD_ROWS: List<List<KeyDef>> = listOf(
    listOf(KeyDef("ESC", "Esc")) + (1..12).map { KeyDef("F$it") } + listOf(
        KeyDef("INSERT", "Ins"), KeyDef("HOME", "Home"), KeyDef("END", "End"),
        KeyDef("PAGEUP", "PgUp"), KeyDef("PAGEDOWN", "PgDn"), KeyDef("DELETE", "Del"),
    ),
    listOf(KeyDef("GRAVE", "`")) + keys("1 2 3 4 5 6 7 8 9 0") +
        listOf(KeyDef("MINUS", "-"), KeyDef("EQUALS", "="), KeyDef("BACKSPACE", "⌫", 1.8f)),
    listOf(KeyDef("TAB", "Tab", 1.5f)) + keys("Q W E R T Y U I O P") +
        listOf(KeyDef("LBRACKET", "["), KeyDef("RBRACKET", "]"), KeyDef("BACKSLASH", "\\")),
    listOf(KeyDef("CAPSLOCK", "Caps", 1.8f)) + keys("A S D F G H J K L") +
        listOf(KeyDef("SEMICOLON", ";"), KeyDef("QUOTE", "'"), KeyDef("ENTER", "Enter", 2f)),
    listOf(KeyDef("LSHIFT", "Shift", 2.2f)) + keys("Z X C V B N M") +
        listOf(KeyDef("COMMA", ","), KeyDef("PERIOD", "."), KeyDef("SLASH", "/"), KeyDef("UP", "▲")),
    listOf(
        KeyDef("LCTRL", "Ctrl", 1.5f), KeyDef("LALT", "Alt", 1.5f), KeyDef("SPACE", "Space", 5f),
        KeyDef("LEFT", "◀"), KeyDef("DOWN", "▼"), KeyDef("RIGHT", "▶"),
    ),
)
