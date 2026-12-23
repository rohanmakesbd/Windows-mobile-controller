package com.universalgamepad.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import com.universalgamepad.app.ui.settings.darkThemeFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.universalgamepad.app.navigation.AppNavHost

/** Dark theme on true black, so menus match the controller screen (no purple tint). */
internal val BlackColors = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF06264A),
    primaryContainer = Color(0xFF1F3A5F),
    onPrimaryContainer = Color(0xFFD6E3FF),
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF22252B),
    surfaceContainer = Color(0xFF15171B),
    surfaceContainerHigh = Color(0xFF1C1F24),
    surfaceContainerHighest = Color(0xFF22252B),
    surfaceTint = Color(0xFF8AB4F8),
)

class MainActivity : ComponentActivity(), DefaultLifecycleObserver {

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                app().gamepadClient.releaseAllAndKeepConnection()
            }
        }
    }

    private fun app(): UniversalGamepadApp = application as UniversalGamepadApp

    override fun onCreate(savedInstanceState: Bundle?) {
        // Both ComponentActivity and DefaultLifecycleObserver declare an
        // `onCreate` overload, so an unqualified `super.onCreate(...)` is
        // ambiguous to the compiler even though the parameter types differ.
        super<ComponentActivity>.onCreate(savedInstanceState)
        lifecycle.addObserver(this)
        handleIncomingIntent(intent)
        setContent {
            val dark by remember { applicationContext.darkThemeFlow() }.collectAsState(initial = true)
            SideEffect {
                // Keep the status bar icons readable on either background.
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MaterialTheme(colorScheme = if (dark) BlackColors else lightColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(app = app())
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    /**
     * Handles a layout .json shared into the app (ACTION_SEND, from the
     * Android share sheet) or opened directly (ACTION_VIEW, e.g. "Open
     * with" from a file manager). Reads the file's text and hands it to
     * [UniversalGamepadApp.pendingLayoutImport]; the Layout Editor screen
     * picks it up from there and imports it, same as a pasted-JSON import.
     * Anything that isn't one of these two shapes (a plain app launch, a
     * share of some other mime type Android still routed here) is ignored.
     */
    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        // No explicit `Uri?` type annotation here: with one, Kotlin uses the
        // declared type literally and loses the `?: return` smart-cast to
        // non-null `Uri`, which `openInputStream` below requires.
        val uri = when (intent.action) {
            Intent.ACTION_SEND -> intent.getParcelableExtraCompat(Intent.EXTRA_STREAM)
            Intent.ACTION_VIEW -> intent.data
            else -> null
        } ?: return
        val json = try {
            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        } catch (e: Exception) {
            null
        }
        if (!json.isNullOrBlank()) {
            app().pendingLayoutImport.value = json
        }
    }

    @Suppress("DEPRECATION")
    private fun Intent.getParcelableExtraCompat(name: String): Uri? =
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getParcelableExtra(name, Uri::class.java)
        } else {
            getParcelableExtra(name)
        }

    override fun onStart(owner: LifecycleOwner) {
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onStop(owner: LifecycleOwner) {
        // "the app goes to background" — the spec's trigger for ReleaseAll.
        app().gamepadClient.releaseAllAndKeepConnection()
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (e: IllegalArgumentException) {
            // already unregistered; harmless
        }
    }
}
