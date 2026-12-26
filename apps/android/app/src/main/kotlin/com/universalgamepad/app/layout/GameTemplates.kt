package com.universalgamepad.app.layout

import java.util.UUID

/**
 * Genre templates for the game library. A template is a fixed set of on-screen
 * slots (positions copied from the shapes that already work in this app: the
 * [fpsControls] cluster for games without a look stick, and the [PAD_PRESETS]
 * two-stick layout for games with one) whose labels and actions a game entry
 * in `assets/games.json` may override slot by slot. Adding the 1000th game is
 * therefore data, not new layout code.
 *
 * Slot coordinates follow [Board]'s convention: design-space dp from the top
 * left of a 760 x 360 landscape screen, where a negative x is the distance
 * from the right edge to the control's right edge, and a negative y is the
 * distance from the bottom edge to the control's bottom edge.
 */
enum class TemplateSlotKind { BUTTON, STICK }

data class TemplateSlot(
    val id: String,
    val kind: TemplateSlotKind,
    /** The genre-generic button or stick label; a game override renames it. */
    val label: String,
    /** The action sent to the PC when no game override replaces it. */
    val action: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    /** Drawn only when a game gives it a key: templates cannot know these. */
    val optional: Boolean = false,
)

data class GenreTemplate(
    val id: String,
    val displayName: String,
    /** Whether sliding on empty screen space turns the camera/mouse. */
    val swipeLook: Boolean,
    val slots: List<TemplateSlot>,
    /** The genre this belongs to in the library filter, when it is a second shape for one. */
    val genre: String = id,
)

private fun btn(id: String, label: String, action: String, x: Float, y: Float, w: Float = 64f, h: Float = w) =
    TemplateSlot(id, TemplateSlotKind.BUTTON, label, action, x, y, w, h)

/** A button with no key of its own, see [TemplateSlot.optional]. */
private fun extra(id: String, x: Float, y: Float) =
    TemplateSlot(id, TemplateSlotKind.BUTTON, "Extra", "", x, y, 56f, 56f, optional = true)

/** Keyless buttons every shooter and open-world game may fill: a top row and a block above the move stick. */
private val SHARED_EXTRAS: List<TemplateSlot> =
    listOf(8f, 84f, 160f, 236f, -84f, -160f, -236f, -312f).mapIndexed { i, x ->
        TemplateSlot("top${i + 1}", TemplateSlotKind.BUTTON, "Extra", "", x, 8f, 68f, 44f, optional = true)
    } + (0 until 10).map { i -> extra("left${i + 1}", 24f + 64f * (i % 5), 64f + 64f * (i / 5)) }

private fun stick(id: String, label: String, action: String, x: Float, y: Float, size: Float = 120f) =
    TemplateSlot(id, TemplateSlotKind.STICK, label, action, x, y, size, size)

/** Bottom-left movement stick and bottom-right look/cursor stick (see [Board]). */
private fun moveStick(action: String = "SYS_WASD") = stick("move", "Move", action, 24f, -24f)
private fun lookStick() = stick("look", "Look", "SYS_MOUSE", -24f, -24f)

/*
 * Right-hand button cluster for templates without a look stick, taken from
 * fpsControls (right/bottom offsets in dp): a big primary button, a top-right
 * secondary, a corner jump button and a staggered row on their left.
 * Board x = -right offset, Board y = -bottom offset.
 */
private val SHOOT_PRIMARY = btn("primary", "Primary", "SYS_CLICK_LEFT", -96f, -96f, 84f)
private fun shootBtn(id: String, label: String, action: String, x: Float, y: Float, w: Float) =
    btn(id, label, action, x, y, w)

/*
 * Two rows of three buttons in the middle-right, above the look stick (whose
 * top edge sits 144dp from the bottom, i.e. at y=216 on a 360dp-tall design),
 * plus shoulder buttons along the top edge like the modern pad presets.
 */
private fun aimBtn(id: String, label: String, action: String, column: Int, row: Int) =
    btn(id, label, action, x = -16f - 72f * column, y = 56f + 72f * row)
