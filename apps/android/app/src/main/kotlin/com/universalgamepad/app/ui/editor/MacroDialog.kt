package com.universalgamepad.app.ui.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.universalgamepad.app.layout.KEYBOARD_ROWS
import com.universalgamepad.app.layout.MAX_MACRO_STEPS
import com.universalgamepad.app.layout.MacroStep
import com.universalgamepad.app.layout.describe

private val MODIFIERS = listOf("Ctrl" to "KEY_LCTRL", "Shift" to "KEY_LSHIFT", "Alt" to "KEY_LALT")

private val KEYS: List<Pair<String, String>> =
    listOf("Left click" to "SYS_CLICK_LEFT", "Right click" to "SYS_CLICK_RIGHT") +
        KEYBOARD_ROWS.flatten()
            .filter { key -> MODIFIERS.none { it.second == key.action } }
            .map { it.label to it.action }

/** Builds a macro one step at a time. */
@Composable
fun MacroDialog(
    initialName: String,
    initialSteps: List<MacroStep>,
    onDone: (String, List<MacroStep>) -> Unit,
    onClose: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var steps by remember { mutableStateOf(initialSteps) }
    var held by remember { mutableStateOf(emptySet<String>()) }
    var text by remember { mutableStateOf("") }
    val room = steps.size < MAX_MACRO_STEPS

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Macro") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(20) },
                    label = { Text("Button name") },
                    singleLine = true,
                )
                steps.forEachIndexed { i, step -> Text("${i + 1}. ${describe(step)}") }
                if (steps.isNotEmpty()) TextButton(onClick = { steps = steps.dropLast(1) }) { Text("Remove last step") }

                Text("Add a key (tick to hold Ctrl, Shift or Alt with it)")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MODIFIERS.forEach { (label, action) ->
                        Checkbox(
                            checked = action in held,
                            onCheckedChange = { held = if (it) held + action else held - action },
                        )
                        Text(label)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    KEYS.forEach { (label, action) ->
                        OutlinedButton(
                            enabled = room,
                            onClick = {
                                steps = steps + MacroStep(keys = MODIFIERS.map { it.second }.filter { it in held } + action)
                                held = emptySet()
                            },
                        ) { Text(label) }
                    }
                }

                Text("Add a pause")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(200L, 500L, 1_000L).forEach { ms ->
                        OutlinedButton(enabled = room, onClick = { steps = steps + MacroStep(waitMs = ms) }) {
                            Text("${ms / 1000.0} s")
                        }
                    }
                }

                OutlinedTextField(value = text, onValueChange = { text = it.take(200) }, label = { Text("Text to type") })
                TextButton(
                    enabled = room && text.isNotEmpty(),
                    onClick = {
                        steps = steps + MacroStep(text = text)
                        text = ""
                    },
                ) { Text("Add this text") }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && steps.isNotEmpty(),
                onClick = { onDone(name.trim(), steps) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
