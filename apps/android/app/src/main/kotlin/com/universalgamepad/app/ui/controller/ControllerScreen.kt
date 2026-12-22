package com.universalgamepad.app.ui.controller

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.universalgamepad.app.layout.Control
import kotlin.math.roundToInt

@Composable
fun ControllerScreen(
    viewModel: ControllerViewModel,
    onOpenEditor: () -> Unit,
    onBackToGames: () -> Unit,
) {
    ImmersiveLandscape()

    val layout by viewModel.layout.collectAsState()
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val controls = layout?.controls.orEmpty()
        var editing by remember { mutableStateOf(false) }
        var mouseMode by remember { mutableStateOf(false) }

        if (mouseMode) {
            MousePad(viewModel)
        } else if (editing) {
            controls.forEach { MovableControl(it, viewModel) }
        } else if (controls.isEmpty()) {
            Text("No layout yet — open the editor to add controls", color = Color.White)
        }
        if (!mouseMode && !editing) controls.forEach { control ->
            when (control) {
                is Control.ButtonControl -> ButtonControlView(control, viewModel, haptics)
                is Control.StickControl -> StickControlView(control, viewModel, haptics)
                is Control.DpadControl -> DpadControlView(control, viewModel, haptics)
                is Control.TriggerControl -> TriggerControlView(control, viewModel, haptics)
            }
        }

        Row(
            modifier = Modifier.align(Alignment.TopCenter).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!mouseMode) {
                Button(onClick = {
                    if (editing) viewModel.saveLayout() else viewModel.releaseAll()
                    editing = !editing
                }) { Text(if (editing) "Done" else "Move buttons") }
            }
            if (!editing) {
                Button(onClick = {
                    viewModel.releaseAll()
                    mouseMode = !mouseMode
                }) { Text(if (mouseMode) "Gamepad" else "Mouse") }
            }
        }
    }
}

/** Fullscreen immersive mode + forced landscape, restored when the screen leaves composition. */
@Composable
private fun ImmersiveLandscape() {
    val view = LocalView.current
    val activity = LocalContext.current as? Activity
    DisposableEffect(Unit) {
        val originalOrientation = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val window = activity?.window
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, view)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onDispose {
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, true)
                WindowInsetsControllerCompat(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (originalOrientation != null) activity.requestedOrientation = originalOrientation
        }
    }
}

@Composable
private fun ButtonControlView(
    control: Control.ButtonControl,
    vm: ControllerViewModel,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    var toggledOn by remember(control.id) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .offset { androidx.compose.ui.unit.IntOffset(control.style.x.roundToInt(), control.style.y.roundToInt()) }
            .size(control.style.width.dp, control.style.height.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = control.style.opacity * 0.18f))
            .pointerInput(control.id) {
                detectTapGestures(
                    onPress = {
                        when (control.mode) {
                            com.universalgamepad.app.layout.PressMode.HOLD -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.onButton(control.action, true)
                                tryAwaitRelease()
                                vm.onButton(control.action, false)
                            }
                            com.universalgamepad.app.layout.PressMode.TAP,
                            com.universalgamepad.app.layout.PressMode.REPEAT -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.onButton(control.action, true)
                                vm.onButton(control.action, false)
                                tryAwaitRelease()
                            }
                            com.universalgamepad.app.layout.PressMode.TOGGLE -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                toggledOn = !toggledOn
                                vm.onButton(control.action, toggledOn)
                                tryAwaitRelease()
                            }
                        }
                    }
                )
            },
    ) {
        Text(
            control.style.label,
            modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
            color = if (control.mode == com.universalgamepad.app.layout.PressMode.TOGGLE && toggledOn) Color.Green else Color.White,
        )
    }
}

@Composable
private fun StickControlView(
    control: Control.StickControl,
    vm: ControllerViewModel,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    var dragX by remember(control.id) { mutableStateOf(0f) }
    var dragY by remember(control.id) { mutableStateOf(0f) }
    val radiusPx = with(LocalDensity.current) { control.style.width.dp.toPx() / 2f }

    Box(
        modifier = Modifier
            .offset { androidx.compose.ui.unit.IntOffset(control.style.x.roundToInt(), control.style.y.roundToInt()) }
            .size(control.style.width.dp, control.style.height.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = control.style.opacity * 0.12f))
            .pointerInput(control.id) {
                detectDragGestures(
                    onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onDragEnd = {
                        dragX = 0f
                        dragY = 0f
                        vm.onStick(control.action, 0f, 0f)
                    },
                    onDragCancel = {
                        dragX = 0f
                        dragY = 0f
                        vm.onStick(control.action, 0f, 0f)
                    },
                ) { change, dragAmount ->
                    change.consume()
                    dragX += dragAmount.x
                    dragY += dragAmount.y
                    val clampedMag = kotlin.math.min(1f, kotlin.math.sqrt(dragX * dragX + dragY * dragY) / radiusPx)
                    val (ax, ay) = com.universalgamepad.app.net.invertStickAxis(dragX, dragY, radiusPx)
                    vm.onStick(control.action, ax, ay)
                }
            },
    ) {
        // Inner knob, visually follows the drag within the outer ring.
        Box(
            modifier = Modifier
                .offset {
                    androidx.compose.ui.unit.IntOffset(
                        (radiusPx + dragX.coerceIn(-radiusPx, radiusPx) - radiusPx / 2).roundToInt(),
                        (radiusPx + dragY.coerceIn(-radiusPx, radiusPx) - radiusPx / 2).roundToInt(),
                    )
                }
                .size((control.style.width / 2).dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.4f)),
        )
    }
}

