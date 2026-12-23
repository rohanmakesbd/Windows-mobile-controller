package com.universalgamepad.app.screen

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.universalgamepad.app.net.PhoneEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Carries out the PC's clicks and typing. Android only runs this after the user
 * turns it on in Accessibility settings, and it is only fed while the screen is shared.
 */
class PhoneControlService : AccessibilityService() {

    override fun onServiceConnected() {
        instance = this
        enabledState.value = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        enabledState.value = false
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    fun perform(events: List<PhoneEvent>) {
        events.forEach { event ->
            when (event) {
                is PhoneEvent.Gesture -> touch(event)
                is PhoneEvent.Text -> edit { text, start, end -> insertText(text, start, end, event.text) }
                is PhoneEvent.Key -> press(event.key)
            }
        }
    }

    private fun touch(g: PhoneEvent.Gesture) {
        val size = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
            .getDisplay(Display.DEFAULT_DISPLAY)
            .getRealMetrics(size)
        fun x(share: Float) = share.coerceIn(0f, 1f) * (size.widthPixels - 1)
        fun y(share: Float) = share.coerceIn(0f, 1f) * (size.heightPixels - 1)
        val path = Path().apply {
            moveTo(x(g.x0), y(g.y0))
            lineTo(x(g.x1), y(g.y1))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, g.ms.coerceIn(1, 3_000))
        if (!dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)) {
            Toast.makeText(this, "Android refused the click from the PC", Toast.LENGTH_SHORT).show()
        }
    }

    private fun press(key: String) {
        when (key) {
            "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "recents" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            "backspace" -> edit(::backspace)
            "enter" -> {
                val sent = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    focusedField()?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) == true
                if (!sent) edit { text, start, end -> insertText(text, start, end, "\n") }
            }
        }
    }

    private fun focusedField(): AccessibilityNodeInfo? =
        rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

    private fun edit(change: (String, Int, Int) -> TextEdit) {
        val field = focusedField() ?: return
        field.refresh()
        // Android hides what is in a password box, so rewriting it would lose the password.
        if (field.isPassword) {
            Toast.makeText(this, "Type passwords on the phone itself", Toast.LENGTH_SHORT).show()
            return
        }
        val old = if (field.isShowingHintText) "" else field.text?.toString().orEmpty()
        val new = change(old, field.textSelectionStart, field.textSelectionEnd)
        field.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, new.text) },
        )
        field.performAction(
            AccessibilityNodeInfo.ACTION_SET_SELECTION,
            Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, new.cursor)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, new.cursor)
            },
        )
    }

    companion object {
        var instance: PhoneControlService? = null
            private set
        private val enabledState = MutableStateFlow(false)
        val enabled: StateFlow<Boolean> = enabledState.asStateFlow()
    }
}
