package com.universalgamepad.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.universalgamepad.app.ui.common.buzz
import kotlin.math.roundToInt
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onCheckForUpdate: () -> Unit, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text("Haptics", modifier = Modifier.weight(1f))
                Switch(checked = settings.hapticsEnabled, onCheckedChange = { viewModel.setHaptics(it) })
            }
            if (settings.hapticsEnabled) {
                val context = LocalContext.current
                var strength by remember(settings.vibration) { mutableStateOf(settings.vibration.toFloat()) }
                Text("Vibration strength: ${strength.roundToInt()}%")
                Slider(
                    value = strength,
                    onValueChange = { strength = it },
                    onValueChangeFinished = {
                        viewModel.setVibration(strength.roundToInt())
                        buzz(context, strength.roundToInt())
                    },
                    valueRange = 1f..100f,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text("Dark theme", modifier = Modifier.weight(1f))
                Switch(checked = settings.darkTheme, onCheckedChange = { viewModel.setDarkTheme(it) })
            }
            Text("Update channel", modifier = Modifier.padding(top = 16.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                RadioButton(
                    selected = settings.updateChannel == UpdateChannel.STABLE,
                    onClick = { viewModel.setUpdateChannel(UpdateChannel.STABLE) },
                )
                Text("Stable")
                RadioButton(
                    selected = settings.updateChannel == UpdateChannel.BETA,
                    onClick = { viewModel.setUpdateChannel(UpdateChannel.BETA) },
                )
                Text("Beta")
            }
            Button(onClick = onCheckForUpdate, modifier = Modifier.padding(top = 16.dp)) {
                Text("Check for updates")
            }
        }
    }
}
