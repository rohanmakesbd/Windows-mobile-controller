package com.universalgamepad.app.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.universalgamepad.app.UniversalGamepadApp
import com.universalgamepad.app.data.LayoutRepository
import com.universalgamepad.app.layout.Control
import com.universalgamepad.app.layout.Layout
import com.universalgamepad.app.layout.newButton
import com.universalgamepad.app.layout.newDpad
import com.universalgamepad.app.layout.newStick
import com.universalgamepad.app.layout.newTrigger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Undo/redo is not implemented yet (see docs/STATUS.md — marked Prototype,
 * not Complete). Every edit here saves immediately, so at worst the user
 * loses the single most recent change rather than the whole layout.
 */
class LayoutEditorViewModel(
    private val repository: LayoutRepository,
    status: com.universalgamepad.app.net.GamepadClient,
) : ViewModel() {

    private val activeProfileId: String = status.status.value?.activeProfile ?: "default"

    private val _layout = MutableStateFlow(repository.defaultLayoutFor(activeProfileId))
    val layout: StateFlow<Layout> = _layout

    private val _selectedControlId = MutableStateFlow<String?>(null)
    val selectedControlId: StateFlow<String?> = _selectedControlId

    fun select(id: String?) {
        _selectedControlId.value = id
    }

    private fun mutate(transform: (Layout) -> Layout) {
        val updated = transform(_layout.value)
        _layout.value = updated
        repository.save(updated)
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
        _layout.value = imported
        return true
    }

    companion object {
        fun factory(app: UniversalGamepadApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                LayoutEditorViewModel(app.layoutRepository, app.gamepadClient) as T
        }
    }
}
