package com.universalgamepad.app.layout

import kotlinx.coroutines.delay

const val MAX_MACRO_STEPS = 30

/** Longer than the 30 ms the PC needs to notice a key. */
private const val KEY_DOWN_MS = 50L
private const val BETWEEN_MS = 50L
private const val MAX_WAIT_MS = 10_000L

/** Plays the steps in order. Cancelling it never leaves a key held down. */
suspend fun runMacro(steps: List<MacroStep>, press: (String, Boolean) -> Unit, type: (String) -> Unit) {
    for (step in steps.take(MAX_MACRO_STEPS)) {
        if (step.keys.isNotEmpty()) {
            try {
                step.keys.forEach { press(it, true) }
                delay(KEY_DOWN_MS)
            } finally {
                step.keys.asReversed().forEach { press(it, false) }
            }
        }
        if (step.text.isNotEmpty()) type(step.text)
        delay(if (step.waitMs > 0) step.waitMs.coerceAtMost(MAX_WAIT_MS) else BETWEEN_MS)
    }
}

/** How a step reads in the editor's list. */
fun describe(step: MacroStep): String = when {
    step.keys.isNotEmpty() -> "Press " + step.keys.joinToString(" + ") { it.removePrefix("KEY_").removePrefix("SYS_") }
    step.text.isNotEmpty() -> "Type \"${step.text}\""
    else -> "Wait ${step.waitMs / 1000.0} s"
}
