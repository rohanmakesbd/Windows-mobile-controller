package com.universalgamepad.app.ui.controller

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChange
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.text.style.TextAlign
import androidx.activity.compose.BackHandler
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.universalgamepad.app.BlackColors
import com.universalgamepad.app.layout.Control
import com.universalgamepad.app.layout.runMacro
import com.universalgamepad.app.layout.MACRO_ACTION
import com.universalgamepad.app.layout.PressMode
import com.universalgamepad.app.layout.TiltChoice
import com.universalgamepad.app.ui.common.ControlFace
import com.universalgamepad.app.ui.common.KeepWifiResponsive
import com.universalgamepad.app.ui.common.Keyboard
import com.universalgamepad.app.ui.settings.hapticsFlow
import com.universalgamepad.app.ui.settings.vibrationFlow
import com.universalgamepad.app.ui.common.buzz
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ControllerScreen(
    viewModel: ControllerViewModel,
    onOpenEditor: () -> Unit,
    onBackToGames: () -> Unit,
) {
    // Picks up changes made in the editor when returning to this screen.
    LaunchedEffect(Unit) { viewModel.reloadLayout() }

    KeepWifiResponsive()

    val layout by viewModel.layout.collectAsState()
    val context = LocalContext.current
    val hapticsOn = remember { context.applicationContext.hapticsFlow() }.collectAsState(initial = false)
    val strength = remember { context.applicationContext.vibrationFlow() }.collectAsState(initial = 60)
    val latency by viewModel.latency.collectAsState()
    // Reads the switch at the moment of each press, so running gesture handlers stay current.
    val haptics = remember {
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                if (hapticsOn.value) buzz(context, strength.value)
            }
        }
    }

    var mode by rememberSaveable { mutableStateOf(if (viewModel.playsPreset) PlayMode.GAMEPAD else PlayMode.MENU) }
    var gyroOn by rememberSaveable { mutableStateOf(false) }
    val gyroAvailable = remember { hasGyroscope(context) }
    // A library game offers only its own steering keys; which choices exist depends on the layout.
    val profileId = layout?.profileId.orEmpty()
    val tiltOptions = remember(profileId) { viewModel.tiltChoicesFor(profileId) }
    var tiltIndex by rememberSaveable(profileId) { mutableStateOf(0) }
    val tilt = tiltOptions.getOrElse(tiltIndex) { TiltChoice.OFF }
    val tiltAvailable = remember { hasAccelerometer(context) }
    val tiltPrefs = remember { context.getSharedPreferences("tilt", Context.MODE_PRIVATE) }
    var tiltDegrees by remember { mutableStateOf(tiltPrefs.getInt("degrees", DEFAULT_TILT_DEGREES)) }

    // Play lock: hides the toolbar and ignores Back, so a stray touch can't leave the game.
    var locked by rememberSaveable { mutableStateOf(false) }

    fun changeTiltDegrees(step: Int) {
        tiltDegrees = (tiltDegrees + step).coerceIn(TILT_DEGREES_RANGE)
        tiltPrefs.edit().putInt("degrees", tiltDegrees).apply()
    }

    fun switchTo(next: PlayMode) {
        viewModel.releaseAll()
        mode = next
    }

    // Stays enabled while locked, so Back is swallowed instead of leaving the screen.
    BackHandler(enabled = mode != PlayMode.MENU) { if (!locked) switchTo(PlayMode.MENU) }

    // This screen is black, so its buttons and fields always use the dark colours.
    MaterialTheme(colorScheme = BlackColors) {
    CompositionLocalProvider(LocalContentColor provides Color.White) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val controls = layout?.controls.orEmpty()

        when (mode) {
            PlayMode.MENU -> ModeMenu(viewModel, onPick = ::switchTo, onBackToGames = onBackToGames)
            PlayMode.MOUSE -> MousePad(viewModel)
            PlayMode.KEYBOARD -> TypingKeyboard(viewModel)
            PlayMode.TYPE -> TextSender(viewModel)
            PlayMode.MEDIA -> MediaRemote(viewModel)
            PlayMode.SHORTCUTS -> Shortcuts(viewModel)
            PlayMode.PRESENT -> Presentation(viewModel)
            PlayMode.POWER -> PowerControls(viewModel)
            PlayMode.SCREEN -> PcScreen(viewModel)
            PlayMode.CAMERA -> PhoneCamera(viewModel)
            PlayMode.MIC -> PhoneMic(viewModel)
            PlayMode.GAMEPAD -> {
                val sensitivity = layout?.lookSensitivity ?: 1f
                if (gyroOn) GyroAim(sensitivity, viewModel::onMouseMove)
                if (tilt != TiltChoice.OFF) TiltSteer(tilt, tiltDegrees.toFloat(), viewModel::onButton)
                // Drawn first, so buttons and sticks on top keep their own touches.
                if (layout?.swipeLook == true) LookArea(viewModel, sensitivity)
                if (controls.isEmpty()) {
                    Text("No buttons yet: tap Edit to add some", color = Color.White, modifier = Modifier.align(Alignment.Center))
                }
                controls.forEach { control ->
                    // Rebuild the gesture handlers whenever the control itself changes.
                    key(control) {
                        when (control) {
                            is Control.ButtonControl -> if (control.action == MACRO_ACTION) {
                                MacroButtonView(control, viewModel, haptics)
                            } else if (control.aimsWhileHeld) {
                                AimButtonView(control, viewModel, haptics, sensitivity)
                            } else {
                                ButtonControlView(control, viewModel, haptics)
                            }
                            is Control.StickControl -> StickControlView(control, viewModel, haptics)
                            is Control.DpadControl -> DpadControlView(control, viewModel, haptics)
                            is Control.TriggerControl -> TriggerControlView(control, viewModel, haptics)
                        }
                    }
                }
            }
        }

        latency?.let { ms ->
            Text(
                "$ms ms",
                color = when {
                    ms < 40 -> Color.Green
                    ms < 100 -> Color.Yellow
                    else -> Color.Red
                },
                modifier = Modifier.align(Alignment.BottomStart).padding(4.dp),
            )
        }

        if (locked) {
            // Unlocking needs a long press: a quick tap does nothing.
            Text(
                "🔒 Hold to unlock",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.15f))
                    .pointerInput(Unit) { detectTapGestures(onLongPress = { locked = false }) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        } else if (mode != PlayMode.MENU) {
            Row(
                modifier = Modifier.align(Alignment.TopCenter).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { switchTo(PlayMode.MENU) }) { Text("☰ Menu") }
                if (mode == PlayMode.GAMEPAD) {
                    Button(onClick = { viewModel.releaseAll(); onOpenEditor() }) { Text("Edit") }
                    Button(onClick = { locked = true }) { Text("🔒 Lock") }
                    if (gyroAvailable) {
                        Button(onClick = { gyroOn = !gyroOn }) { Text(if (gyroOn) "Gyro: On" else "Gyro: Off") }
                    }
                    if (tiltAvailable && tiltOptions.size > 1) {
                        // Each tap moves to the next choice: racing games differ.
                        Button(onClick = { viewModel.releaseAll(); tiltIndex = (tiltIndex + 1) % tiltOptions.size }) {
                            Text(tilt.label)
                        }
                        if (tilt != TiltChoice.OFF) {
                            // Fewer degrees: a smaller tilt already presses the key.
                            Button(onClick = { changeTiltDegrees(-TILT_STEP) }) { Text("−") }
                            Text("$tiltDegrees°", modifier = Modifier.align(Alignment.CenterVertically))
                            Button(onClick = { changeTiltDegrees(TILT_STEP) }) { Text("+") }
                        }
                    }
                }
            }
        }
    }
    }
    }
}

