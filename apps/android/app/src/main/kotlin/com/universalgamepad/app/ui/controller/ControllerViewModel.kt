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

    val latency = client.latency
    val pcSound = client.pcSound
    fun setPcSound(on: Boolean) = client.setPcSound(on)
    fun sendMic(pcm: String) = client.sendMic(pcm)
    fun sendCameraFrame(jpeg: String) = client.sendPhoneScreen(jpeg)
    fun stopCamera() = client.stopPhoneScreen()
    fun onCameraDenied(action: (() -> Unit)?) {
        client.onPhoneScreenDenied = action
    }

    fun tiltChoicesFor(profileId: String) = layoutRepository.tiltChoicesFor(profileId)

    private var lastGame: String? = null

    init {
        viewModelScope.launch {
            client.status.collect { status ->
                // When the game on the PC changes, bring back the controller picked for it.
                val game = status?.activeProfile
                if (game != null && game != lastGame) {
                    if (lastGame != null) layoutRepository.restorePreset(game)
                    lastGame = game
                }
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
    fun sendPointer(x: Float, y: Float) = client.sendPointer(x, y)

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
