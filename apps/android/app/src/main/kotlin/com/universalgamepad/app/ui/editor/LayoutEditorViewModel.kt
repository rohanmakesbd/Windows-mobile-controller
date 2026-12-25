package com.universalgamepad.app.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.universalgamepad.app.UniversalGamepadApp
import com.universalgamepad.app.data.LayoutRepository
import com.universalgamepad.app.data.StartingLayout
import com.universalgamepad.app.layout.Control
import com.universalgamepad.app.layout.Layout
import com.universalgamepad.app.layout.MACRO_ACTION
import com.universalgamepad.app.layout.MacroStep
import com.universalgamepad.app.layout.newButton
import com.universalgamepad.app.layout.PressMode
import com.universalgamepad.app.layout.fpsControls
import com.universalgamepad.app.layout.layoutFromJson
import com.universalgamepad.app.layout.moved
import com.universalgamepad.app.layout.resized
import com.universalgamepad.app.layout.updated
import com.universalgamepad.app.net.ActionSummary
import com.universalgamepad.app.net.GamepadClient
import com.universalgamepad.app.util.UndoRedoStack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Every edit can be undone via [UndoRedoStack]. A whole drag is one undo step,
 * and is written to disk once, when the finger lifts.
 */
class LayoutEditorViewModel(
    private val repository: LayoutRepository,
    client: GamepadClient,
    private val pendingImport: MutableStateFlow<String?>,
) : ViewModel() {

    private val gameProfileId: String = client.status.value?.activeProfile ?: "default"
    private val profileId: String = repository.layoutProfileId(gameProfileId)

    /** The current game's own actions, offered in the "Add" list. */
    val gameActions: List<ActionSummary> =
        client.status.value?.profiles?.find { it.profileId == gameProfileId }?.actions.orEmpty()

    private val _layout = MutableStateFlow(repository.defaultLayoutFor(profileId, gameActions))
    val layout: StateFlow<Layout> = _layout

    private val _selectedControlId = MutableStateFlow<String?>(null)
    val selectedControlId: StateFlow<String?> = _selectedControlId

    private val history = UndoRedoStack<Layout>()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    init {
        // A layout .json shared into the app (see MainActivity).
        viewModelScope.launch {
            pendingImport.collect { json ->
                if (json != null) {
                    importFrom(json)
                    pendingImport.value = null
                }
            }
        }
    }

    fun messageShown() {
        _message.value = null
    }

    fun select(id: String?) {
        _selectedControlId.value = id
    }

    private fun show(updated: Layout) {
        _layout.value = updated
        if (updated.controls.none { it.id == _selectedControlId.value }) _selectedControlId.value = null
        _canUndo.value = history.canUndo
        _canRedo.value = history.canRedo
    }

    private fun commit(updated: Layout) {
        if (updated == _layout.value) return
        history.push(_layout.value)
        repository.save(updated)
        show(updated)
    }

    fun undo() {
        val previous = history.undo(_layout.value) ?: return
        repository.save(previous)
        show(previous)
    }

    fun redo() {
        val next = history.redo(_layout.value) ?: return
        repository.save(next)
        show(next)
    }

    private var beforeDrag: Layout? = null

    fun startDrag(id: String) {
        beforeDrag = _layout.value
        select(id)
    }

    fun dragBy(id: String, dx: Float, dy: Float, maxX: Float, maxY: Float) {
        _layout.value = _layout.value.moved(id, dx, dy, maxX, maxY)
    }

    fun endDrag() {
        val before = beforeDrag ?: return
        beforeDrag = null
        if (before == _layout.value) return
        history.push(before)
        repository.save(_layout.value)
        show(_layout.value)
    }

    fun add(control: Control) {
        commit(_layout.value.copy(controls = _layout.value.controls + control))
        select(control.id)
    }

    fun delete(id: String) = commit(_layout.value.copy(controls = _layout.value.controls.filterNot { it.id == id }))

    fun duplicate(id: String) {
        val found = _layout.value.controls.find { it.id == id } ?: return
        add(found.duplicated())
    }

    fun setMacro(id: String, label: String, steps: List<MacroStep>) = commit(
        _layout.value.updated(id) {
            if (it is Control.ButtonControl) it.copy(steps = steps, style = it.style.copy(label = label)) else it
        }
    )

    fun addMacro(label: String, steps: List<MacroStep>, x: Float, y: Float) {
        val button = newButton(MACRO_ACTION, x, y)
        add(button.copy(steps = steps, style = button.style.copy(label = label)))
    }

    fun resize(id: String, stepDp: Float) = commit(_layout.value.resized(id, stepDp))

    fun rename(id: String, label: String) =
        commit(_layout.value.updated(id) { it.withStyle(it.style.copy(label = label)) })

    fun setIcon(id: String, icon: String) =
        commit(_layout.value.updated(id) { it.withStyle(it.style.copy(icon = icon)) })

    /** Change what a button presses. */
    fun assign(id: String, action: String, label: String) = commit(
        _layout.value.updated(id) {
            if (it is Control.ButtonControl) it.copy(action = action, style = it.style.copy(label = label, icon = "")) else it
        }
    )

    fun toggleHoldMode(id: String) = commit(
        _layout.value.updated(id) {
            if (it is Control.ButtonControl) {
                it.copy(mode = if (it.mode == PressMode.TOGGLE) PressMode.HOLD else PressMode.TOGGLE)
            } else {
                it
            }
        }
    )

    fun toggleTurbo(id: String) = commit(
        _layout.value.updated(id) {
            if (it is Control.ButtonControl) {
                it.copy(mode = if (it.mode == PressMode.REPEAT) PressMode.HOLD else PressMode.REPEAT)
            } else {
                it
            }
        }
    )

    fun toggleDragLook(id: String) = commit(
        _layout.value.updated(id) {
            if (it is Control.ButtonControl) it.copy(dragLook = !it.aimsWhileHeld) else it
        }
    )

    fun setCamera(enabled: Boolean, sensitivity: Float) =
        commit(_layout.value.copy(swipeLook = enabled, lookSensitivity = sensitivity))

    /** Replace everything with the shooter set-up (Undo brings the old one back). */
    fun useFpsSet(widthPx: Float, heightPx: Float, density: Float) =
        commit(_layout.value.copy(controls = fpsControls(widthPx, heightPx, density), swipeLook = true))

    /** Throw this layout away and build the automatic one again. */
    fun reset() {
        val current = _layout.value
        // The user's own controller keeps its name and goes back to the full gamepad.
        if (profileId.startsWith("my_")) {
            commit(current.copy(controls = repository.startingControls(StartingLayout.GAMEPAD)))
            return
        }
        repository.delete(current)
        history.push(current)
        val fresh = repository.defaultLayoutFor(profileId, gameActions).copy(id = current.id)
        repository.save(fresh)
        show(fresh)
    }

    fun exportFile(): File = repository.exportFile(_layout.value)

    fun importFrom(json: String) {
        val imported = layoutFromJson(json)
        if (imported == null) {
            _message.value = "Couldn't read that layout"
            return
        }
        // Replace the layout being edited, so the controller screen picks it up.
        val name = if (profileId.startsWith("my_")) _layout.value.name else imported.name
        // An imported layout is the user's choice, so catalog fixes must not replace it.
        commit(imported.copy(id = _layout.value.id, profileId = profileId, name = name, catalogStamp = null))
        _message.value = "Layout imported"
    }

    companion object {
        fun factory(app: UniversalGamepadApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                LayoutEditorViewModel(app.layoutRepository, app.gamepadClient, app.pendingLayoutImport) as T
        }
    }
}