enum class PlayMode { MENU, GAMEPAD, MOUSE, KEYBOARD, TYPE, MEDIA, SHORTCUTS, PRESENT, POWER, SCREEN, CAMERA, MIC }

/**
 * A full PC keyboard. Shift, Ctrl and Alt work two ways: hold one while pressing another key, or
 * tap it once to latch it for the next key, so combos work with a single finger.
 */
@Composable
private fun TypingKeyboard(vm: ControllerViewModel) {
    val latched = remember { mutableStateListOf<String>() }
    // Set once another key was pressed while this modifier was physically held.
    val used = remember { mutableSetOf<String>() }
    val held = remember { mutableStateListOf<String>() }

    Keyboard(modifier = Modifier.fillMaxSize().padding(start = 6.dp, end = 6.dp, top = 56.dp, bottom = 6.dp)) { def, modifier ->
        val action = def.action
        val isModifier = def.name in MODIFIER_KEYS
        val lit = action in held || action in latched
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = if (lit) 0.5f else 0.2f))
                .pointerInput(action) {
                    detectTapGestures(onPress = {
                        held.add(action)
                        if (isModifier && action in latched) {
                            // Second tap on a latched modifier lets go of it.
                            tryAwaitRelease()
                            latched.remove(action)
                            vm.onButton(action, false)
                        } else {
                            if (!isModifier) used.addAll(held)
                            used.remove(action)
                            vm.onButton(action, true)
                            tryAwaitRelease()
                            if (isModifier && action !in used) {
                                latched.add(action)
                            } else {
                                vm.onButton(action, false)
                            }
                            if (!isModifier) {
                                latched.forEach { vm.onButton(it, false) }
                                latched.clear()
                            }
                        }
                        held.remove(action)
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(def.label, color = Color.White, maxLines = 1)
        }
    }
}

