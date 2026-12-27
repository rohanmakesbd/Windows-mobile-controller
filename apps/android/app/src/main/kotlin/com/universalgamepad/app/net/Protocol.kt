package com.universalgamepad.app.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.ExperimentalSerializationApi

/**
 * This file is the Kotlin mirror of `crates/protocol/src/lib.rs`. Every
 * field name and every "t" tag value here MUST match the Rust side exactly,
 * because they talk to each other as newline-delimited JSON over one TLS
 * connection. If you change a field name here, change it in the Rust file
 * too (and bump PROTOCOL_VERSION if it's not backwards compatible).
 */
const val PROTOCOL_VERSION: Int = 1
const val DEFAULT_PORT: Int = 47615
const val MAX_LINE_BYTES: Int = 64 * 1024

@OptIn(ExperimentalSerializationApi::class)
val protocolJson: Json = Json {
    classDiscriminator = "t"
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Serializable
enum class ButtonState {
    @SerialName("press") PRESS,
    @SerialName("release") RELEASE,
}

/** Messages sent by the phone. Mirrors Rust's `ClientMsg`. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("t")
sealed class ClientMsg {

    @Serializable
    @SerialName("hello")
    data class Hello(
        @SerialName("protocol_version") val protocolVersion: Int,
        @SerialName("device_id") val deviceId: String,
        @SerialName("device_name") val deviceName: String,
        val secret: String,
    ) : ClientMsg()

    @Serializable
    @SerialName("button")
    data class Button(
        val seq: Long,
        val action: String,
        val state: ButtonState,
    ) : ClientMsg()

    @Serializable
    @SerialName("axis")
    data class Axis(
        val seq: Long,
        val action: String,
        val x: Float,
        val y: Float,
    ) : ClientMsg()

    @Serializable
    @SerialName("motion")
    data class Motion(
        val seq: Long,
        val action: String,
        val dx: Float,
        val dy: Float,
    ) : ClientMsg()

    @Serializable
    @SerialName("trigger")
    data class Trigger(
        val seq: Long,
        val action: String,
        val value: Float,
    ) : ClientMsg()

    /** Text typed on the phone, sent to the PC as Unicode. */
    @Serializable
    @SerialName("text")
    data class Text(
        val seq: Long,
        val text: String,
    ) : ClientMsg()

    @Serializable
    @SerialName("ping")
    data class Ping(
        val seq: Long,
        val ts: Long,
    ) : ClientMsg()

    @Serializable
    @SerialName("select_profile")
    data class SelectProfile(
        val seq: Long,
        @SerialName("profile_id") val profileId: String,
    ) : ClientMsg()

    @Serializable
    @SerialName("get_status")
    data class GetStatus(val seq: Long) : ClientMsg()

    @Serializable
    @SerialName("get_screen")
    data class GetScreen(val seq: Long) : ClientMsg()

    /** Puts the PC's pointer at a share (0..1) of its main screen. */
    @Serializable
    @SerialName("pointer")
    data class Pointer(val seq: Long, val x: Float, val y: Float) : ClientMsg()

    @Serializable
    @SerialName("phone_screen")
    data class PhoneScreen(val seq: Long, val jpeg: String) : ClientMsg()

    @Serializable
    @SerialName("pc_sound")
    data class PcSound(val seq: Long, val on: Boolean) : ClientMsg()

    @Serializable
    @SerialName("mic")
    data class Mic(val seq: Long, val pcm: String) : ClientMsg()

    @Serializable
    @SerialName("release_all")
    data class ReleaseAll(val seq: Long) : ClientMsg()

    @Serializable
    @SerialName("bye")
    object Bye : ClientMsg()

    /** Sequence number, if this message carries one (mirrors `ClientMsg::seq()`). */
    fun seq(): Long? = when (this) {
        is Button -> seq
        is Axis -> seq
        is Motion -> seq
        is Trigger -> seq
        is Text -> seq
        is Ping -> seq
        is SelectProfile -> seq
        is GetStatus -> seq
        is GetScreen -> seq
        is Pointer -> seq
        is PhoneScreen -> seq
        is PcSound -> seq
        is Mic -> seq
        is ReleaseAll -> seq
        is Hello, is Bye -> null
    }
}

