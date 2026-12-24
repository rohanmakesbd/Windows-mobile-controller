package com.universalgamepad.app.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.universalgamepad.app.layout.Layout
import com.universalgamepad.app.layout.PAD_PRESETS
import com.universalgamepad.app.net.ProfileSummary

@Composable
fun GamesScreen(
    viewModel: GamesViewModel,
    onProfileChosen: () -> Unit,
    onControlPc: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val status by viewModel.status.collectAsState()
    val custom by viewModel.custom.collectAsState()
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Layout?>(null) }
    var deleting by remember { mutableStateOf<Layout?>(null) }
    // The editor may have changed things since this screen was last shown.
    LaunchedEffect(Unit) { viewModel.reloadCustom() }

    if (creating) {
        NameDialog("New controller", "", askStart = true, onDismiss = { creating = false }) { name, start ->
            creating = false
            viewModel.create(name, start)
            onOpenEditor()
        }
    }
    renaming?.let { layout ->
        NameDialog("Rename", layout.name, askStart = false, onDismiss = { renaming = null }) { name, _ ->
            viewModel.rename(layout, name)
            renaming = null
        }
    }
    deleting?.let { layout ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${layout.name}?") },
            text = { Text("This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(layout)
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Games") },
                actions = {
                    IconButton(onClick = onOpenEditor) {
                        Icon(Icons.Filled.Edit, contentDescription = "Layout editor")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
            )
        }
    ) { padding ->
        val profiles = status?.profiles.orEmpty()
        LazyColumn(modifier = Modifier.padding(padding)) {
            item {
                Column {
                    val activeGame = status?.activeGame
                    if (activeGame != null) {
                        Text(
                            text = "Detected: $activeGame",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    } else {
                        Text(
                            text = "No game detected — pick a profile below",
                            modifier = Modifier.padding(16.dp),
                        )
                    }

                    // Mouse, keyboard, media and the rest need no game profile.
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        onClick = {
                            viewModel.choosePreset(null)
                            onControlPc()
                        },
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("🖥️ Control PC", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Mouse · Keyboard · Media · Shortcuts · Power",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    Text(
                        "Controllers (send keyboard and mouse)",
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (status?.activeProfile != null) {
                            item {
                                Card(onClick = { viewModel.forgetPreset(); onProfileChosen() }) {
                                    Text("↩ Game's own buttons", modifier = Modifier.padding(16.dp))
                                }
                            }
                        }
                        items(PAD_PRESETS) { preset ->
                            Card(
                                onClick = {
                                    viewModel.choosePreset(preset.id)
                                    onProfileChosen()
                                },
                            ) {
                                Text("🎮 ${preset.name}", modifier = Modifier.padding(16.dp))
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "My controllers",
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            items(custom) { layout ->
                CustomControllerCard(
                    name = layout.name,
                    onPlay = {
                        viewModel.choosePreset(layout.profileId)
                        onProfileChosen()
                    },
                    onEdit = {
                        viewModel.edit(layout)
                        onOpenEditor()
                    },
                    onRename = { renaming = layout },
                    onDelete = { deleting = layout },
                )
            }
            item {
                OutlinedButton(
                    onClick = { creating = true },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                ) { Text("+ New controller") }
            }

            if (profiles.isEmpty()) {
                item { Text("Waiting for the PC to report its profiles…", modifier = Modifier.padding(16.dp)) }
            }
            items(profiles) { profile: ProfileSummary ->
                val isActive = profile.profileId == status?.activeProfile
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    onClick = {
                        viewModel.selectProfile(profile)
                        onProfileChosen()
                    },
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(profile.gameName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${inputModeLabel(profile.inputMode)} · ${confidenceLabel(profile.confidence)}" +
                                if (isActive) " · Active" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

/** The PC sends names like "keyboardmouse"; show words a player understands. */
private fun inputModeLabel(mode: String): String = when (mode) {
    "keyboardmouse" -> "Keyboard + Mouse"
    "gamepad" -> "Gamepad"
    "hybrid" -> "Keyboard + Gamepad"
    else -> mode
}

/** Mirrors docs/STATUS.md's rule: unconfirmed bindings are shown as "Suggested", never "Detected". */
private fun confidenceLabel(confidence: String): String = when (confidence) {
    "verified" -> "Verified"
    "needs_verification" -> "Needs verification"
    else -> "Suggested"
}