private fun shoulderBtn(id: String, label: String, action: String, x: Float) =
    btn(id, label, action, x, 8f, 68f, 44f)

val GENRE_TEMPLATES: List<GenreTemplate> = listOf(
    GenreTemplate(
        id = "fps",
        displayName = "FPS",
        swipeLook = true,
        slots = listOf(
            moveStick(),
            SHOOT_PRIMARY.copy(id = "fire", label = "Fire"),
            shootBtn("aim", "Aim", "SYS_CLICK_RIGHT", -24f, -188f, 64f),
            shootBtn("jump", "Jump", "KEY_SPACE", -16f, -24f, 64f),
            shootBtn("reload", "Reload", "KEY_R", -188f, -100f, 56f),
            shootBtn("crouch", "Crouch", "KEY_C", -188f, -24f, 60f),
            shootBtn("sprint", "Run", "KEY_LSHIFT", -260f, -24f, 56f),
            shootBtn("interact", "Interact", "KEY_E", -260f, -92f, 56f),
            shootBtn("weapon1", "Weapon 1", "KEY_1", -24f, -268f, 56f),
            // Within reach of the right thumb.
            extra("thumb1", -188f, -168f),
            extra("thumb2", -104f, -192f),
            extra("thumb3", -260f, -160f),
            extra("thumb4", -332f, -24f),
            extra("thumb5", -332f, -92f),
        ) + SHARED_EXTRAS,
    ),
    GenreTemplate(
        id = "third_person_action",
        displayName = "Third-person action",
        swipeLook = true,
        slots = listOf(
            moveStick(),
            lookStick(),
            aimBtn("primary", "Attack", "SYS_CLICK_LEFT", column = 0, row = 1),
            aimBtn("secondary", "Aim / Block", "SYS_CLICK_RIGHT", column = 1, row = 1),
            aimBtn("jump", "Jump", "KEY_SPACE", column = 0, row = 0),
            aimBtn("interact", "Interact", "KEY_E", column = 1, row = 0),
            aimBtn("ability1", "Ability 1", "KEY_Q", column = 2, row = 0),
            aimBtn("ability2", "Ability 2", "KEY_F", column = 2, row = 1),
        ),
    ),
    GenreTemplate(
        id = "open_world",
        displayName = "Open world",
        swipeLook = true,
        slots = listOf(
            moveStick(),
            lookStick(),
            aimBtn("primary", "Attack / Fire", "SYS_CLICK_LEFT", column = 0, row = 1),
            aimBtn("secondary", "Aim / Block", "SYS_CLICK_RIGHT", column = 1, row = 1),
            aimBtn("jump", "Jump", "KEY_SPACE", column = 0, row = 0),
            aimBtn("interact", "Interact", "KEY_E", column = 1, row = 0),
            aimBtn("sprint", "Run", "KEY_LSHIFT", column = 2, row = 0),
            aimBtn("vehicle_use", "Vehicle / Use", "KEY_F", column = 2, row = 1),
            shoulderBtn("map", "Map", "KEY_M", -8f),
            // Within reach of the right thumb.
            extra("thumb1", -232f, 56f),
            extra("thumb2", -232f, 128f),
            extra("thumb3", -160f, -24f),
            extra("thumb4", -232f, -24f),
            extra("thumb5", -304f, -24f),
        ) + SHARED_EXTRAS,
    ),
    GenreTemplate(
        id = "action_rpg",
        displayName = "Action RPG",
        swipeLook = true,
        slots = listOf(
            moveStick(),
            lookStick(),
            aimBtn("primary", "Attack", "SYS_CLICK_LEFT", column = 0, row = 1),
            aimBtn("secondary", "Heavy / Block", "SYS_CLICK_RIGHT", column = 1, row = 1),
            aimBtn("dodge", "Dodge", "KEY_SPACE", column = 0, row = 0),
            aimBtn("interact", "Interact", "KEY_E", column = 1, row = 0),
            aimBtn("ability1", "Ability 1", "KEY_Q", column = 2, row = 0),
            aimBtn("ability2", "Ability 2", "KEY_F", column = 2, row = 1),
            // Within reach of the right thumb, as in open_world.
            extra("thumb1", -232f, 56f),
            extra("thumb2", -232f, 128f),
            extra("thumb3", -160f, -24f),
            extra("thumb4", -232f, -24f),
            extra("thumb5", -304f, -24f),
        ) + SHARED_EXTRAS,
    ),
    GenreTemplate(
        id = "moba",
        displayName = "MOBA",
        swipeLook = false,
        slots = listOf(
            stick("cursor", "Cursor", "SYS_MOUSE", 24f, -24f),
            aimBtn("attack", "Attack / Move", "SYS_CLICK_RIGHT", column = 0, row = 1),
            aimBtn("ability1", "Ability 1", "KEY_Q", column = 0, row = 0),
            aimBtn("ability2", "Ability 2", "KEY_W", column = 1, row = 0),
            aimBtn("ability3", "Ability 3", "KEY_E", column = 2, row = 0),
            aimBtn("ability4", "Ultimate", "KEY_R", column = 2, row = 1),
            shoulderBtn("summoner1", "Spell / Item 1", "KEY_D", -8f),
            shoulderBtn("summoner2", "Spell / Item 2", "KEY_F", -84f),
        ),
    ),
    GenreTemplate(
        id = "strategy",
        displayName = "Strategy",
        swipeLook = false,
        slots = listOf(
            stick("cursor", "Cursor", "SYS_MOUSE", 24f, -24f),
            aimBtn("select", "Select", "SYS_CLICK_LEFT", column = 0, row = 1),
            aimBtn("command", "Move / Command", "SYS_CLICK_RIGHT", column = 1, row = 1),
            aimBtn("action1", "Action 1", "KEY_Q", column = 0, row = 0),
            aimBtn("action2", "Action 2", "KEY_SPACE", column = 1, row = 0),
            aimBtn("group1", "Group 1", "KEY_1", column = 2, row = 0),
            aimBtn("group2", "Group 2", "KEY_2", column = 2, row = 1),
            shoulderBtn("menu", "Menu", "KEY_ESC", -8f),
        ),
    ),
    GenreTemplate(
        id = "racing",
        displayName = "Racing",
        swipeLook = false,
        slots = listOf(
            moveStick(),
            SHOOT_PRIMARY.copy(id = "boost", label = "Boost", action = "KEY_LSHIFT"),
            shootBtn("handbrake", "Handbrake", "KEY_SPACE", -16f, -24f, 64f),
            shootBtn("gear_up", "Gear Up", "KEY_E", -188f, -100f, 56f),
            shootBtn("gear_down", "Gear Down", "KEY_Q", -260f, -92f, 56f),
            shootBtn("camera", "Camera", "KEY_C", -260f, -24f, 56f),
            shootBtn("reset", "Reset", "KEY_R", -24f, -188f, 64f),
        ),
    ),
    GenreTemplate(
        id = "football",
        displayName = "Football",
        swipeLook = false,
        slots = listOf(
            moveStick(),
            aimBtn("shoot", "Shoot", "SYS_CLICK_LEFT", column = 0, row = 1),
            aimBtn("pass", "Pass", "SYS_CLICK_RIGHT", column = 1, row = 1),
            aimBtn("sprint", "Sprint", "KEY_LSHIFT", column = 0, row = 0),
            aimBtn("through", "Through Ball", "KEY_A", column = 1, row = 0),
            aimBtn("cross", "Cross / Lob", "KEY_S", column = 2, row = 0),
            aimBtn("switch_player", "Switch Player", "KEY_Q", column = 2, row = 1),
            shoulderBtn("skill", "Skill", "KEY_E", -84f),
        ),
    ),
    GenreTemplate(
        id = "basketball",
        displayName = "Basketball",
        swipeLook = false,
        slots = listOf(
            moveStick(),
            aimBtn("pass", "Pass", "KEY_SPACE", column = 1, row = 1),
            aimBtn("shoot", "Shoot", "KEY_NUMPAD5", column = 0, row = 1),
            aimBtn("lob_block", "Lob / Block", "KEY_NUMPAD3", column = 0, row = 0),
            aimBtn("bounce_pass", "Bounce Pass", "KEY_NUMPAD1", column = 1, row = 0),
            aimBtn("post_up", "Post Up", "KEY_LSHIFT", column = 2, row = 0),
        ),
    ),
    GenreTemplate(
        id = "fighting",
        displayName = "Fighting",
        swipeLook = false,
        slots = listOf(
            moveStick(),
            SHOOT_PRIMARY.copy(id = "attack1", label = "Attack 1", action = "KEY_J"),
            shootBtn("attack2", "Attack 2", "KEY_K", -16f, -24f, 64f),
            shootBtn("attack3", "Attack 3", "KEY_L", -260f, -92f, 56f),
            shootBtn("attack4", "Attack 4", "KEY_I", -188f, -100f, 56f),
            shootBtn("attack5", "Attack 5", "KEY_U", -188f, -24f, 60f),
            shootBtn("attack6", "Attack 6", "KEY_O", -260f, -24f, 56f),
            shootBtn("special", "Special", "KEY_H", -24f, -188f, 64f),
        ),
    ),
    GenreTemplate(
        id = "platformer",
        displayName = "Platformer",
        swipeLook = false,
        slots = listOf(
            moveStick(action = "SYS_ARROWS"),
            SHOOT_PRIMARY.copy(id = "primary", label = "Attack / Use", action = "KEY_X"),
            shootBtn("jump", "Jump", "KEY_SPACE", -16f, -24f, 64f),
            shootBtn("dash", "Dash", "KEY_LSHIFT", -188f, -24f, 60f),
            shootBtn("secondary", "Secondary", "KEY_C", -188f, -100f, 56f),
            shootBtn("interact", "Interact", "KEY_E", -260f, -24f, 56f),
            shootBtn("extra", "Special", "KEY_R", -260f, -92f, 56f),
        ),
    ),
    GenreTemplate(
        id = "survival_crafting",
        displayName = "Survival / Crafting",
        swipeLook = true,
        slots = listOf(
            moveStick(),
            lookStick(),
            aimBtn("primary", "Use / Attack", "SYS_CLICK_LEFT", column = 0, row = 1),
            aimBtn("secondary", "Alt / Block", "SYS_CLICK_RIGHT", column = 1, row = 1),
            aimBtn("jump", "Jump", "KEY_SPACE", column = 0, row = 0),
            aimBtn("interact", "Interact", "KEY_E", column = 1, row = 0),
            aimBtn("sprint", "Run", "KEY_LSHIFT", column = 2, row = 0),
            aimBtn("crouch", "Crouch", "KEY_C", column = 2, row = 1),
            shoulderBtn("inventory", "Inventory", "KEY_TAB", -8f),
        ),
    ),
    // Racers that steer with single keys: no stick, steering left and pedals right.
    GenreTemplate(
        id = "racing_keys",
        displayName = "Racing",
        genre = "racing",
        swipeLook = false,
        slots = listOf(
            btn("steer_left", "◀ Steer", "KEY_LEFT", 24f, -24f, 96f),
            btn("steer_right", "Steer ▶", "KEY_RIGHT", 132f, -24f, 96f),
            btn("gas", "Gas", "KEY_UP", -24f, -24f, 104f),
            btn("brake", "Brake", "KEY_DOWN", -140f, -24f, 92f),
            btn("gear_up", "Gear Up", "KEY_E", -24f, -144f),
            btn("gear_down", "Gear Down", "KEY_Q", -100f, -144f),
            extra("extra1", -176f, -144f),
            extra("extra2", -252f, -144f),
            extra("extra3", 24f, -132f),
            extra("extra4", 92f, -132f),
            extra("extra5", 160f, -132f),
            shoulderBtn("camera", "Camera", "KEY_C", 8f),
            shoulderBtn("reset", "Reset", "KEY_R", 84f),
            shoulderBtn("pause", "Pause", "KEY_ESC", -8f),
            // Keyless top-row buttons for simulators with more switches (lights, horn, wipers).
        ) + listOf(160f, 236f, -84f, -160f, -236f).mapIndexed { i, x ->
            TemplateSlot("top${i + 1}", TemplateSlotKind.BUTTON, "Extra", "", x, 8f, 68f, 44f, optional = true)
        },
    ),
    // MOBAs played over the shoulder, where the mouse aims the camera.
    GenreTemplate(
        id = "moba_aim",
        displayName = "MOBA",
        genre = "moba",
        swipeLook = true,
        slots = listOf(
            moveStick(),
            lookStick(),
            btn("attack", "Fire", "SYS_CLICK_LEFT", -160f, -40f, 84f),
            btn("cancel", "Cancel", "SYS_CLICK_RIGHT", -256f, -92f, 56f),
            btn("jump", "Jump", "KEY_SPACE", -256f, -24f, 56f),
            btn("ability1", "Ability 1", "KEY_1", -220f, -156f, 60f),
            btn("ability2", "Ability 2", "KEY_2", -152f, -156f, 60f),
            btn("ability3", "Ability 3", "KEY_3", -84f, -156f, 60f),
            btn("ability4", "Ultimate", "KEY_4", -16f, -156f, 60f),
            btn("relic1", "Relic 1", "KEY_F", -16f, 84f, 56f),
            btn("relic2", "Relic 2", "KEY_G", -80f, 84f, 56f),
            btn("consumable1", "Item 1", "KEY_C", -144f, 84f, 56f),
            btn("consumable2", "Item 2", "KEY_Z", -208f, 84f, 56f),
            shoulderBtn("recall", "Recall", "KEY_B", -8f),
            shoulderBtn("store", "Store", "KEY_I", -84f),
        ),
    ),
    // Mobile shooters on a PC emulator. The defaults are BlueStacks' Free Fire controls.
    GenreTemplate(
        id = "emulator_shooter",
        displayName = "FPS",
        genre = "fps",
        swipeLook = true,
        slots = listOf(
            moveStick(),
            lookStick(),
            btn("fire", "Fire", "SYS_CLICK_LEFT", -160f, -40f, 84f),
            btn("jump", "Jump", "KEY_SPACE", -256f, -24f, 56f),
            btn("crouch", "Crouch", "KEY_C", -256f, -92f, 56f),
            btn("prone", "Prone", "KEY_Z", -324f, -24f, 56f),
            btn("scope", "Scope", "SYS_CLICK_RIGHT", -16f, -156f, 60f),
            btn("gloo", "Gloo Wall", "KEY_Q", -84f, -156f, 60f),
            btn("skill", "Skill", "KEY_E", -152f, -156f, 60f),
            btn("reload", "Reload", "KEY_R", -220f, -156f, 60f),
            btn("weapon1", "Weapon 1", "KEY_1", -16f, 84f, 56f),
            btn("weapon2", "Weapon 2", "KEY_2", -80f, 84f, 56f),
            btn("weapon3", "Weapon 3", "KEY_3", -144f, 84f, 56f),
            btn("heal", "Heal", "KEY_4", -208f, 84f, 56f),
            btn("grenade", "Grenade", "KEY_5", -272f, 84f, 56f),
            btn("sprint", "Sprint", "KEY_LSHIFT", 24f, -156f, 56f),
            btn("interact", "Pick up", "KEY_F", 92f, -156f, 56f),
            btn("interact2", "Action 2", "KEY_G", 160f, -156f, 56f),
            btn("look_around", "Look Around", "KEY_V", 24f, -220f, 56f),
            shoulderBtn("cursor", "F1 Cursor", "KEY_F1", 8f),
            shoulderBtn("map", "Map", "KEY_M", 84f),
            shoulderBtn("bag", "Bag", "KEY_TAB", -8f),
            shoulderBtn("revive", "Revive", "KEY_B", -84f),
        ),
    ),
)

