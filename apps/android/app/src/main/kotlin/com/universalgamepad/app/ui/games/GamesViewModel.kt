package com.universalgamepad.app.ui.games

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.universalgamepad.app.UniversalGamepadApp
import com.universalgamepad.app.net.GamepadClient
import com.universalgamepad.app.net.ProfileSummary
import com.universalgamepad.app.net.ServerMsg
import kotlinx.coroutines.flow.StateFlow

class GamesViewModel(private val client: GamepadClient) : ViewModel() {

    val status: StateFlow<ServerMsg.Status?> = client.status

    init {
        client.requestStatus()
    }

    fun refresh() = client.requestStatus()

    fun selectProfile(profile: ProfileSummary) {
        client.selectProfile(profile.profileId)
    }

    companion object {
        fun factory(app: UniversalGamepadApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                GamesViewModel(app.gamepadClient) as T
        }
    }
}
