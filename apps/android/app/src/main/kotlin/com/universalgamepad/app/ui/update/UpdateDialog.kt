package com.universalgamepad.app.ui.update

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import com.universalgamepad.app.update.InstallHelper

@Composable
fun UpdateDialog(viewModel: UpdateViewModel) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    val message = when (val s = state) {
        UpdateUiState.Hidden -> return
        UpdateUiState.Checking -> "Checking for updates…"
        UpdateUiState.UpToDate -> "You have the latest version."
        is UpdateUiState.Available -> "Version ${s.manifest.versionName} is available."
        UpdateUiState.Downloading -> "Downloading the update…"
        is UpdateUiState.ReadyToInstall ->
            "Download finished. Tap Install. If Android asks, allow this app to install updates, " +
                "then come back and tap Install again."
        is UpdateUiState.Failed -> "Update failed: ${s.message}"
    }
    val mandatory = (state as? UpdateUiState.Available)?.mandatory == true

    AlertDialog(
        onDismissRequest = { if (!mandatory) viewModel.dismiss() },
        title = { Text("App update") },
        text = { Text(message) },
        confirmButton = {
            when (val s = state) {
                is UpdateUiState.Available ->
                    TextButton(onClick = { viewModel.download(s.manifest) }) { Text("Update") }
                is UpdateUiState.ReadyToInstall ->
                    TextButton(
                        onClick = {
                            val intent = if (InstallHelper.canRequestInstalls(context)) {
                                InstallHelper.installIntent(context, s.apkFile)
                            } else {
                                InstallHelper.requestInstallPermission(context)
                            }
                            context.startActivity(intent)
                        }
                    ) { Text("Install") }
                else -> {}
            }
        },
        dismissButton = {
            if (!mandatory) {
                TextButton(onClick = viewModel::dismiss) { Text("Close") }
            }
        },
    )
}
