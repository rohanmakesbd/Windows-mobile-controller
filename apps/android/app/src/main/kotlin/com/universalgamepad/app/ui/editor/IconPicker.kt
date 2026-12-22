package com.universalgamepad.app.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import com.universalgamepad.app.layout.buttonIcons
import com.universalgamepad.app.ui.common.IconDrawing
import java.util.Locale

/** Choose what a button looks like. What it presses on the PC stays the same. */
@Composable
fun IconPicker(current: String, onPick: (String) -> Unit, onClose: () -> Unit) {
    var search by remember { mutableStateOf("") }
    val filteredIcons = remember(search) {
        val query = search.trim().lowercase(Locale.ROOT)
        if (query.isEmpty()) buttonIcons
        else buttonIcons.filter {
            it.name.lowercase(Locale.ROOT).contains(query) ||
                it.id.lowercase(Locale.ROOT).contains(query)
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Button icon") },
        text = {
            Column {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Search " + buttonIcons.size + " icons") },
                )
                if (filteredIcons.isEmpty()) {
                    Text(
                        "No icons found",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(80.dp),
                        modifier = Modifier.height(280.dp).padding(top = 8.dp),
                    ) {
                        items(filteredIcons, key = { it.id }) { icon ->
                            val color = if (icon.id == current) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(icon.id) }
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                IconDrawing(icon.path, color, Modifier.size(48.dp))
                                Text(
                                    icon.name,
                                    color = color,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick("") }) { Text("Use text") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
