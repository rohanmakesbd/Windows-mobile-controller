package com.universalgamepad.app.ui.common

import android.content.Context
import android.net.wifi.WifiManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/**
 * Stops Wi-Fi power saving from holding packets back while this is on screen,
 * which shows up on the PC as a mouse that stops and jumps.
 */
@Composable
fun KeepWifiResponsive() {
    val context = LocalContext.current.applicationContext
    DisposableEffect(context) {
        val wifi = context.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wifi?.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "gamepad:input")
        lock?.acquire()
        onDispose { if (lock?.isHeld == true) lock.release() }
    }
}
