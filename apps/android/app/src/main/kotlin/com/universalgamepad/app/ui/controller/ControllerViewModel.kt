package com.universalgamepad.app.ui.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.universalgamepad.app.UniversalGamepadApp
import com.universalgamepad.app.data.LayoutRepository
import com.universalgamepad.app.layout.Layout
import com.universalgamepad.app.net.GamepadClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class ControllerViewModel(
    private val client: GamepadClient,
    private val layoutRepository: LayoutRepository,
) : ViewModel() {

    private val _layout = MutableStateFlow<Layout?>(null)
    val layout: StateFlow<Layout?> = _layout

    init {
        viewModelScope.launch {
            client.status.collect { status ->
                val profileId = status?.activeProfile
                if (profileId != null && _layout.value?.profileId != profileId) {
                    _layout.value = layoutRepository.defaultLayoutFor(profileId, actionsOf(profileId))
                }
            }
        }
    }

    fun reloadLayout() {
        val profileId = _layout.value?.profileId ?: return
        _layout.value = layoutRepository.defaultLayoutFor(profileId, actionsOf(profileId))
    }

    private fun actionsOf(profileId: String) =
        client.status.value?.profiles?.find { it.profileId == profileId }?.actions.orEmpty()

    fun moveControl(id: String, dx: Float, dy: Float, maxX: Float, maxY: Float) {
        val current = _layout.value ?: return
        _layout.value = current.copy(controls = current.controls.map {
            if (it.id != id) it else it.withStyle(
                it.style.copy(
                    x = (it.style.x + dx).coerceIn(0f, maxX.coerceAtLeast(0f)),
                    y = (it.style.y + dy).coerceIn(0f, maxY.coerceAtLeast(0f)),
                )
            )
        })
    }

    fun saveLayout() {
        _layout.value?.let { layoutRepository.save(it) }
    }

    fun releaseAll() = client.releaseAllAndKeepConnection()
    fun onMouseMove(dx: Float, dy: Float) = client.sendMotion("SYS_MOUSE", dx, dy)

    fun onButton(action: String, pressed: Boolean) = client.sendButton(action, pressed)
    fun onStick(action: String, x: Float, y: Float) = client.sendAxis(action, x, y)
    fun onTrigger(action: String, value: Float) = client.sendTrigger(action, value)

    companion object {
        fun factory(app: UniversalGamepadApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ControllerViewModel(app.gamepadClient, app.layoutRepository) as T
        }
    }
}
