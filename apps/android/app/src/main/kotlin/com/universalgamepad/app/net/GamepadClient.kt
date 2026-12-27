package com.universalgamepad.app.net

import com.universalgamepad.app.data.SecretStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLSocket

private const val PING_INTERVAL_MS = 1_000L
private const val SOCKET_CONNECT_TIMEOUT_MS = 5_000
private const val SOCKET_READ_TIMEOUT_MS = 4_000 // agent releases keys after 3s of silence
private const val BACKOFF_INITIAL_MS = 500L
private const val BACKOFF_MAX_MS = 15_000L

enum class ConnectionPhase { DISCONNECTED, CONNECTING, CONNECTED, RECONNECTING, REJECTED }

data class ConnectionState(
    val phase: ConnectionPhase = ConnectionPhase.DISCONNECTED,
    val serverName: String? = null,
    val rejectReason: String? = null,
    /** Why the last attempt failed. Kept while retrying, cleared once connected. */
    val error: String? = null,
)

/**
 * Owns one logical connection to a Windows agent: TLS + pinning, the
 * Hello/HelloAck handshake, strictly increasing sequence numbers, a 1-second
 * ping loop (the agent releases all keys after 3s of silence — see
 * crates/windows-agent — so this must never be allowed to stall), and
 * reconnect with exponential backoff. One instance per app process.
 */
