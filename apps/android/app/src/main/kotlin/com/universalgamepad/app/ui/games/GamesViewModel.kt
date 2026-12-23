package com.universalgamepad.app.ui.games

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.universalgamepad.app.UniversalGamepadApp
import com.universalgamepad.app.data.LayoutRepository
import com.universalgamepad.app.net.GamepadClient
import com.universalgamepad.app.net.ProfileSummary
import com.universalgamepad.app.net.ServerMsg
import kotlinx.coroutines.flow.StateFlow

class GamesViewModel(
    private val client: GamepadClient,
    private val layouts: LayoutRepository,
) : ViewModel() {

    val status: StateFlow<ServerMsg.Status?> = client.status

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

    companion object {
        fun factory(app: UniversalGamepadApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                GamesViewModel(app.gamepadClient, app.layoutRepository) as T
        }
    }
}
