package com.universalgamepad.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.compose.runtime.LaunchedEffect
import android.widget.Toast
import com.universalgamepad.app.layout.Control
import kotlin.math.roundToInt

private const val GRID_SNAP_PX = 16f

@Composable
fun LayoutEditorScreen(viewModel: LayoutEditorViewModel, onDone: () -> Unit) {
    val layout by viewModel.layout.collectAsState()
    val selectedId by viewModel.selectedControlId.collectAsState()
    val canUndo by viewModel.canUndo.collectAsState()
    val canRedo by viewModel.canRedo.collectAsState()
    val importResult by viewModel.importResult.collectAsState()
    var showImport by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    val context = LocalContext.current

    LaunchedEffect(importResult) {
        when (importResult) {
            LayoutEditorViewModel.ImportResult.SUCCESS ->
                Toast.makeText(context, "Layout imported", Toast.LENGTH_SHORT).show()
            LayoutEditorViewModel.ImportResult.FAILURE ->
                Toast.makeText(context, "Couldn't read that layout file", Toast.LENGTH_LONG).show()
            null -> {}
        }
        if (importResult != null) viewModel.dismissImportResult()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Layout editor — ${layout.name}") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.Filled.Close, contentDescription = "Done") }
                },
            )
        },
        bottomBar = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                ) {
                    Button(onClick = { viewModel.addButton() }) { Text("+Button") }
                    Button(onClick = { viewModel.addStick() }) { Text("+Stick") }
                    Button(onClick = { viewModel.addDpad() }) { Text("+D-pad") }
                    Button(onClick = { viewModel.addTrigger() }) { Text("+Trigger") }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                ) {
                    Button(onClick = { viewModel.undo() }, enabled = canUndo) { Text("Undo") }
                    Button(onClick = { viewModel.redo() }, enabled = canRedo) { Text("Redo") }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                ) {
                    Button(onClick = {
                        val file = viewModel.exportFile()
                        val uri = FileProvider.getUriForFile(context, "com.universalgamepad.app.fileprovider", file)
                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(android.content.Intent.createChooser(intent, "Share layout"))
                    }) { Text("Export") }
                    Button(onClick = { showImport = !showImport }) { Text("Import") }
                }
                if (showImport) {
                    Text(
                        "Paste JSON below, or share a layout .json file to this app from " +
                            "a file manager / chat app — it imports the same way.",
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        label = { Text("Paste layout JSON") },
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                    )
                    Button(
                        onClick = { if (viewModel.importFrom(importText)) showImport = false },
                        modifier = Modifier.padding(8.dp),
                    ) { Text("Import") }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFF111418)),
        ) {
            layout.controls.forEach { control ->
                val isSelected = control.id == selectedId
                Box(
                    modifier = Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(control.style.x.roundToInt(), control.style.y.roundToInt()) }
                        .size(control.style.width.dp, control.style.height.dp)
                        .border(if (isSelected) 2.dp else 1.dp, if (isSelected) Color.Yellow else Color.Gray)
                        .background(Color.White.copy(alpha = 0.1f))
                        .pointerInput(control.id) {
                            detectDragGestures(
                                onDragStart = { viewModel.select(control.id) },
                            ) { change, drag ->
                                change.consume()
                                val newX = control.style.x + drag.x
                                val newY = control.style.y + drag.y
                                val snappedX = (newX / GRID_SNAP_PX).roundToInt() * GRID_SNAP_PX
                                val snappedY = (newY / GRID_SNAP_PX).roundToInt() * GRID_SNAP_PX
                                viewModel.moveTo(control.id, snappedX, snappedY)
                            }
                        },
                ) {
                    Text(
                        control.style.label,
                        color = Color.White,
                        modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
                    )
                }
            }

            val selected = layout.controls.find { it.id == selectedId }
            if (selected != null) {
                ControlPropertiesPanel(
                    control = selected,
                    onRename = { viewModel.rename(selected.id, it) },
                    onDelete = { viewModel.delete(selected.id); viewModel.select(null) },
                    onDuplicate = { viewModel.duplicate(selected.id) },
                    onResize = { w, h -> viewModel.resize(selected.id, w, h) },
                    modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter),
                )
            }
        }
    }
}

@Composable
private fun ControlPropertiesPanel(
    control: Control,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onDuplicate: () -> Unit,
    onResize: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var label by remember(control.id) { mutableStateOf(control.style.label) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
    ) {
        OutlinedTextField(
            value = label,
            onValueChange = { label = it; onRename(it) },
            label = { Text("Label / action name") },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(modifier = Modifier.padding(top = 8.dp)) {
            Button(onClick = onDuplicate) { Text("Duplicate") }
            Button(onClick = { onResize(control.style.width + 16f, control.style.height + 16f) }) { Text("Bigger") }
            Button(onClick = { onResize((control.style.width - 16f).coerceAtLeast(32f), (control.style.height - 16f).coerceAtLeast(32f)) }) { Text("Smaller") }
            Button(onClick = onDelete) { Text("Delete") }
        }
    }
}

