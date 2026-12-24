package com.universalgamepad.app.layout

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class MacroTest {
    private val log = mutableListOf<String>()
    private val press = { key: String, down: Boolean -> log += (if (down) "+" else "-") + key; Unit }

    @Test
    fun stepsRunInOrderAndCombosLetGoBackwards() = runBlocking {
        val steps = listOf(MacroStep(keys = listOf("CTRL", "A")), MacroStep(waitMs = 1), MacroStep(text = "hi"))
        runMacro(steps, press) { log += it }
        assertEquals(listOf("+CTRL", "+A", "-A", "-CTRL", "hi"), log)
    }

    @Test
    fun cancellingLetsGoOfTheKey() = runBlocking {
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            runMacro(listOf(MacroStep(keys = listOf("W"))), press) {}
        }
        job.cancel()
        job.join()
        assertEquals(listOf("+W", "-W"), log)
    }
}
