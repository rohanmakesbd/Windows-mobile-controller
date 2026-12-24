package com.universalgamepad.app.ui.games

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.universalgamepad.app.UniversalGamepadApp
import com.universalgamepad.app.data.LayoutRepository
import com.universalgamepad.app.data.StartingLayout
import com.universalgamepad.app.layout.Layout
import com.universalgamepad.app.net.GamepadClient
import com.universalgamepad.app.net.ProfileSummary
import com.universalgamepad.app.net.ServerMsg
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class GamesViewModel(
    private val client: GamepadClient,
    private val layouts: LayoutRepository,
) : ViewModel() {

    val status: StateFlow<ServerMsg.Status?> = client.status

    private val _custom = MutableStateFlow(layouts.customControllers())
    val custom: StateFlow<List<Layout>> = _custom

    init {
        client.requestStatus()
    }

    fun refresh() = client.requestStatus()

    fun selectProfile(profile: ProfileSummary) {
        layouts.restorePreset(profile.profileId)
        client.selectProfile(profile.profileId)
    }

    /** Null goes back to the game's own layout. */
    fun choosePreset(id: String?) {
        layouts.presetId = id
        if (id != null) status.value?.activeProfile?.let { layouts.rememberPreset(it, id) }
    }

    /** Back to the game's own buttons for the game that is on now. */
    fun forgetPreset() {
        layouts.presetId = null
        status.value?.activeProfile?.let { layouts.rememberPreset(it, null) }
    }

    fun reloadCustom() {
        _custom.value = layouts.customControllers()
    }

    /** Makes a controller and selects it, ready for the editor. */
    fun create(name: String, start: StartingLayout) {
        layouts.presetId = layouts.createCustom(name, start).profileId
        reloadCustom()
    }

    /** Selects a controller for editing only, without tying it to the current game. */
    fun edit(layout: Layout) {
        layouts.presetId = layout.profileId
    }

    fun rename(layout: Layout, name: String) {
        layouts.renameCustom(layout, name)
        reloadCustom()
    }

    fun delete(layout: Layout) {
        layouts.deleteCustom(layout)
        reloadCustom()
    }

    companion object {
        fun factory(app: UniversalGamepadApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                GamesViewModel(app.gamepadClient, app.layoutRepository) as T
        }
    }
}
