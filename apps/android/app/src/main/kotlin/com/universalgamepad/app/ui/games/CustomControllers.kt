package com.universalgamepad.app.ui.games

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import com.universalgamepad.app.data.StartingLayout

private const val MAX_NAME = 30

/** One of the user's own controllers: tap to play, or change it with the buttons below. */
@Composable
fun CustomControllerCard(
    name: String,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        onClick = onPlay,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp)) {
            Text("🕹️ $name", style = MaterialTheme.typography.titleMedium)
            Row {
                TextButton(onClick = onEdit) { Text("Edit buttons") }
                TextButton(onClick = onRename) { Text("Rename") }
                TextButton(onClick = onDelete) { Text("Delete") }
            }
        }
    }
}

/** Asks for a name, and for a new controller ([askStart]) what it starts with. */
@Composable
fun NameDialog(
    title: String,
    initial: String,
    askStart: Boolean,
    onDismiss: () -> Unit,
    onDone: (String, StartingLayout) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    var start by remember { mutableStateOf(StartingLayout.GAMEPAD) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_NAME) },
                    label = { Text("Name, such as the game's") },
                    singleLine = true,
                )
                if (askStart) {
                    StartingLayout.values().forEach { choice ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = start == choice, onClick = { start = choice })
                            Text(choice.label)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onDone(name.trim(), start) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
