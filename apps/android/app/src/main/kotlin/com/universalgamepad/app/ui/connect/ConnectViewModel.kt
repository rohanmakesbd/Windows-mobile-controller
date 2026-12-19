package com.universalgamepad.app.ui.connect

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.universalgamepad.app.UniversalGamepadApp
import com.universalgamepad.app.data.SecretStore
import com.universalgamepad.app.net.ConnectionState
import com.universalgamepad.app.net.GamepadClient
import com.universalgamepad.app.net.PairingInfo
import kotlinx.coroutines.flow.StateFlow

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

    fun knownPcs(): List<SecretStore.KnownPc> =
        secretStore.pairedFingerprints().mapNotNull { secretStore.knownPc(it) }

    fun reconnectTo(pc: SecretStore.KnownPc) {
        // Token is unused on a reconnect (the saved device_secret takes over inside
        // GamepadClient.runSession), so any placeholder string is fine here.
        client.connect(PairingInfo(pc.host, pc.port, pc.fingerprint, token = "", name = pc.name))
    }

    companion object {
        fun factory(app: UniversalGamepadApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ConnectViewModel(app.gamepadClient, app.secretStore) as T
        }
    }
}
