package com.universalgamepad.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.universalgamepad.app.navigation.AppNavHost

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
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(app = app())
                }
            }
        }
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
