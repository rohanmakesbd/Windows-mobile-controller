package com.universalgamepad.app.ui.update

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.universalgamepad.app.UniversalGamepadApp
import com.universalgamepad.app.update.DownloadResult
import com.universalgamepad.app.update.UpdateCheckResult
import com.universalgamepad.app.update.UpdateManifest
import com.universalgamepad.app.update.Updater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

sealed class UpdateUiState {
    object Hidden : UpdateUiState()
    object Checking : UpdateUiState()
    object UpToDate : UpdateUiState()
    data class Available(val manifest: UpdateManifest, val mandatory: Boolean) : UpdateUiState()
    object Downloading : UpdateUiState()
    data class ReadyToInstall(val apkFile: File) : UpdateUiState()
    data class Failed(val message: String) : UpdateUiState()
}

class UpdateViewModel(context: Context) : ViewModel() {

    private val updater = Updater(context.applicationContext)

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Hidden)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var busy = false
    private var showCheckResult = false

    init {
        check(userInitiated = false)
    }

    /** A startup check stays silent unless there is an update; a manual one always answers. */
    fun check(userInitiated: Boolean) {
        if (userInitiated) {
            showCheckResult = true
            // Don't throw away an APK that is already downloaded and waiting.
            if (_state.value is UpdateUiState.ReadyToInstall) return
            _state.value = if (busy && _state.value is UpdateUiState.Downloading) {
                UpdateUiState.Downloading
            } else {
                UpdateUiState.Checking
            }
        }
        if (busy) return
        busy = true
        viewModelScope.launch {
            val result = updater.checkForUpdate()
            busy = false
            _state.value = when (result) {
                is UpdateCheckResult.UpdateAvailable ->
                    UpdateUiState.Available(result.manifest, result.mandatory)
                is UpdateCheckResult.UpToDate ->
                    if (showCheckResult) UpdateUiState.UpToDate else UpdateUiState.Hidden
                is UpdateCheckResult.Error ->
                    if (showCheckResult) UpdateUiState.Failed(result.message) else UpdateUiState.Hidden
            }
            showCheckResult = false
        }
    }

    fun download(manifest: UpdateManifest) {
        if (busy) return
        busy = true
        _state.value = UpdateUiState.Downloading
        viewModelScope.launch {
            val result = updater.downloadAndVerify(manifest)
            busy = false
            _state.value = when (result) {
                is DownloadResult.Ready -> UpdateUiState.ReadyToInstall(result.apkFile)
                is DownloadResult.Failed -> UpdateUiState.Failed(result.reason)
            }
        }
    }

    fun dismiss() {
        _state.value = UpdateUiState.Hidden
    }

    companion object {
        fun factory(app: UniversalGamepadApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                UpdateViewModel(app) as T
        }
    }
}
