package com.universalgamepad.app.ui.controller

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

private const val FRAME_GAP_MS = 150L
private const val FRAME_TIMEOUT_MS = 2_000L
private const val MAX_TYPED = 1000

/** Shows the PC's main screen, a few pictures a second, and controls it by touch. */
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

    var size by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var typing by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    // Read at the moment of each touch, so it always matches what is on screen.
    fun view(): ScreenView? {
        val image = picture ?: return null
        if (size.width == 0 || size.height == 0) return null
        return ScreenView(
            size.width.toFloat(), size.height.toFloat(),
            image.width.toFloat(), image.height.toFloat(),
            zoom, pan.x, pan.y,
        )
    }

    fun click(action: String, at: Offset): Boolean {
        val (x, y) = view()?.toPc(at.x, at.y) ?: return false
        vm.sendPointer(x, y)
        vm.tap(action)
        return true
    }

    fun moveTo(at: Offset) {
        val (x, y) = view()?.toPcClamped(at.x, at.y) ?: return
        vm.sendPointer(x, y)
    }

    // The top is left free for the Menu button, so nothing on the PC hides under it.
    Box(modifier = Modifier.fillMaxSize().padding(top = 48.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .onSizeChanged { size = it }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val canClick = vm.screen.value?.control == true
                        val start = down.position
                        val touch = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            firstMove(start, viewConfiguration.touchSlop)
                        } ?: Touch.HOLD

                        when (touch) {
                            Touch.TAP -> if (canClick) click("SYS_CLICK_LEFT", start)
                            Touch.HOLD -> {
                                if (canClick && click("SYS_CLICK_RIGHT", start)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                untilAllUp()
                            }
                            Touch.DRAG -> {
                                if (canClick && view()?.toPc(start.x, start.y) != null) {
                                    moveTo(start)
                                    vm.onButton("SYS_CLICK_LEFT", true)
                                    try {
                                        followFinger(down.id.value) { moveTo(it) }
                                    } finally {
                                        vm.onButton("SYS_CLICK_LEFT", false)
                                    }
                                }
                                untilAllUp()
                            }
                            Touch.TWO -> twoFingers(
                                slop = viewConfiguration.touchSlop,
                                zoomed = { zoom > 1f },
                                onScroll = { if (canClick) vm.onScroll(it.x, it.y) },
                                onPinch = { factor, centre, move ->
                                    view()?.pinched(factor, centre.x, centre.y, move.x, move.y)?.let {
                                        zoom = it.zoom
                                        pan = Offset(it.panX, it.panY)
                                    }
                                },
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val image = picture
            if (image == null) {
                Text("Waiting for the PC screen… (update the PC app if nothing appears)", color = Color.White)
            } else {
                Image(
                    image,
                    contentDescription = "PC screen",
                    modifier = Modifier.fillMaxSize().graphicsLayer(
                        scaleX = zoom, scaleY = zoom, translationX = pan.x, translationY = pan.y,
                    ),
                    contentScale = ContentScale.Fit,
                )
            }
        }

        when {
            frame == null -> {}
            frame?.control != true -> Text(
                "View only: update the PC app to control by touch",
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomCenter).background(Color.Black).padding(4.dp),
            )
            else -> {
                if (typing) TypeBar(vm, Modifier.align(Alignment.TopCenter))
                Button(
                    onClick = { typing = !typing },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                ) { Text(if (typing) "✕" else "⌨️") }
            }
        }
    }
}

/** A small typing line over the picture, using the phone's own keyboard. */
@Composable
private fun TypeBar(vm: ControllerViewModel, modifier: Modifier) {
    var text by rememberSaveable { mutableStateOf("") }

    fun send(suffix: String) {
        if (text.isEmpty() && suffix.isEmpty()) return
        vm.sendText(text + suffix)
        text = ""
    }

    Column(modifier = modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.8f)).padding(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(MAX_TYPED) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("এখানে লিখুন") },
            singleLine = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { send("") }) { Text("Send") }
            Button(onClick = { send("\n") }) { Text("Send + Enter") }
            Button(onClick = { vm.tap("KEY_BACKSPACE") }) { Text("⌫") }
        }
    }
}

/** What a touch on the picture turned out to be. */
private enum class Touch { TAP, HOLD, DRAG, TWO }

private suspend fun AwaitPointerEventScope.pressedFingers(): List<PointerInputChange> {
    val event = awaitPointerEvent()
    val pressed = event.changes.filter { it.pressed }
    event.changes.forEach { it.consume() }
    return pressed
}

private suspend fun AwaitPointerEventScope.firstMove(start: Offset, slop: Float): Touch {
    while (true) {
        val pressed = pressedFingers()
        if (pressed.size > 1) return Touch.TWO
        if (pressed.isEmpty()) return Touch.TAP
        if ((pressed[0].position - start).getDistance() > slop) return Touch.DRAG
    }
}

/** Follows the dragging finger until it lifts or a second one lands. */
private suspend fun AwaitPointerEventScope.followFinger(id: Long, onMove: (Offset) -> Unit) {
    while (true) {
        val pressed = pressedFingers()
        val finger = pressed.singleOrNull()?.takeIf { it.id.value == id } ?: return
        onMove(finger.position)
    }
}

private suspend fun AwaitPointerEventScope.untilAllUp() {
    while (currentEvent.changes.any { it.pressed }) pressedFingers()
}

/** Two fingers pinch to zoom. Dragging both scrolls the PC, or moves the picture while zoomed. */
private suspend fun AwaitPointerEventScope.twoFingers(
    slop: Float,
    zoomed: () -> Boolean,
    onScroll: (Offset) -> Unit,
    onPinch: (factor: Float, centre: Offset, move: Offset) -> Unit,
) {
    var scale = 1f
    var travel = Offset.Zero
    var scrolling: Boolean? = null // unknown until the fingers have moved enough
    while (true) {
        val event = awaitPointerEvent()
        event.changes.forEach { it.consume() }
        val fingers = event.changes.count { it.pressed }
        if (fingers == 0) return
        if (fingers < 2) continue

        val factor = event.calculateZoom()
        val move = event.calculatePan()
        if (scrolling == null) {
            scale *= factor
            travel += move
            val spread = abs(scale - 1f) * event.calculateCentroidSize(useCurrent = false) * 2
            if (spread > slop) {
                scrolling = false
            } else if (travel.getDistance() > slop) {
                scrolling = !zoomed()
            }
        }
        when (scrolling) {
            true -> onScroll(move)
            false -> onPinch(factor, event.calculateCentroid(useCurrent = false), move)
            null -> {}
        }
    }
}
