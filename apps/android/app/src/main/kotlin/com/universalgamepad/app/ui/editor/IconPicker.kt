package com.universalgamepad.app.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.universalgamepad.app.layout.buttonIcons
import com.universalgamepad.app.ui.common.IconDrawing

/** Choose what a button looks like. What it presses on the PC stays the same. */
@Composable
fun IconPicker(current: String, onPick: (String) -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Button icon") },
        text = {
            LazyVerticalGrid(columns = GridCells.Adaptive(80.dp), modifier = Modifier.height(240.dp)) {
                items(buttonIcons, key = { it.id }) { icon ->
                    val color = if (icon.id == current) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                    Column(
                        modifier = Modifier.clickable { onPick(icon.id) }.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        IconDrawing(icon.path, color, Modifier.size(48.dp))
                        Text(icon.name, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick("") }) { Text("Use text") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
