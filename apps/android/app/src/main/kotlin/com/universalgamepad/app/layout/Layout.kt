package com.universalgamepad.app.layout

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
    ) : Control()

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
