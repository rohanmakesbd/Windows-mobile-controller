package com.universalgamepad.app.ui.editor

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.universalgamepad.app.layout.Control
import com.universalgamepad.app.layout.MACRO_ACTION
import com.universalgamepad.app.layout.PressMode
import com.universalgamepad.app.ui.common.ControlFace
import kotlin.math.roundToInt

private const val SIZE_STEP_DP = 12f

private enum class Popup { NONE, ADD, ADD_MACRO, EDIT_MACRO, CHANGE_KEY, RENAME, IMPORT, CAMERA, ICON }

/** Looks like the controller itself: what you place here is where it shows up in the game. */
@Composable
fun LayoutEditorScreen(viewModel: LayoutEditorViewModel, onDone: () -> Unit) {
    val layout by viewModel.layout.collectAsState()
    val selectedId by viewModel.selectedControlId.collectAsState()
    val canUndo by viewModel.canUndo.collectAsState()
    val canRedo by viewModel.canRedo.collectAsState()
    val message by viewModel.message.collectAsState()
    val context = LocalContext.current
    val density = LocalDensity.current
    var popup by remember { mutableStateOf(Popup.NONE) }
    var canvas by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.messageShown()
        }
    }

    val selected = layout.controls.find { it.id == selectedId }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { canvas = it }
            .pointerInput(Unit) { detectTapGestures { viewModel.select(null) } },
    ) {
        if (layout.controls.isEmpty()) {
            Text("Tap \"+ Add\" to put a button here", color = Color.White, modifier = Modifier.align(Alignment.Center))
        }
        layout.controls.forEach { control ->
            key(control.id) {
                val isSelected = control.id == selectedId
                Box(
                    modifier = Modifier
                        .offset { IntOffset(control.style.x.roundToInt(), control.style.y.roundToInt()) }
                        .size(control.style.width.dp, control.style.height.dp)
                        .border(if (isSelected) 3.dp else 1.dp, if (isSelected) Color.Yellow else Color.Gray)
                        .background(Color.White.copy(alpha = if (isSelected) 0.3f else 0.15f))
                        .pointerInput(control.id) { detectTapGestures { viewModel.select(control.id) } }
                        .pointerInput(control.id, control.style.width, control.style.height, canvas) {
                            val width = with(density) { control.style.width.dp.toPx() }
                            val height = with(density) { control.style.height.dp.toPx() }
                            detectDragGestures(
                                onDragStart = { viewModel.startDrag(control.id) },
                                onDragEnd = { viewModel.endDrag() },
                                onDragCancel = { viewModel.endDrag() },
                            ) { change, drag ->
                                change.consume()
                                viewModel.dragBy(
                                    control.id, drag.x, drag.y,
                                    maxX = canvas.width - width,
                                    maxY = canvas.height - height,
                                )
                            }
                        },
                ) {
                    ControlFace(control.style, modifier = Modifier.align(Alignment.Center))
                }
            }
        }

        Row(
            modifier = Modifier.align(Alignment.TopCenter).padding(8.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = { popup = Popup.ADD }) { Text("+ Add") }
            Button(onClick = { popup = Popup.ADD_MACRO }) { Text("+ Macro") }
            Button(onClick = {
                viewModel.useFpsSet(canvas.width.toFloat(), canvas.height.toFloat(), density.density)
            }) { Text("FPS set") }
            Button(onClick = { popup = Popup.CAMERA }) { Text("Camera") }
            Button(onClick = viewModel::undo, enabled = canUndo) { Text("Undo") }
            Button(onClick = viewModel::redo, enabled = canRedo) { Text("Redo") }
            Button(onClick = viewModel::reset) { Text("Reset") }
            Button(onClick = {
                val uri = FileProvider.getUriForFile(
                    context, "com.universalgamepad.app.fileprovider", viewModel.exportFile()
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share layout"))
            }) { Text("Export") }
            Button(onClick = { popup = Popup.IMPORT }) { Text("Import") }
            Button(onClick = onDone) { Text("✓ Done") }
        }

        if (selected != null) {
            // Sit on the other side of the screen from the control being edited.
            val onLeftHalf = selected.style.x < canvas.width / 2f
            Surface(
                modifier = Modifier
                    .align(if (onLeftHalf) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(top = 56.dp)
                    .width(180.dp),
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.resize(selected.id, -SIZE_STEP_DP) }) { Text("−") }
                        Button(onClick = { viewModel.resize(selected.id, SIZE_STEP_DP) }) { Text("+") }
                    }
                    if (selected is Control.ButtonControl && selected.action == MACRO_ACTION) {
                        PanelButton("Edit macro") { popup = Popup.EDIT_MACRO }
                    } else if (selected is Control.ButtonControl) {
                        PanelButton("Change key") { popup = Popup.CHANGE_KEY }
                        PanelButton(if (selected.aimsWhileHeld) "Drag aim: On" else "Drag aim: Off") {
                            viewModel.toggleDragLook(selected.id)
                        }
                        PanelButton(if (selected.mode == PressMode.TOGGLE) "Mode: Toggle" else "Mode: Hold") {
                            viewModel.toggleHoldMode(selected.id)
                        }
                        PanelButton(if (selected.mode == PressMode.REPEAT) "Turbo: On" else "Turbo: Off") {
                            viewModel.toggleTurbo(selected.id)
                        }
                    }
                    if (selected is Control.ButtonControl || selected is Control.TriggerControl) {
                        PanelButton("Change icon") { popup = Popup.ICON }
                    }
                    PanelButton("Rename") { popup = Popup.RENAME }
                    PanelButton("Copy") { viewModel.duplicate(selected.id) }
                    PanelButton("Delete") { viewModel.delete(selected.id) }
                }
            }
        }
    }

    when (popup) {
        Popup.NONE -> {}
        Popup.ADD -> ControlPicker(
            gameActions = viewModel.gameActions,
            buttonsOnly = false,
            x = canvas.width * 0.4f,
            y = canvas.height * 0.35f,
            onPick = { viewModel.add(it); popup = Popup.NONE },
            onClose = { popup = Popup.NONE },
        )
        Popup.ADD_MACRO -> MacroDialog(
            initialName = "",
            initialSteps = emptyList(),
            onDone = { name, steps ->
                viewModel.addMacro(name, steps, canvas.width * 0.4f, canvas.height * 0.35f)
                popup = Popup.NONE
            },
            onClose = { popup = Popup.NONE },
        )
        Popup.EDIT_MACRO -> (selected as? Control.ButtonControl)?.let { button ->
            MacroDialog(
                initialName = button.style.label,
                initialSteps = button.steps,
                onDone = { name, steps ->
                    viewModel.setMacro(button.id, name, steps)
                    popup = Popup.NONE
                },
                onClose = { popup = Popup.NONE },
            )
        } ?: Unit
        Popup.CHANGE_KEY -> ControlPicker(
            gameActions = viewModel.gameActions,
            buttonsOnly = true,
            x = 0f,
            y = 0f,
            onPick = { picked ->
                if (picked is Control.ButtonControl && selected != null) {
                    viewModel.assign(selected.id, picked.action, picked.style.label)
                }
                popup = Popup.NONE
            },
            onClose = { popup = Popup.NONE },
        )
        Popup.ICON -> IconPicker(
            current = selected?.style?.icon.orEmpty(),
            onPick = { icon -> selected?.let { viewModel.setIcon(it.id, icon) }; popup = Popup.NONE },
            onClose = { popup = Popup.NONE },
        )
        Popup.RENAME -> TextPopup(
            title = "Button name",
            initial = selected?.style?.label.orEmpty(),
            onConfirm = { text -> selected?.let { viewModel.rename(it.id, text) }; popup = Popup.NONE },
            onClose = { popup = Popup.NONE },
        )
        Popup.CAMERA -> CameraPopup(
            enabled = layout.swipeLook,
            sensitivity = layout.lookSensitivity,
            onConfirm = { enabled, value -> viewModel.setCamera(enabled, value); popup = Popup.NONE },
            onClose = { popup = Popup.NONE },
        )
        Popup.IMPORT -> TextPopup(
            title = "Paste layout JSON",
            initial = "",
            onConfirm = { viewModel.importFrom(it); popup = Popup.NONE },
            onClose = { popup = Popup.NONE },
        )
    }
}

@Composable
private fun PanelButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label) }
}

@Composable
private fun CameraPopup(
    enabled: Boolean,
    sensitivity: Float,
    onConfirm: (Boolean, Float) -> Unit,
    onClose: () -> Unit,
) {
    var on by remember { mutableStateOf(enabled) }
    var value by remember { mutableStateOf(sensitivity) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Camera") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Swipe to look around", modifier = Modifier.weight(1f))
                    Switch(checked = on, onCheckedChange = { on = it })
                }
                Text("Speed: ${(value * 100).roundToInt()}%")
                Slider(value = value, onValueChange = { value = it }, valueRange = 0.3f..3f)
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(on, value) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
private fun TextPopup(title: String, initial: String, onConfirm: (String) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, maxLines = 3) },
        confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
