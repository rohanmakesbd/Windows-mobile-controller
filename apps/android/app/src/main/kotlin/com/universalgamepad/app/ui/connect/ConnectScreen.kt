package com.universalgamepad.app.ui.connect

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.universalgamepad.app.net.ConnectionPhase
import com.universalgamepad.app.net.FoundPc
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun ConnectScreen(
    viewModel: ConnectViewModel,
    onConnected: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.connectionState.collectAsState()
    var showManualEntry by remember { mutableStateOf(false) }
    var entry by remember { mutableStateOf(ManualEntry()) }
    var usbMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var found by remember { mutableStateOf<List<FoundPc>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var reconnecting by remember { mutableStateOf<Job?>(null) }

    fun search() {
        if (searching) return
        searching = true
        scope.launch {
            found = viewModel.findOnWifi()
            searching = false
        }
    }

    // Picking another way to connect drops a "Reconnect" that is still looking for its PC.
    fun stopReconnect() {
        reconnecting?.cancel()
        reconnecting = null
    }

    LaunchedEffect(Unit) { search() }

    val qrLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        viewModel.onQrScanned(result.contents)
    }

    LaunchedEffect(state.phase) {
        if (state.phase == ConnectionPhase.CONNECTED) onConnected()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Connect to PC") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (state.phase) {
                ConnectionPhase.CONNECTING -> {
                    Text("Connecting…")
                    ConnectionErrorText(state.error)
                }
                ConnectionPhase.RECONNECTING -> {
                    Text("Reconnecting…")
                    ConnectionErrorText(state.error)
                }
                ConnectionPhase.REJECTED -> Text(
                    "Connection refused" + (state.rejectReason?.let { ": $it" } ?: "")
                )
                else -> {}
            }

            Button(
                onClick = {
                    stopReconnect()
                    val options = ScanOptions()
                        .setOrientationLocked(false)
                        .setBeepEnabled(true)
                        .setPrompt("Point the camera at the QR code shown on your PC")
                    qrLauncher.launch(options)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Scan QR code")
            }

            Button(
                onClick = {
                    stopReconnect()
                    usbMessage = "Looking for the PC on the cable…"
                    scope.launch { usbMessage = viewModel.connectUsb() }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Connect by USB cable")
            }
            usbMessage?.let { message ->
                Text(message)
                TextButton(onClick = {
                    // Android has no public name for the tethering page, so fall back if it is missing.
                    runCatching { context.startActivity(Intent("android.settings.TETHER_SETTINGS")) }
                        .onFailure { context.startActivity(Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)) }
                }) { Text("Open tethering settings") }
            }

            Button(
                onClick = { showManualEntry = !showManualEntry },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (showManualEntry) "Hide manual entry" else "Enter details manually")
            }

            if (showManualEntry) {
                OutlinedTextField(
                    value = entry.host, onValueChange = { entry = entry.copy(host = it) },
                    label = { Text("PC's IP address") }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = entry.port, onValueChange = { entry = entry.copy(port = it) },
                    label = { Text("Port (shown on PC, usually 47615)") }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = entry.fingerprint, onValueChange = { entry = entry.copy(fingerprint = it) },
                    label = { Text("Fingerprint (fp=... on PC screen)") }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = entry.token, onValueChange = { entry = entry.copy(token = it) },
                    label = { Text("One-time code (tok=... on PC screen)") }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = entry.name, onValueChange = { entry = entry.copy(name = it) },
                    label = { Text("PC's name (optional)") }, modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        stopReconnect()
                        viewModel.updateManualEntry(entry)
                        viewModel.connectManually()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Connect") }
            }

            Text("PCs on this network")
            found.forEach { pc ->
                PcCard(pc.name.ifBlank { pc.host }, pc.host) {
                    if (viewModel.isPaired(pc)) {
                        Button(onClick = { stopReconnect(); viewModel.connectFound(pc) }) { Text("Connect") }
                    } else {
                        Text("Scan its QR code once to pair")
                    }
                }
            }
            if (!searching && found.isEmpty()) {
                Text("None found. Use the same Wi-Fi, press Start on the PC and allow it through Windows Firewall.")
            }
            TextButton(onClick = { search() }, enabled = !searching) {
                Text(if (searching) "Searching…" else "Search again")
            }

            val known = viewModel.knownPcs()
            if (known.isNotEmpty()) {
                Text("Previously paired PCs")
                known.forEach { pc ->
                    PcCard(pc.name.ifBlank { pc.host }, pc.host) {
                        Button(
                            onClick = {
                                stopReconnect()
                                reconnecting = scope.launch {
                                    viewModel.reconnectTo(pc)
                                    reconnecting = null
                                }
                            },
                            enabled = reconnecting == null,
                        ) {
                            Text(if (reconnecting == null) "Reconnect" else "Looking for the PC…")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PcCard(name: String, host: String, action: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(name)
            Text(host, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            action()
        }
    }
}

@Composable
private fun ConnectionErrorText(error: String?) {
    if (error == null) return
    Text(
        error,
        color = androidx.compose.material3.MaterialTheme.colorScheme.error,
        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
    )
}