@Serializable
data class ProfileSummary(
    @SerialName("profile_id") val profileId: String,
    @SerialName("game_name") val gameName: String,
    @SerialName("input_mode") val inputMode: String,
    /** "verified" | "suggested" | "needs_verification" (never "detected" unless verified) */
    val confidence: String,
    val actions: List<ActionSummary>,
)

@Serializable
data class ActionSummary(
    val id: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("control_type") val controlType: String,
)

/** One thing done with the PC's mouse or keyboard. Mirrors Rust's `PhoneEvent`. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("k")
sealed class PhoneEvent {
    @Serializable
    @SerialName("gesture")
    data class Gesture(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val ms: Long) : PhoneEvent()

    @Serializable
    @SerialName("text")
    data class Text(val text: String) : PhoneEvent()

    @Serializable
    @SerialName("key")
    data class Key(val key: String) : PhoneEvent()
}

/** Messages sent by the agent. Mirrors Rust's `ServerMsg`. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("t")
sealed class ServerMsg {

    @Serializable
    @SerialName("hello_ack")
    data class HelloAck(
        val accepted: Boolean,
        @SerialName("protocol_version") val protocolVersion: Int,
        val reason: String? = null,
        @SerialName("session_id") val sessionId: String? = null,
        @SerialName("server_name") val serverName: String,
        @SerialName("device_secret") val deviceSecret: String? = null,
    ) : ServerMsg()

    @Serializable
    @SerialName("pong")
    data class Pong(val seq: Long, val ts: Long) : ServerMsg()

    @Serializable
    @SerialName("status")
    data class Status(
        @SerialName("active_game") val activeGame: String? = null,
        @SerialName("active_profile") val activeProfile: String? = null,
        val profiles: List<ProfileSummary> = emptyList(),
        @SerialName("input_enabled") val inputEnabled: Boolean,
    ) : ServerMsg()

    @Serializable
    @SerialName("error")
    data class Error(val code: String, val message: String) : ServerMsg()

    @Serializable
    @SerialName("phone_input")
    data class PhoneInput(val events: List<PhoneEvent>) : ServerMsg()

    @Serializable
    @SerialName("audio")
    data class Audio(val rate: Int, val channels: Int, val pcm: String) : ServerMsg()

    @Serializable
    @SerialName("screen")
    data class Screen(
        val seq: Long,
        val width: Int,
        val height: Int,
        val jpeg: String,
        /** False from a PC too old to be controlled by touch. */
        val control: Boolean = false,
    ) : ServerMsg()
}

sealed class ProtocolError : Exception() {
    object TooLong : ProtocolError()
    data class Malformed(override val cause: Throwable) : ProtocolError()
    data class Version(val version: Int) : ProtocolError()
}

fun encode(msg: ClientMsg): String = protocolJson.encodeToString(ClientMsg.serializer(), msg) + "\n"

/** A screen picture is far longer than any other message from the PC. */
private const val MAX_SERVER_LINE_BYTES = 2 * 1024 * 1024

fun decodeServerMsg(line: String): ServerMsg {
    if (line.toByteArray(Charsets.UTF_8).size > MAX_SERVER_LINE_BYTES) throw ProtocolError.TooLong
    return try {
        protocolJson.decodeFromString(ServerMsg.serializer(), line.trim())
    } catch (e: Exception) {
        throw ProtocolError.Malformed(e)
    }
}

fun decodeClientMsg(line: String): ClientMsg {
    if (line.toByteArray(Charsets.UTF_8).size > MAX_LINE_BYTES) throw ProtocolError.TooLong
    return try {
        protocolJson.decodeFromString(ClientMsg.serializer(), line.trim())
    } catch (e: Exception) {
        throw ProtocolError.Malformed(e)
    }
}

const val MIN_PROTOCOL_VERSION: Int = 1

fun checkVersion(v: Int): Boolean = v in MIN_PROTOCOL_VERSION..PROTOCOL_VERSION

/** Rejects replayed / out-of-order messages, mirroring Rust's `SeqGuard`. */
class SeqGuard {
    private var last: Long? = null

    fun accept(seq: Long): Boolean {
        val l = last
        if (l != null && seq <= l) return false
        last = seq
        return true
    }
}
