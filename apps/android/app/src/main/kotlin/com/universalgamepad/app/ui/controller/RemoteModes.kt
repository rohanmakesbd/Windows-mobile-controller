package com.universalgamepad.app.ui.controller

import android.app.Activity
import android.content.Context
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.provider.Settings
import com.universalgamepad.app.screen.PhoneControlService
import com.universalgamepad.app.screen.ScreenShareService
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalgamepad.app.net.ConnectionPhase

private val SCREEN = Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 56.dp, bottom = 12.dp)

/** A screen made of equal rows of big buttons. */
@Composable
private fun ButtonGrid(content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = SCREEN, verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun ColumnScope.GridRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().weight(1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun RowScope.Tile(label: String, weight: Float = 1f, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.weight(weight).fillMaxHeight(),
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(label, textAlign = TextAlign.Center, fontSize = 16.sp)
    }
}

/** Starts or stops showing this phone's screen on the PC. */
@Composable
private fun RowScope.PhoneShareTile() {
    val context = LocalContext.current
    val sharing by ScreenShareService.isSharing.collectAsState()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val consent = result.data
        if (result.resultCode == Activity.RESULT_OK && consent != null) {
            ScreenShareService.start(context, consent)
        }
    }
    Tile(if (sharing) "⏹ Stop showing phone" else "📱 Show phone on PC") {
        if (sharing) {
            ScreenShareService.stop(context)
        } else {
            val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            // The whole screen, never "a single app": PC clicks are placed on the whole screen.
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            } else {
                manager.createScreenCaptureIntent()
            }
            ask.launch(intent)
        }
    }
}

/** The mode chooser shown after picking a game. */
@Composable
fun ModeMenu(vm: ControllerViewModel, onPick: (PlayMode) -> Unit, onBackToGames: () -> Unit) {
    val pcSound by vm.pcSound.collectAsState()
    ButtonGrid {
        GridRow {
            Tile(if (pcSound) "🔇 Stop PC sound" else "🔊 PC sound on phone") { vm.setPcSound(!pcSound) }
            Tile("📷 Phone camera") { onPick(PlayMode.CAMERA) }
            Tile("🎤 Phone mic") { onPick(PlayMode.MIC) }
        }
        GridRow {
            Tile("🎮\nGamepad") { onPick(PlayMode.GAMEPAD) }
            Tile("🖱️\nMouse") { onPick(PlayMode.MOUSE) }
            Tile("⌨️\nKeyboard") { onPick(PlayMode.KEYBOARD) }
            Tile("✍️\nবাংলা টাইপ") { onPick(PlayMode.TYPE) }
        }
        GridRow {
            Tile("🎵\nMedia") { onPick(PlayMode.MEDIA) }
            Tile("⚡\nShortcuts") { onPick(PlayMode.SHORTCUTS) }
            Tile("📽️\nPresentation") { onPick(PlayMode.PRESENT) }
            Tile("🔌\nPower") { onPick(PlayMode.POWER) }
        }
        GridRow {
            Tile("🖥️ See PC screen") { onPick(PlayMode.SCREEN) }
            PhoneShareTile()
        }
        val context = LocalContext.current
        val controlOn by PhoneControlService.enabled.collectAsState()
        TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
            Text(if (controlOn) "PC control of this phone: On" else "Let the PC control this phone (turn on)")
        }
        TextButton(onClick = onBackToGames) { Text("◀ Games") }
    }
}

@Composable
fun MediaRemote(vm: ControllerViewModel) {
    ButtonGrid {
        GridRow {
            Tile("⏮\nPrevious") { vm.tap("KEY_MEDIAPREV") }
            Tile("⏯\nPlay / Pause", weight = 2f) { vm.tap("KEY_PLAYPAUSE") }
            Tile("⏭\nNext") { vm.tap("KEY_MEDIANEXT") }
        }
        GridRow {
            Tile("🔉\nVolume −") { vm.tap("KEY_VOLUMEDOWN") }
            Tile("🔇\nMute") { vm.tap("KEY_VOLUMEMUTE") }
            Tile("🔊\nVolume +") { vm.tap("KEY_VOLUMEUP") }
        }
        // Arrow keys and F move through and full-screen most video players.
        GridRow {
            Tile("⏪ Back") { vm.tap("KEY_LEFT") }
            Tile("⛶ Full screen (F)") { vm.tap("KEY_F") }
            Tile("Forward ⏩") { vm.tap("KEY_RIGHT") }
        }
        // TikTok, Reels and Shorts ignore the media keys: they change video with Up / Down.
        GridRow {
            Tile("▲ Previous video") { vm.tap("KEY_UP") }
            Tile("⛶ Browser full screen (F11)") { vm.tap("KEY_F11") }
            Tile("▼ Next video") { vm.tap("KEY_DOWN") }
        }
    }
}

