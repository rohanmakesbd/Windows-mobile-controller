package com.universalgamepad.app.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.universalgamepad.app.UniversalGamepadApp
import com.universalgamepad.app.data.LayoutRepository
import com.universalgamepad.app.layout.Control
import com.universalgamepad.app.layout.Layout
import com.universalgamepad.app.layout.newButton
import com.universalgamepad.app.layout.newDpad
import com.universalgamepad.app.layout.newStick
import com.universalgamepad.app.layout.newTrigger
import com.universalgamepad.app.util.UndoRedoStack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Undo/redo for every edit (add/delete/duplicate/move/resize/rename, and
 * an import) is delegated to [UndoRedoStack], a plain non-Android class
 * tested directly in isolation.
 */
class LayoutEditorViewModel(
    private val repository: LayoutRepository,
    status: com.universalgamepad.app.net.GamepadClient,
    private val pendingImport: MutableStateFlow<String?>,
) : ViewModel() {

    private val activeProfileId: String = status.status.value?.activeProfile ?: "default"

    private val _layout = MutableStateFlow(
        repository.defaultLayoutFor(
            activeProfileId,
            status.status.value?.profiles?.find { it.profileId == activeProfileId }?.actions.orEmpty(),
        )
    )
    val layout: StateFlow<Layout> = _layout

    private val _selectedControlId = MutableStateFlow<String?>(null)
    val selectedControlId: StateFlow<String?> = _selectedControlId

    private val history = UndoRedoStack<Layout>()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo

    enum class ImportResult { SUCCESS, FAILURE }

    private val _importResult = MutableStateFlow<ImportResult?>(null)
    val importResult: StateFlow<ImportResult?> = _importResult

    init {
        // Picks up a layout shared into the app via the Android share sheet
        // (ACTION_SEND / ACTION_VIEW on a .json file — see MainActivity),
        // in addition to the existing paste-JSON import box below.
        viewModelScope.launch {
            pendingImport.collect { json ->
                if (json != null) {
                    val ok = importFrom(json)
                    _importResult.value = if (ok) ImportResult.SUCCESS else ImportResult.FAILURE
                    pendingImport.value = null
                }
            }
        }
    }

    fun dismissImportResult() {
        _importResult.value = null
    }

    fun select(id: String?) {
        _selectedControlId.value = id
    }

    private fun applyNewState(updated: Layout) {
        _layout.value = updated
        repository.save(updated)
        if (_selectedControlId.value != null && updated.controls.none { it.id == _selectedControlId.value }) {
            _selectedControlId.value = null
        }
        refreshUndoRedoFlags()
    }

    private fun mutate(transform: (Layout) -> Layout) {
        val before = _layout.value
        val updated = transform(before)
        history.push(before)
        applyNewState(updated)
    }

    private fun refreshUndoRedoFlags() {
        _canUndo.value = history.canUndo
        _canRedo.value = history.canRedo
    }

    fun undo() {
        val previous = history.undo(_layout.value) ?: return
        applyNewState(previous)
    }

    fun redo() {
        val next = history.redo(_layout.value) ?: return
        applyNewState(next)
    }

    fun addButton() = mutate { it.copy(controls = it.controls + newButton("NEW_ACTION", 100f, 100f)) }
    fun addStick() = mutate { it.copy(controls = it.controls + newStick("NEW_STICK", 100f, 300f)) }
    fun addDpad() = mutate { it.copy(controls = it.controls + newDpad("NEW_DPAD", 300f, 300f)) }
    fun addTrigger() = mutate { it.copy(controls = it.controls + newTrigger("NEW_TRIGGER", 500f, 100f)) }

    fun delete(controlId: String) = mutate { l -> l.copy(controls = l.controls.filterNot { it.id == controlId }) }

    fun duplicate(controlId: String) = mutate { l ->
        val found = l.controls.find { it.id == controlId } ?: return@mutate l
        l.copy(controls = l.controls + found.duplicated())
    }

    fun moveTo(controlId: String, x: Float, y: Float) = mutate { l ->
        l.copy(controls = l.controls.map {
            if (it.id == controlId) it.withStyle(it.style.copy(x = x, y = y)) else it
        })
    }

    fun resize(controlId: String, width: Float, height: Float) = mutate { l ->
        l.copy(controls = l.controls.map {
            if (it.id == controlId) it.withStyle(it.style.copy(width = width, height = height)) else it
        })
    }

    fun rename(controlId: String, label: String) = mutate { l ->
        l.copy(controls = l.controls.map {
            if (it.id == controlId) it.withStyle(it.style.copy(label = label)) else it
        })
    }

    fun exportFile(): File = repository.exportFile(_layout.value)

    fun importFrom(json: String): Boolean {
        val imported = repository.importFrom(json) ?: return false
        history.push(_layout.value)
        applyNewState(imported)
        return true
    }

    companion object {
        fun factory(app: UniversalGamepadApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                LayoutEditorViewModel(app.layoutRepository, app.gamepadClient, app.pendingLayoutImport) as T
        }
    }
}
