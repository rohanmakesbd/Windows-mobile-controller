package com.universalgamepad.app.layout

import com.universalgamepad.app.net.ActionSummary
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.ExperimentalSerializationApi
import java.util.UUID

/** How a button behaves while the finger is on it / off it. */
@Serializable
enum class PressMode {
    @SerialName("hold") HOLD,
    @SerialName("toggle") TOGGLE,
    @SerialName("tap") TAP,
    @SerialName("repeat") REPEAT,
}

/** One step of a macro: keys pressed together, or text to type, or a pause. */
@Serializable
data class MacroStep(
    val keys: List<String> = emptyList(),
    val text: String = "",
    @SerialName("wait_ms") val waitMs: Long = 0,
)

/** The action of a button that plays its [MacroStep]s; it is never sent to the PC. */
const val MACRO_ACTION = "MACRO"

/** Shared visual properties every on-screen control has. */
@Serializable
data class ControlStyle(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val opacity: Float = 1.0f,
    val color: String = "#FFFFFF",
    val label: String = "",
    /** Id of a picture from [buttonIcons]; empty shows [label]. Looks only, never what is pressed. */
    val icon: String = "",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("kind")
sealed class Control {
    abstract val id: String
    abstract val style: ControlStyle

    @Serializable
    @SerialName("button")
    data class ButtonControl(
        override val id: String,
        override val style: ControlStyle,
        val action: String,
        val mode: PressMode = PressMode.HOLD,
        /** Only used when mode == REPEAT. */
        val repeatMs: Long = 80,
        /** Whether sliding the finger on this button turns the camera. Null = automatic. */
        @SerialName("drag_look") val dragLook: Boolean? = null,
        /** What a macro button does; empty for an ordinary button. */
        val steps: List<MacroStep> = emptyList(),
    ) : Control() {
        /** Mouse-click buttons aim while held unless switched off, for drag shooting. */
        val aimsWhileHeld: Boolean get() = dragLook ?: action.startsWith("SYS_CLICK")
    }

    @Serializable
    @SerialName("stick")
    data class StickControl(
        override val id: String,
        override val style: ControlStyle,
        val action: String,
        val deadzone: Float = 0.1f,
        val sensitivity: Float = 1.0f,
    ) : Control()

    @Serializable
    @SerialName("dpad")
    data class DpadControl(
        override val id: String,
        override val style: ControlStyle,
        val upAction: String,
        val downAction: String,
        val leftAction: String,
        val rightAction: String,
    ) : Control()

    @Serializable
    @SerialName("trigger")
    data class TriggerControl(
        override val id: String,
        override val style: ControlStyle,
        val action: String,
    ) : Control()

    fun withStyle(newStyle: ControlStyle): Control = when (this) {
        is ButtonControl -> copy(style = newStyle)
        is StickControl -> copy(style = newStyle)
        is DpadControl -> copy(style = newStyle)
        is TriggerControl -> copy(style = newStyle)
    }

    /** A copy with a new id, offset slightly so a duplicate is visible next to the original. */
    fun duplicated(): Control {
        val offsetStyle = style.copy(x = style.x + 24f, y = style.y + 24f)
        val newId = UUID.randomUUID().toString()
        return when (this) {
            is ButtonControl -> copy(id = newId, style = offsetStyle)
            is StickControl -> copy(id = newId, style = offsetStyle)
            is DpadControl -> copy(id = newId, style = offsetStyle)
            is TriggerControl -> copy(id = newId, style = offsetStyle)
        }
    }
}

/** One saved layout for one profile. A profile can have several (On Foot, Vehicle, Menu...). */
@Serializable
data class Layout(
    val id: String,
    @SerialName("profile_id") val profileId: String,
    val name: String,
    val controls: List<Control> = emptyList(),
    /** Format version for this layout file, bumped only on a breaking schema change. */
    @SerialName("schema_version") val schemaVersion: Int = 1,
    /** Sliding on empty screen space moves the PC mouse, like the camera in a mobile game. */
    @SerialName("swipe_look") val swipeLook: Boolean = true,
    @SerialName("look_sensitivity") val lookSensitivity: Float = 1.0f,
    /** Fingerprint of the library defaults this was built from, see [refreshedGameLayout]. */
    @SerialName("catalog_stamp") val catalogStamp: String? = null,
)

val layoutJson = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    classDiscriminator = "kind"
}