/** Label to the shortcut names understood by crates/input-keyboard. */
private val SHORTCUTS = listOf(
    listOf("Copy" to "COPY", "Paste" to "PASTE", "Cut" to "CUT", "Undo" to "UNDO", "Redo" to "REDO"),
    listOf("Select all" to "SELECT_ALL", "Save" to "SAVE", "Find" to "FIND", "Refresh" to "REFRESH", "Screenshot" to "SCREENSHOT"),
    listOf("New tab" to "NEW_TAB", "Close tab" to "CLOSE_TAB", "Switch app" to "SWITCH_APP", "Close app" to "CLOSE_APP", "Task view" to "TASK_VIEW"),
    listOf("Desktop" to "DESKTOP", "File explorer" to "EXPLORER", "Task manager" to "TASK_MANAGER"),
)

@Composable
fun Shortcuts(vm: ControllerViewModel) {
    ButtonGrid {
        SHORTCUTS.forEach { row ->
            GridRow { row.forEach { (label, name) -> Tile(label) { vm.tap("SYS_SC_$name") } } }
        }
    }
}

@Composable
fun Presentation(vm: ControllerViewModel) {
    ButtonGrid {
        Row(modifier = Modifier.fillMaxWidth().weight(3f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("◀\nPrevious") { vm.tap("KEY_LEFT") }
            Tile("▶\nNext slide", weight = 2f) { vm.tap("KEY_RIGHT") }
        }
        GridRow {
            Tile("Start (F5)") { vm.tap("KEY_F5") }
            Tile("Black screen") { vm.tap("KEY_B") }
            Tile("End (Esc)") { vm.tap("KEY_ESC") }
        }
    }
}

private enum class PowerChoice(val label: String, val action: String) {
    LOCK("🔒 Lock", "SYS_POWER_LOCK"),
    SLEEP("🌙 Sleep", "SYS_POWER_SLEEP"),
    RESTART("🔄 Restart", "SYS_POWER_RESTART"),
    SHUTDOWN("⏻ Shut down", "SYS_POWER_SHUTDOWN"),
}

@Composable
fun PowerControls(vm: ControllerViewModel) {
    var asking by remember { mutableStateOf<PowerChoice?>(null) }
    ButtonGrid {
        GridRow { PowerChoice.entries.forEach { choice -> Tile(choice.label) { asking = choice } } }
        GridRow { Tile("Cancel a pending shutdown / restart") { vm.tap("SYS_POWER_CANCEL") } }
    }
    asking?.let { choice ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text("${choice.label} the PC?") },
            text = { Text("Restart and shut down start after 30 seconds. Save your work first.") },
            confirmButton = { TextButton(onClick = { vm.tap(choice.action); asking = null }) { Text("Yes") } },
            dismissButton = { TextButton(onClick = { asking = null }) { Text("No") } },
        )
    }
}

/**
 * Type with the phone's own keyboard (Bangla, emoji, voice typing) and send it to the PC. Sent as a
 * whole, because half-composed letters from the phone keyboard would arrive garbled.
 */
@Composable
fun TextSender(vm: ControllerViewModel) {
    var text by rememberSaveable { mutableStateOf("") }
    val connection by vm.connection.collectAsState()
    val connected = connection.phase == ConnectionPhase.CONNECTED

    fun send(suffix: String) {
        vm.sendText(text + suffix)
        text = ""
    }

    // Kept at the top: the phone keyboard covers the lower half.
    Column(modifier = SCREEN, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(MAX_TEXT) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("এখানে লিখুন, তারপর Send চাপুন") },
            maxLines = 2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { send("") }, enabled = connected && text.isNotEmpty()) { Text("Send") }
            Button(onClick = { send("\n") }, enabled = connected && text.isNotEmpty()) { Text("Send + Enter") }
            Button(onClick = { vm.tap("KEY_BACKSPACE") }) { Text("⌫") }
            Button(onClick = { vm.tap("KEY_ENTER") }) { Text("Enter") }
        }
        if (!connected) Text("Not connected to the PC")
    }
}

private const val MAX_TEXT = 1000
