package com.universalgamepad.app.ui.connect

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val errorLine: @Composable () -> Unit = {
                state.lastError?.let { error ->
                    Text(
                        error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            when (state.phase) {
                ConnectionPhase.CONNECTING -> {
                    // A retry keeps the previous error on screen, so it can be read.
                    Text(if (state.lastError == null) "Connecting…" else "Reconnecting…")
                    errorLine()
                }
                ConnectionPhase.RECONNECTING -> {
                    Text("Reconnecting…")
                    errorLine()
                }
                ConnectionPhase.REJECTED -> Text(
                    "Connection refused" + (state.rejectReason?.let { ": $it" } ?: "")
                )
                else -> {}
            }

            Button(
                onClick = {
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
                        viewModel.updateManualEntry(entry)
                        viewModel.connectManually()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Connect") }
            }

            val known = viewModel.knownPcs()
            if (known.isNotEmpty()) {
                Text("Previously paired PCs")
                LazyColumn {
                    items(known) { pc ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(pc.name.ifBlank { pc.host })
                                Text(pc.host, style = MaterialTheme.typography.bodySmall)
                                Button(onClick = { viewModel.reconnectTo(pc) }) {
                                    Text("Reconnect")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