private val MODIFIER_KEYS = setOf("LSHIFT", "LCTRL", "LALT")

/** Follows the first finger from touch to lift, with no movement threshold. */
private suspend fun PointerInputScope.trackFinger(
    onDown: () -> Unit,
    onMove: (Offset) -> Unit,
    onUp: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        onDown()
        try {
            drag(down.id) { change ->
                onMove(change.positionChange())
                change.consume()
            }
        } finally {
            onUp()
        }
    }
}

/** Swipe to turn the camera. Only the mouse moves: walking stays on the stick. */
@Composable
private fun LookArea(vm: ControllerViewModel, sensitivity: Float) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(sensitivity) {
                trackFinger(
                    onDown = {},
                    onMove = { vm.onMouseMove(it.x * sensitivity, it.y * sensitivity) },
                    onUp = {},
                )
            },
    )
}

/** One tap plays the whole macro; tapping again while it runs does nothing. */
@Composable
private fun MacroButtonView(
    control: Control.ButtonControl,
    vm: ControllerViewModel,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    // Leaving the controller cancels this scope, which lets go of any held key.
    val scope = rememberCoroutineScope()
    var running by remember(control.id) { mutableStateOf<Job?>(null) }
    Box(
        modifier = Modifier
            .offset { androidx.compose.ui.unit.IntOffset(control.style.x.roundToInt(), control.style.y.roundToInt()) }
            .size(control.style.width.dp, control.style.height.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = control.style.opacity * 0.18f))
            .pointerInput(control) {
                detectTapGestures(onPress = {
                    if (running?.isActive != true) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        running = scope.launch { runMacro(control.steps, vm::onButton, vm::sendText) }
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        ControlFace(control.style)
    }
}

/** Holds its button while touched, and sliding the same finger aims. */
@Composable
private fun AimButtonView(
    control: Control.ButtonControl,
    vm: ControllerViewModel,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
    sensitivity: Float,
) {
    val toggle = control.mode == PressMode.TOGGLE
    var pressed by remember(control.id) { mutableStateOf(false) }
    val turbo = rememberTurbo(control, vm)
    Box(
        modifier = Modifier
            .offset { IntOffset(control.style.x.roundToInt(), control.style.y.roundToInt()) }
            .size(control.style.width.dp, control.style.height.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (pressed) 0.4f else control.style.opacity * 0.18f))
            .pointerInput(control, sensitivity) {
                trackFinger(
                    onDown = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        pressed = if (toggle) !pressed else true
                        vm.onButton(control.action, pressed)
                        if (control.mode == PressMode.REPEAT) turbo.start()
                    },
                    onMove = { vm.onMouseMove(it.x * sensitivity, it.y * sensitivity) },
                    onUp = {
                        if (!toggle) {
                            pressed = false
                            turbo.stop()
                            vm.onButton(control.action, false)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        ControlFace(control.style)
    }
}

@Composable
private fun ButtonControlView(
    control: Control.ButtonControl,
    vm: ControllerViewModel,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    var toggledOn by remember(control.id) { mutableStateOf(false) }
    val turbo = rememberTurbo(control, vm)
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
                            com.universalgamepad.app.layout.PressMode.REPEAT -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.onButton(control.action, true)
                                turbo.start()
                                tryAwaitRelease()
                                turbo.stop()
                                vm.onButton(control.action, false)
                            }
                            com.universalgamepad.app.layout.PressMode.TAP -> {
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
        ControlFace(
            control.style,
            modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
            color = if (control.mode == com.universalgamepad.app.layout.PressMode.TOGGLE && toggledOn) Color.Green else Color.White,
        )
    }
}

/** Presses the button again and again while it is held. */
private class Turbo(
    private val scope: CoroutineScope,
    private val halfMs: Long,
    private val press: (Boolean) -> Unit,
) {
    private var job: Job? = null

    fun start() {
        stop()
        job = scope.launch {
            while (true) {
                delay(halfMs)
                press(false)
                delay(halfMs)
                press(true)
            }
        }
    }

    /** The caller releases the button afterwards. */
    fun stop() {
        job?.cancel()
        job = null
    }
}

@Composable
private fun rememberTurbo(control: Control.ButtonControl, vm: ControllerViewModel): Turbo {
    val scope = rememberCoroutineScope()
    val turbo = remember(control) {
        Turbo(scope, (control.repeatMs / 2).coerceAtLeast(30)) { vm.onButton(control.action, it) }
    }
    DisposableEffect(turbo) { onDispose { turbo.stop() } }
    return turbo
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
    val cell = control.style.width / 3f
    Box(
        modifier = Modifier
            .offset { androidx.compose.ui.unit.IntOffset(control.style.x.roundToInt(), control.style.y.roundToInt()) }
            .size(control.style.width.dp, control.style.height.dp),
    ) {
        DpadKey(cell, 0f, cell, "▲", control.upAction, vm, haptics)
        DpadKey(cell, cell * 2, cell, "▼", control.downAction, vm, haptics)
        DpadKey(0f, cell, cell, "◀", control.leftAction, vm, haptics)
        DpadKey(cell * 2, cell, cell, "▶", control.rightAction, vm, haptics)
    }
}

@Composable
private fun DpadKey(
    offsetX: Float,
    offsetY: Float,
    size: Float,
    arrow: String,
    action: String,
    vm: ControllerViewModel,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    Box(
        modifier = Modifier
            .offset(x = offsetX.dp, y = offsetY.dp)
            .size(size.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.2f))
            .pointerInput(action) {
                detectTapGestures(onPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    vm.onButton(action, true)
                    tryAwaitRelease()
                    vm.onButton(action, false)
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(arrow, color = Color.White)
    }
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
        ControlFace(control.style, modifier = Modifier.align(androidx.compose.ui.Alignment.Center))
    }
}

@Composable
private fun BoxScope.MousePad(vm: ControllerViewModel) {
    // One finger moves the cursor, a tap clicks, two fingers scroll.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { touchpad(vm) },
    )
    // For one-handed scrolling.
    Box(
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(end = 8.dp, top = 56.dp, bottom = 96.dp)
            .width(64.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .pointerInput(Unit) {
                trackFinger(onDown = {}, onMove = { vm.onScroll(0f, it.y) }, onUp = {})
            },
        contentAlignment = Alignment.Center,
    ) {
        Text("▲\nScroll\n▼", color = Color.White, textAlign = TextAlign.Center)
    }
    Row(
        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        MouseButtonView("Left click", "SYS_CLICK_LEFT", vm)
        MouseButtonView("Right click", "SYS_CLICK_RIGHT", vm)
    }
}

/** Reads raw touches: waiting for a drag threshold made small movements stick. */
private suspend fun PointerInputScope.touchpad(vm: ControllerViewModel) {
    awaitEachGesture {
        val down = awaitFirstDown()
        var travelled = 0f
        var fingers = 1
        var upTime = down.uptimeMillis
        do {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            fingers = maxOf(fingers, pressed.size)
            val moving = pressed.filter { it.previousPressed }
            if (moving.isNotEmpty()) {
                val dx = moving.sumOf { it.positionChange().x.toDouble() }.toFloat() / moving.size
                val dy = moving.sumOf { it.positionChange().y.toDouble() }.toFloat() / moving.size
                travelled += kotlin.math.abs(dx) + kotlin.math.abs(dy)
                // Once a second finger joins, this gesture only scrolls.
                if (fingers == 1) vm.onMouseMove(dx, dy) else vm.onScroll(dx, dy)
            }
            upTime = event.changes.first().uptimeMillis
            event.changes.forEach { it.consume() }
        } while (pressed.isNotEmpty())

        if (fingers == 1 && travelled < viewConfiguration.touchSlop && upTime - down.uptimeMillis < 250) {
            vm.onButton("SYS_CLICK_LEFT", true)
            vm.onButton("SYS_CLICK_LEFT", false)
        }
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