class GamepadClient(
    private val scope: CoroutineScope,
    private val secretStore: SecretStore,
    private val deviceId: String,
    private val deviceName: String,
) {
    private val _state = MutableStateFlow(ConnectionState())
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _status = MutableStateFlow<ServerMsg.Status?>(null)
    val status: StateFlow<ServerMsg.Status?> = _status.asStateFlow()

    /** The latest picture of the PC screen, while the PC Screen view asks for them. */
    private val _screen = MutableStateFlow<ServerMsg.Screen?>(null)
    val screen: StateFlow<ServerMsg.Screen?> = _screen.asStateFlow()

    /** Round trip to the PC in milliseconds, or null when not connected. */
    private val _latency = MutableStateFlow<Long?>(null)
    val latency: StateFlow<Long?> = _latency.asStateFlow()

    private val speaker = PcSpeaker()
    private val _pcSound = MutableStateFlow(false)
    val pcSound: StateFlow<Boolean> = _pcSound.asStateFlow()

    /** Plays the PC's sound on this phone, and asks again after a reconnect. */
    fun setPcSound(on: Boolean) {
        _pcSound.value = on
        if (!on) speaker.stop()
        send { ClientMsg.PcSound(it, on) }
    }

    fun sendMic(pcm: String) {
        send { ClientMsg.Mic(it, pcm) }
    }

    private val seq = AtomicLong(1)
    private val writeLock = Mutex()
    // One at a time, in call order: the agent drops messages that arrive out of sequence.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val sendDispatcher = Dispatchers.IO.limitedParallelism(1)
    private var socket: Socket? = null
    private var writer: BufferedWriter? = null
    private var sessionJob: Job? = null
    private var pairingInfo: PairingInfo? = null
    private var rememberAddress = true
    private var reconnectAttempt = 0
    private var wantsConnection = false

    /** Starts (or restarts) a connection using this pairing info. Call once per "Connect" tap. */
    fun connect(info: PairingInfo, remember: Boolean = true) {
        rememberAddress = remember
        pairingInfo = info
        wantsConnection = true
        reconnectAttempt = 0
        _state.value = ConnectionState(phase = ConnectionPhase.CONNECTING) // drops an old error
        restart()
    }

    /** Called when the app goes to background or the screen turns off: tells the agent to let go
     * of every held key immediately, rather than waiting for the 3s idle timeout. */
    fun releaseAllAndKeepConnection() {
        send { ClientMsg.ReleaseAll(it) }
    }

    fun disconnect() {
        wantsConnection = false
        sessionJob?.cancel()
        closeSocketQuietly()
        _state.value = ConnectionState(phase = ConnectionPhase.DISCONNECTED)
    }

    fun sendButton(action: String, pressed: Boolean) {
        send { ClientMsg.Button(it, action, if (pressed) ButtonState.PRESS else ButtonState.RELEASE) }
    }

    fun sendAxis(action: String, x: Float, y: Float) {
        send { ClientMsg.Axis(it, action, clampAxis(x), clampAxis(y)) }
    }

    fun sendMotion(action: String, dx: Float, dy: Float) {
        send { ClientMsg.Motion(it, action, dx, dy) }
    }

    fun sendTrigger(action: String, value: Float) {
        send { ClientMsg.Trigger(it, action, clampAxis(value).coerceAtLeast(0f)) }
    }

    fun sendText(text: String) {
        send { ClientMsg.Text(it, text) }
    }

    fun selectProfile(profileId: String) {
        send { ClientMsg.SelectProfile(it, profileId) }
    }

    fun requestStatus() {
        send { ClientMsg.GetStatus(it) }
    }

    fun requestScreen() {
        send { ClientMsg.GetScreen(it) }
    }

    fun sendPointer(x: Float, y: Float) {
        send { ClientMsg.Pointer(it, x, y) }
    }

    fun clearScreen() {
        _screen.value = null
    }

    /** Called when the PC's owner answers "No" to showing this phone's screen. */
    var onPhoneScreenDenied: (() -> Unit)? = null

    /** Mouse and keyboard input from the PC, while this phone shows its screen there. */
    var onPhoneInput: ((List<PhoneEvent>) -> Unit)? = null

    private val frameInFlight = AtomicBoolean(false)

    /** Sends a picture of this phone's screen, unless the last one is still on its way. */
    @Synchronized
    fun sendPhoneScreen(jpeg: String) {
        if (_state.value.phase != ConnectionPhase.CONNECTED) return
        if (!frameInFlight.compareAndSet(false, true)) return
        val msg = ClientMsg.PhoneScreen(seq.getAndIncrement(), jpeg)
        scope.launch(sendDispatcher) {
            try {
                trySend(msg)
            } finally {
                frameInFlight.set(false)
            }
        }
    }

    fun stopPhoneScreen() {
        send { ClientMsg.PhoneScreen(it, "") }
    }

    /**
     * Numbers and queues a message in one step. If a later number reached the socket first, the
     * agent would silently drop the earlier message, which could be a button release.
     */
    @Synchronized
    private fun send(build: (Long) -> ClientMsg) {
        val msg = build(seq.getAndIncrement())
        scope.launch(sendDispatcher) { trySend(msg) }
    }

    private suspend fun trySend(msg: ClientMsg) {
        val w = writer ?: return
        writeLock.withLock {
            try {
                w.write(encode(msg))
                w.flush()
            } catch (e: IOException) {
                // The read loop will notice the broken socket and trigger reconnect.
            }
        }
    }

    private fun restart() {
        sessionJob?.cancel()
        sessionJob = scope.launch(Dispatchers.IO) { runSession() }
    }

    private suspend fun runSession() {
        val info = pairingInfo ?: return
        _state.value = ConnectionState(phase = ConnectionPhase.CONNECTING, error = _state.value.error)
        var failure: String? = null
        try {
            val ctx = PinnedTrustManager.sslContextFor(info.fingerprint)
            val factory = ctx.socketFactory
            val plain = Socket()
            plain.tcpNoDelay = true
            plain.connect(java.net.InetSocketAddress(info.host, info.port), SOCKET_CONNECT_TIMEOUT_MS)
            val ssl = factory.createSocket(plain, info.host, info.port, true) as SSLSocket
            ssl.soTimeout = SOCKET_READ_TIMEOUT_MS
            ssl.startHandshake()
            socket = ssl
            val reader = BufferedReader(InputStreamReader(ssl.inputStream, Charsets.UTF_8))
            val w = BufferedWriter(OutputStreamWriter(ssl.outputStream, Charsets.UTF_8))
            writer = w

            val secret = secretStore.deviceSecret(info.fingerprint) ?: info.token
            seq.set(1)
            w.write(encode(ClientMsg.Hello(PROTOCOL_VERSION, deviceId, deviceName, secret)))
            w.flush()

            val firstLine = reader.readLine() ?: throw IOException("connection closed before HelloAck")
            val ack = decodeServerMsg(firstLine) as? ServerMsg.HelloAck
                ?: throw IOException("expected hello_ack, got something else")

            if (!ack.accepted) {
                _state.value = ConnectionState(
                    phase = ConnectionPhase.REJECTED,
                    serverName = ack.serverName,
                    rejectReason = ack.reason,
                )
                closeSocketQuietly()
                return // do not auto-retry a rejection (bad pairing, wrong PC, etc.)
            }

            ack.deviceSecret?.let { secretStore.saveDeviceSecret(info.fingerprint, it) }
            // A cable address is not kept, so "Reconnect" still finds the PC over Wi-Fi.
            if (rememberAddress) secretStore.saveKnownPc(info.fingerprint, info.host, info.port, info.name)
            reconnectAttempt = 0
            _state.value = ConnectionState(phase = ConnectionPhase.CONNECTED, serverName = ack.serverName)

            if (_pcSound.value) send { ClientMsg.PcSound(it, true) }

            val pingJob = scope.launch(Dispatchers.IO) { pingLoop() }
            try {
                readLoop(reader)
            } finally {
                pingJob.cancel()
            }
        } catch (e: Exception) {
            failure = describeConnectionError(e)
        } finally {
            closeSocketQuietly()
            // A cancelled session was replaced by a newer one, which reports for itself.
            if (wantsConnection && currentCoroutineContext().isActive) scheduleReconnect(failure)
        }
    }

    private suspend fun pingLoop() {
        while (true) {
            delay(PING_INTERVAL_MS)
            send { ClientMsg.Ping(it, System.currentTimeMillis()) }
            // The agent never pushes status, so ask: picks up new profiles and game changes.
            send { ClientMsg.GetStatus(it) }
        }
    }

    private suspend fun readLoop(reader: BufferedReader) {
        while (true) {
            // A read error goes up to runSession, which shows it on the Connect screen.
            val line = reader.readLine() ?: throw IOException("the PC closed the connection")
            if (line.isBlank()) continue
            val msg = try {
                decodeServerMsg(line)
            } catch (e: Exception) {
                continue // drop malformed lines rather than killing the connection
            }
            when (msg) {
                is ServerMsg.Status -> _status.value = msg
                is ServerMsg.Screen -> _screen.value = msg
                is ServerMsg.PhoneInput -> onPhoneInput?.invoke(msg.events)
                is ServerMsg.Error -> when (msg.code) {
                    "phone_screen_denied" -> onPhoneScreenDenied?.invoke()
                    "sound_unavailable" -> _pcSound.value = false
                }
                is ServerMsg.Pong -> _latency.value = (System.currentTimeMillis() - msg.ts).coerceAtLeast(0)
                is ServerMsg.Audio -> if (_pcSound.value) speaker.play(msg)
                is ServerMsg.HelloAck -> { /* only expected once, already consumed */ }
            }
        }
    }

    private fun scheduleReconnect(error: String?) {
        if (!wantsConnection) return
        _state.value = ConnectionState(phase = ConnectionPhase.RECONNECTING, error = error)
        val backoff = (BACKOFF_INITIAL_MS * (1 shl reconnectAttempt.coerceAtMost(5)))
            .coerceAtMost(BACKOFF_MAX_MS)
        reconnectAttempt++
        scope.launch(Dispatchers.IO) {
            delay(backoff + jitterMs())
            if (wantsConnection) restart()
        }
    }

    private fun jitterMs(): Long = (SecureRandom().nextInt(250)).toLong()

    private fun closeSocketQuietly() {
        try { socket?.close() } catch (_: IOException) {}
        socket = null
        writer = null
        _latency.value = null
        speaker.stop()
    }
}