@Composable
private fun DpadControlView(
    control: Control.DpadControl,
    vm: ControllerViewModel,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    val quadrant = control.style.width / 2f
    Box(
        modifier = Modifier
            .offset { androidx.compose.ui.unit.IntOffset(control.style.x.roundToInt(), control.style.y.roundToInt()) }
            .size(control.style.width.dp, control.style.height.dp),
    ) {
        DpadQuadrant(0.dp, 0.dp, quadrant, control.upAction, vm, haptics)
        DpadQuadrant(0.dp, (control.style.height / 2).dp, quadrant, control.downAction, vm, haptics)
        DpadQuadrant((-control.style.width / 4).dp, (control.style.height / 4).dp, quadrant, control.leftAction, vm, haptics)
        DpadQuadrant((control.style.width / 4).dp, (control.style.height / 4).dp, quadrant, control.rightAction, vm, haptics)
    }
}

@Composable
private fun DpadQuadrant(
    offsetX: androidx.compose.ui.unit.Dp,
    offsetY: androidx.compose.ui.unit.Dp,
    size: Float,
    action: String,
    vm: ControllerViewModel,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    Box(
        modifier = Modifier
            .offset(x = offsetX, y = offsetY)
            .size(size.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.15f))
            .pointerInput(action) {
                detectTapGestures(onPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    vm.onButton(action, true)
                    tryAwaitRelease()
                    vm.onButton(action, false)
                })
            },
    )
}

@Composable
private fun TriggerControlView(
    control: Control.TriggerControl,
    vm: ControllerViewModel,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    var value by remember(control.id) { mutableStateOf(0f) }
    Box(
        modifier = Modifier
            .offset { androidx.compose.ui.unit.IntOffset(control.style.x.roundToInt(), control.style.y.roundToInt()) }
            .size(control.style.width.dp, control.style.height.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.15f))
            .pointerInput(control.id) {
                detectDragGestures(
                    onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onDragEnd = { value = 0f; vm.onTrigger(control.action, 0f) },
                    onDragCancel = { value = 0f; vm.onTrigger(control.action, 0f) },
                ) { change, dragAmount ->
                    change.consume()
                    val heightPx = control.style.height
                    value = (value - dragAmount.y / heightPx).coerceIn(0f, 1f)
                    vm.onTrigger(control.action, value)
                }
            },
    ) {
        Text(control.style.label, color = Color.White, modifier = Modifier.align(androidx.compose.ui.Alignment.Center))
    }
}

@Composable
private fun BoxScope.MousePad(vm: ControllerViewModel) {
    // Drag to move the cursor, tap to left-click.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    vm.onButton("SYS_CLICK_LEFT", true)
                    vm.onButton("SYS_CLICK_LEFT", false)
                })
            }
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    vm.onMouseMove(drag.x, drag.y)
                }
            },
    )
    Row(
        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        MouseButtonView("Left click", "SYS_CLICK_LEFT", vm)
        MouseButtonView("Right click", "SYS_CLICK_RIGHT", vm)
    }
}

/** Held while the finger is down, so it can be used to drag with a second finger. */
@Composable
private fun MouseButtonView(label: String, action: String, vm: ControllerViewModel) {
    Box(
        modifier = Modifier
            .size(180.dp, 72.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.2f))
            .pointerInput(action) {
                detectTapGestures(onPress = {
                    vm.onButton(action, true)
                    tryAwaitRelease()
                    vm.onButton(action, false)
                })
            },
    ) {
        Text(label, color = Color.White, modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun MovableControl(control: Control, vm: ControllerViewModel) {
    val density = LocalDensity.current
    val screen = LocalContext.current.resources.displayMetrics
    Box(
        modifier = Modifier
            .offset { IntOffset(control.style.x.roundToInt(), control.style.y.roundToInt()) }
            .size(control.style.width.dp, control.style.height.dp)
            .clip(CircleShape)
            .background(Color.Yellow.copy(alpha = 0.3f))
            .pointerInput(control.id, control.style.width) {
                val width = with(density) { control.style.width.dp.toPx() }
                val height = with(density) { control.style.height.dp.toPx() }
                detectDragGestures { change, drag ->
                    change.consume()
                    vm.moveControl(
                        control.id, drag.x, drag.y,
                        maxX = maxOf(screen.widthPixels, screen.heightPixels) - width,
                        maxY = minOf(screen.widthPixels, screen.heightPixels) - height,
                    )
                }
            },
    ) {
        Text(control.style.label, color = Color.White, modifier = Modifier.align(Alignment.Center))
    }
}