fun Layout.toJson(): String = layoutJson.encodeToString(Layout.serializer(), this)

/** Returns null (never throws) on malformed input — callers decide how to surface the error. */
fun layoutFromJson(raw: String): Layout? = try {
    layoutJson.decodeFromString(Layout.serializer(), raw)
} catch (e: Exception) {
    null
}

fun newLayout(profileId: String, name: String): Layout =
    Layout(id = UUID.randomUUID().toString(), profileId = profileId, name = name)

fun newButton(action: String, x: Float, y: Float): Control.ButtonControl =
    Control.ButtonControl(
        id = UUID.randomUUID().toString(),
        style = ControlStyle(x = x, y = y, width = 96f, height = 96f, label = action),
        action = action,
    )

fun newStick(action: String, x: Float, y: Float): Control.StickControl =
    Control.StickControl(
        id = UUID.randomUUID().toString(),
        style = ControlStyle(x = x, y = y, width = 180f, height = 180f, label = action),
        action = action,
    )

fun newDpad(baseAction: String, x: Float, y: Float): Control.DpadControl =
    Control.DpadControl(
        id = UUID.randomUUID().toString(),
        style = ControlStyle(x = x, y = y, width = 160f, height = 160f, label = baseAction),
        upAction = "${baseAction}_UP",
        downAction = "${baseAction}_DOWN",
        leftAction = "${baseAction}_LEFT",
        rightAction = "${baseAction}_RIGHT",
    )

fun newTrigger(action: String, x: Float, y: Float): Control.TriggerControl =
    Control.TriggerControl(
        id = UUID.randomUUID().toString(),
        style = ControlStyle(x = x, y = y, width = 120f, height = 60f, label = action),
        action = action,
    )

/**
 * Default controls for a profile: one per action, always inside the screen.
 * Positions are in pixels, sizes in dp (matching how ControllerScreen draws them).
 * Sticks and d-pads go bottom-left, everything else in a grid bottom-right.
 */
fun defaultControls(actions: List<ActionSummary>, widthPx: Float, heightPx: Float, density: Float): List<Control> {
    val widthDp = widthPx / density
    val heightDp = heightPx / density
    val margin = 24f
    val gap = 12f
    val (sticks, buttons) = actions.partition { it.controlType == "stick" || it.controlType == "dpad" }

    val stickSize = minOf(160f, heightDp / 2f, widthDp / (2f * maxOf(1, sticks.size)))
    val stickControls = sticks.mapIndexed { i, a ->
        val x = margin + i * (stickSize + gap)
        val y = heightDp - margin - stickSize
        Control.StickControl(
            id = UUID.randomUUID().toString(),
            style = ControlStyle(x * density, y * density, stickSize, stickSize, label = a.displayName),
            action = a.id,
        )
    }

    val columns = if (buttons.size > 9) 4 else 3
    val rows = maxOf(1, (buttons.size + columns - 1) / columns)
    val size = minOf(72f, (heightDp - 2 * margin) / rows - gap, widthDp / 2f / columns - gap)
    val buttonControls = buttons.mapIndexed { i, a ->
        // The first button (usually the main action) sits in the bottom-right corner.
        val x = widthDp - margin - size - (i % columns) * (size + gap)
        val y = heightDp - margin - size - (i / columns) * (size + gap)
        Control.ButtonControl(
            id = UUID.randomUUID().toString(),
            style = ControlStyle(x * density, y * density, size, size, label = a.displayName),
            action = a.id,
        )
    }
    return stickControls + buttonControls
}

