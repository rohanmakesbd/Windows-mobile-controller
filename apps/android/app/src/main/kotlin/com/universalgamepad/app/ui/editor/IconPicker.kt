package com.universalgamepad.app.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.universalgamepad.app.ui.common.BUTTON_ICONS
import com.universalgamepad.app.ui.common.ButtonIcon
import com.universalgamepad.app.ui.common.toImageVector

/** Changes only how a button looks, never what it presses. Null means plain text. */
@Composable
fun IconPicker(onPick: (String?) -> Unit, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize().padding(12.dp), shape = MaterialTheme.shapes.large) {
            Column(modifier = Modifier.padding(12.dp)) {
                TextButton(onClick = onClose) { Text("✕ Close") }
                TextButton(onClick = { onPick(null) }) { Text("Show text (default)") }
                LazyVerticalGrid(columns = GridCells.Adaptive(88.dp)) {
                    items(BUTTON_ICONS, key = { it.id }) { IconChoice(it) { onPick(it.id) } }
                }
            }
        }
    }
}

@Composable
private fun IconChoice(icon: ButtonIcon, onClick: () -> Unit) {
    val image = remember(icon.id) { icon.toImageVector() }
    Column(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(image, contentDescription = null, modifier = Modifier.size(40.dp))
        Text(icon.name, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}
