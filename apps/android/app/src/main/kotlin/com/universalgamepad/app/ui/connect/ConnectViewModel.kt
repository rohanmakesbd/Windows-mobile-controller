package com.universalgamepad.app.ui.connect

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.universalgamepad.app.UniversalGamepadApp
import com.universalgamepad.app.data.SecretStore
import com.universalgamepad.app.net.ConnectionState
import com.universalgamepad.app.net.FoundPc
import com.universalgamepad.app.net.GamepadClient
import com.universalgamepad.app.net.PairingInfo
import com.universalgamepad.app.net.findPcs
import com.universalgamepad.app.net.lanBroadcastAddresses
import com.universalgamepad.app.net.usbBroadcastAddresses
import com.universalgamepad.app.net.withFingerprint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

data class ManualEntry(
    val host: String = "",
    val port: String = "",
    val fingerprint: String = "",
    val token: String = "",
    val name: String = "",
) {
    fun toPairingInfoOrNull(): PairingInfo? {
        val p = port.toIntOrNull() ?: return null
        if (host.isBlank() || fingerprint.isBlank() || token.isBlank()) return null
        return PairingInfo(host.trim(), p, fingerprint.trim(), token.trim(), name.trim())
    }
}

class ConnectViewModel(
    private val client: GamepadClient,
    private val secretStore: SecretStore,
) : ViewModel() {

    val connectionState: StateFlow<ConnectionState> = client.state

    var manualEntry: ManualEntry = ManualEntry()
        private set

    fun updateManualEntry(entry: ManualEntry) {
        manualEntry = entry
    }

    /** Called with the raw text a QR scan returned. Returns false if it wasn't a valid pairing code. */
    fun onQrScanned(rawText: String?): Boolean {
        val info = rawText?.let { PairingInfo.parse(it) } ?: return false
        client.connect(info)
        return true
    }

    fun connectManually(): Boolean {
        val info = manualEntry.toPairingInfoOrNull() ?: return false
        client.connect(info)
        return true
    }

    /** Connects to an already paired PC over the cable. Returns what to tell the user, or null. */
    suspend fun connectUsb(): String? = withContext(Dispatchers.IO) {
        val addresses = usbBroadcastAddresses()
        if (addresses.isEmpty()) {
            return@withContext "Plug in the cable and switch on USB tethering, then press this again"
        }
        val found = findPcs(addresses)
        if (found.isEmpty()) {
            return@withContext "No PC answered. Open the program on the PC and allow it through Windows Firewall"
        }
        val pc = found.firstOrNull { secretStore.deviceSecret(it.fingerprint) != null }
            ?: return@withContext "Pair with this PC once by QR code first"
        client.connect(PairingInfo(pc.host, pc.port, pc.fingerprint, token = "", name = pc.name), remember = false)
        null
    }

    fun knownPcs(): List<SecretStore.KnownPc> =
        secretStore.pairedFingerprints().mapNotNull { secretStore.knownPc(it) }

    /** PCs running the program on this network. Takes a few seconds. */
    suspend fun findOnWifi(): List<FoundPc> =
        withContext(Dispatchers.IO) { findPcs(lanBroadcastAddresses()) }

    fun isPaired(pc: FoundPc): Boolean = secretStore.deviceSecret(pc.fingerprint) != null

    /** Only for a PC that was paired before: a discovery answer alone is never trusted. */
    fun connectFound(pc: FoundPc) {
        if (!isPaired(pc)) return
        client.connect(PairingInfo(pc.host, pc.port, pc.fingerprint, token = "", name = pc.name))
    }

    /** Looks for the PC's present address first, because the router may have changed it. */
    suspend fun reconnectTo(pc: SecretStore.KnownPc) {
        val now = findOnWifi().withFingerprint(pc.fingerprint)
        // Token is unused on a reconnect (the saved device_secret takes over inside
        // GamepadClient.runSession), so any placeholder string is fine here.
        client.connect(
            PairingInfo(now?.host ?: pc.host, now?.port ?: pc.port, pc.fingerprint, token = "", name = pc.name),
        )
    }

    companion object {
        fun factory(app: UniversalGamepadApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ConnectViewModel(app.gamepadClient, app.secretStore) as T
        }
    }
}
