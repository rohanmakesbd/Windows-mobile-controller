package com.universalgamepad.app

import android.app.Application
import android.provider.Settings
import com.universalgamepad.app.data.LayoutRepository
import com.universalgamepad.app.data.SecretStore
import com.universalgamepad.app.net.GamepadClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers

/**
 * There is deliberately no dependency-injection framework here (no Hilt) —
 * the app is small enough that one Application-scoped holder is simpler and
 * easier for a beginner to follow. [gamepadClient] outlives any single
 * screen, since the TLS connection must survive navigation between screens.
 */
class UniversalGamepadApp : Application() {

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var secretStore: SecretStore
        private set

    lateinit var gamepadClient: GamepadClient
        private set

    lateinit var layoutRepository: LayoutRepository
        private set

    override fun onCreate() {
        super.onCreate()
        secretStore = SecretStore(this)
        layoutRepository = LayoutRepository(this)
        val deviceId = androidDeviceId()
        gamepadClient = GamepadClient(
            scope = appScope,
            secretStore = secretStore,
            deviceId = deviceId,
            deviceName = android.os.Build.MODEL ?: "Android phone",
        )
    }

    /** A stable-per-install identifier. Not a hardware serial, not tied to the user's identity —
     * just enough for the PC side to tell "this phone" apart from "a different phone". */
    private fun androidDeviceId(): String =
        Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown-device"
}
