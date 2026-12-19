package com.universalgamepad.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File

/**
 * Android never installs an APK silently — the user always sees and confirms
 * the system installer's own screen. This class only gets the file to that
 * screen; it never tries to bypass the confirmation.
 */
object InstallHelper {

    /** True if the app is already allowed to request installs (API 26+ always asks per-app). */
    fun canRequestInstalls(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true // pre-O: governed by the global "Unknown sources" setting, not per-app
        }

    /** Sends the user to the system settings screen where they grant this permission. */
    fun requestInstallPermission(context: Context): Intent =
        Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
        }

    /** Builds the intent that opens the system installer's confirmation screen for [apkFile]. */
    fun installIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(context, "com.universalgamepad.app.fileprovider", apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