fun genreTemplate(id: String): GenreTemplate? = GENRE_TEMPLATES.find { it.id == id }

/** Stick actions the PC side turns into movement or mouse motion (crates/input-keyboard). */
val VALID_STICK_ACTIONS: Set<String> = setOf("SYS_WASD", "SYS_ARROWS", "SYS_MOUSE")

/** Mouse buttons and scroll clicks a button control may send. */
val VALID_MOUSE_BUTTON_ACTIONS: Set<String> =
    setOf("SYS_CLICK_LEFT", "SYS_CLICK_RIGHT", "SYS_SCROLL_UP", "SYS_SCROLL_DOWN")

/**
 * Key names the PC side can send: every name on the on-screen keyboard
 * ([KEYBOARD_ROWS]) plus the rest of crates/core's key table (right-hand
 * modifiers, numpad and media keys), so a catalog entry can never name a key
 * the agent would silently drop.
 */
val VALID_KEY_NAMES: Set<String> =
    KEYBOARD_ROWS.flatten().map { it.name }.toSet() + setOf(
        "RSHIFT", "RCTRL", "RALT", "LWIN", "RWIN", "PAUSE",
        "NUMPAD0", "NUMPAD1", "NUMPAD2", "NUMPAD3", "NUMPAD4",
        "NUMPAD5", "NUMPAD6", "NUMPAD7", "NUMPAD8", "NUMPAD9",
        "VOLUMEMUTE", "VOLUMEDOWN", "VOLUMEUP",
        "MEDIANEXT", "MEDIAPREV", "MEDIASTOP", "PLAYPAUSE",
    )

