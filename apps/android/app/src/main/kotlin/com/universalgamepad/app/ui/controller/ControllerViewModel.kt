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

    /** A ready-made controller opens straight on its buttons. */
    val playsPreset: Boolean get() = layoutRepository.presetId != null

    init {
        viewModelScope.launch {
            client.status.collect { status ->
                // No game detected still gets a layout, for keyboard and mouse buttons.
                val profileId = status?.let { layoutRepository.layoutProfileId(it.activeProfile ?: "default") }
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

    val connection = client.state

    fun sendText(text: String) = client.sendText(text)

    val screen = client.screen
    fun requestScreen() = client.requestScreen()
    fun clearScreen() = client.clearScreen()

    /** Press and let go; the PC holds it long enough to register. */
    fun tap(action: String) {
        client.sendButton(action, true)
        client.sendButton(action, false)
    }

    fun releaseAll() = client.releaseAllAndKeepConnection()
    fun onMouseMove(dx: Float, dy: Float) = client.sendMotion("SYS_MOUSE", dx, dy)

    fun onScroll(dx: Float, dy: Float) = client.sendMotion("SYS_SCROLL", dx, dy)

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
