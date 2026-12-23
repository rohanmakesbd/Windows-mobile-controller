package com.universalgamepad.app.ui.controller

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val FRAME_GAP_MS = 150L
private const val FRAME_TIMEOUT_MS = 2_000L

/** Shows the PC's main screen, a few pictures a second. View only. */
@Composable
fun PcScreen(vm: ControllerViewModel) {
    val frame by vm.screen.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // Asks for the next picture only after the last one arrived, so a slow Wi-Fi never piles up.
    // Stops while the app is in the background.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val last = vm.screen.value
                vm.requestScreen()
                withTimeoutOrNull(FRAME_TIMEOUT_MS) { vm.screen.first { it != last } }
                delay(FRAME_GAP_MS)
            }
        }
    }
    DisposableEffect(Unit) { onDispose { vm.clearScreen() } }

    val picture by produceState<ImageBitmap?>(null, frame) {
        val jpeg = frame?.jpeg ?: return@produceState
        value = withContext(Dispatchers.Default) {
            runCatching {
                val bytes = Base64.decode(jpeg, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        } ?: value
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val image = picture
        if (image == null) {
            Text("Waiting for the PC screen… (update the PC app if nothing appears)", color = Color.White)
        } else {
            Image(image, contentDescription = "PC screen", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}