fun isValidKeyName(name: String): Boolean = name in VALID_KEY_NAMES

fun isValidButtonAction(action: String): Boolean =
    action in VALID_MOUSE_BUTTON_ACTIONS ||
        (action.startsWith("KEY_") && isValidKeyName(action.removePrefix("KEY_")))

fun isValidStickAction(action: String): Boolean = action in VALID_STICK_ACTIONS

/**
 * The layout a library game starts with: its template's slots, with the game's
 * overrides applied (hidden slots dropped, the rest renamed/re-keyed), placed
 * by the same [Board] scaling the pad presets use so nothing overlaps on a
 * narrow phone screen. Positions in pixels, sizes in dp, like [presetControls].
 * An unknown template falls back to an empty layout rather than throwing.
 */
fun buildGameLayout(entry: GameEntry, widthPx: Float, heightPx: Float, density: Float): Layout {
    val template = genreTemplate(entry.template)
        ?: return newLayout(gameLayoutProfileId(entry.id), entry.name)
    val overrides = entry.overrides.associateBy { it.slot }
    val board = Board(widthPx / density, heightPx / density)
    val steps = mutableListOf<List<MacroStep>>()
    for (slot in template.slots) {
        val override = overrides[slot.id]
        if (override?.hide == true) continue
        val combo = override?.keys.orEmpty()
        val action = if (combo.isNotEmpty()) MACRO_ACTION
        else override?.action?.takeIf { it.isNotBlank() } ?: slot.action
        if (action.isBlank()) continue
        val label = override?.label?.takeIf { it.isNotBlank() } ?: slot.label
        val kind = when (slot.kind) {
            TemplateSlotKind.BUTTON -> SpotKind.BUTTON
            TemplateSlotKind.STICK -> SpotKind.STICK
        }
        board.add(kind, label, action, slot.x, slot.y, slot.width, slot.height)
        steps += if (combo.isEmpty()) emptyList() else listOf(MacroStep(keys = combo))
    }
    // Sticks always keep their text, so they take no part in choosing icons.
    val icons = libraryIcons(board.spots.map { if (it.kind == SpotKind.BUTTON) it.label else "" })
    val controls = board.spots.mapIndexed { index, spot ->
        val style = ControlStyle(
            x = spot.x * density,
            y = spot.y * density,
            width = spot.width,
            height = spot.height,
            label = spot.label,
            icon = icons[index],
        )
        val id = UUID.randomUUID().toString()
        when (spot.kind) {
            SpotKind.BUTTON -> Control.ButtonControl(id, style, spot.action, steps = steps[index])
            SpotKind.STICK -> Control.StickControl(id, style, spot.action)
            SpotKind.DPAD -> error("genre templates never use a d-pad spot")
        }
    }
    return Layout(
        id = UUID.randomUUID().toString(),
        profileId = gameLayoutProfileId(entry.id),
        name = entry.name,
        controls = controls,
        swipeLook = template.swipeLook,
    ).stamped()
}
