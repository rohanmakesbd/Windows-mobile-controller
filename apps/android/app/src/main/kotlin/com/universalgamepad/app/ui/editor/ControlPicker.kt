package com.universalgamepad.app.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.universalgamepad.app.layout.Control
import com.universalgamepad.app.layout.newButton
import com.universalgamepad.app.layout.newStick
import com.universalgamepad.app.layout.wasdPad
import com.universalgamepad.app.layout.arrowPad
import com.universalgamepad.app.net.ActionSummary
import com.universalgamepad.app.ui.common.Keyboard

/** Everything that can be put on the controller: tap one and it is added. */
@Composable
fun ControlPicker(
    gameActions: List<ActionSummary>,
    buttonsOnly: Boolean,
    x: Float,
    y: Float,
    onPick: (Control) -> Unit,
    onClose: () -> Unit,
) {
    fun button(action: String, label: String): Control {
        val control = newButton(action, x, y)
        return control.copy(style = control.style.copy(width = 64f, height = 64f, label = label))
    }

    fun stick(action: String, label: String): Control {
        val control = newStick(action, x, y)
        return control.copy(style = control.style.copy(width = 150f, height = 150f, label = label))
    }

    val (sticks, buttons) = gameActions.partition { it.controlType == "stick" || it.controlType == "dpad" }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize().padding(12.dp), shape = MaterialTheme.shapes.large) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                TextButton(onClick = onClose) { Text("✕ Close") }
                if (!buttonsOnly) {
                    Section("Joystick and arrows") {
                        Choice("WASD joystick") { onPick(stick("SYS_WASD", "WASD")) }
                        Choice("Arrow joystick") { onPick(stick("SYS_ARROWS", "Arrows")) }
                        Choice("Mouse joystick") { onPick(stick("SYS_MOUSE", "Look")) }
                        Choice("WASD pad") { onPick(wasdPad(x, y)) }
                        Choice("Arrow pad") { onPick(arrowPad(x, y)) }
                        sticks.forEach { a -> Choice(a.displayName) { onPick(stick(a.id, a.displayName)) } }
                    }
                }
                Section("Mouse") {
                    Choice("Left click") { onPick(button("SYS_CLICK_LEFT", "L-click")) }
                    Choice("Right click") { onPick(button("SYS_CLICK_RIGHT", "R-click")) }
                    Choice("Scroll up") { onPick(button("SYS_SCROLL_UP", "Wheel ▲")) }
                    Choice("Scroll down") { onPick(button("SYS_SCROLL_DOWN", "Wheel ▼")) }
                }
                if (buttons.isNotEmpty()) {
                    Section("This game") {
                        buttons.forEach { a -> Choice(a.displayName) { onPick(button(a.id, a.displayName)) } }
                    }
                }
                Text("Keyboard", style = MaterialTheme.typography.titleMedium)
                Keyboard(modifier = Modifier.fillMaxWidth().height(240.dp)) { def, modifier ->
                    Surface(
                        modifier = modifier.clickable { onPick(button(def.action, def.label)) },
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Box(contentAlignment = Alignment.Center) { Text(def.label, maxLines = 1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun Choice(label: String, onClick: () -> Unit) {
    Button(onClick = onClick) { Text(label) }
}