/** Move one control by a drag delta (pixels), keeping it inside [maxX] / [maxY]. */
fun Layout.moved(id: String, dx: Float, dy: Float, maxX: Float, maxY: Float): Layout = updated(id) {
    it.withStyle(
        it.style.copy(
            x = (it.style.x + dx).coerceIn(0f, maxX.coerceAtLeast(0f)),
            y = (it.style.y + dy).coerceIn(0f, maxY.coerceAtLeast(0f)),
        )
    )
}

/** Grow (positive [stepDp]) or shrink one control, keeping its shape. */
fun Layout.resized(id: String, stepDp: Float): Layout = updated(id) {
    val longest = maxOf(it.style.width, it.style.height)
    val scale = (longest + stepDp).coerceIn(MIN_CONTROL_DP, MAX_CONTROL_DP) / longest
    it.withStyle(it.style.copy(width = it.style.width * scale, height = it.style.height * scale))
}

fun Layout.updated(id: String, change: (Control) -> Control): Layout =
    copy(controls = controls.map { if (it.id == id) change(it) else it })

const val MIN_CONTROL_DP = 40f
const val MAX_CONTROL_DP = 260f

private fun keyPad(label: String, up: String, down: String, left: String, right: String, x: Float, y: Float) =
    Control.DpadControl(
        id = UUID.randomUUID().toString(),
        style = ControlStyle(x = x, y = y, width = 160f, height = 160f, label = label),
        upAction = "KEY_$up",
        downAction = "KEY_$down",
        leftAction = "KEY_$left",
        rightAction = "KEY_$right",
    )

fun wasdPad(x: Float, y: Float): Control.DpadControl = keyPad("WASD", "W", "S", "A", "D", x, y)

fun arrowPad(x: Float, y: Float): Control.DpadControl = keyPad("Arrows", "UP", "DOWN", "LEFT", "RIGHT", x, y)

/** A shooter set-up: move on the left; fire, aim and actions on the right. Positions in pixels. */
fun fpsControls(widthPx: Float, heightPx: Float, density: Float): List<Control> {
    fun button(action: String, label: String, size: Float, right: Float, bottom: Float): Control {
        val x = widthPx - (right + size) * density
        val y = heightPx - (bottom + size) * density
        val control = newButton(action, x.coerceAtLeast(0f), y.coerceAtLeast(0f))
        return control.copy(style = control.style.copy(width = size, height = size, label = label))
    }

    val stick = newStick("SYS_WASD", 32f * density, (heightPx - 174f * density).coerceAtLeast(0f))
    return listOf(
        stick.copy(style = stick.style.copy(width = 150f, height = 150f, label = "Move")),
        button("SYS_CLICK_LEFT", "Fire", 84f, right = 96f, bottom = 96f),
        button("SYS_CLICK_RIGHT", "Aim", 64f, right = 24f, bottom = 188f),
        button("KEY_SPACE", "Jump", 64f, right = 16f, bottom = 24f),
        button("KEY_C", "Crouch", 60f, right = 188f, bottom = 24f),
        button("KEY_R", "Reload", 56f, right = 188f, bottom = 100f),
        button("KEY_LSHIFT", "Run", 56f, right = 260f, bottom = 24f),
    )
}

/** The controls of a ready-made controller. Positions in pixels, sizes in dp. */
fun presetControls(preset: PadPreset, widthPx: Float, heightPx: Float, density: Float): List<Control> =
    preset.spots(widthPx / density, heightPx / density).map { spot ->
        val id = UUID.randomUUID().toString()
        val style = ControlStyle(
            x = spot.x * density,
            y = spot.y * density,
            width = spot.width,
            height = spot.height,
            label = spot.label,
        )
        when (spot.kind) {
            SpotKind.BUTTON -> Control.ButtonControl(id, style, spot.action)
            SpotKind.STICK -> Control.StickControl(id, style, spot.action)
            SpotKind.DPAD -> Control.DpadControl(id, style, "KEY_UP", "KEY_DOWN", "KEY_LEFT", "KEY_RIGHT")
        }
    }
