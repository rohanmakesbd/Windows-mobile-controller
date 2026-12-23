package com.universalgamepad.app.screen

import org.junit.Assert.assertEquals
import org.junit.Test

class TextEditTest {
    @Test
    fun typingGoesAtTheCursorOrTheEnd() {
        assertEquals(TextEdit("abXc", 3), insertText("abc", 2, 2, "X"))
        assertEquals(TextEdit("abcX", 4), insertText("abc", -1, -1, "X"))
        assertEquals(TextEdit("aX", 2), insertText("abc", 3, 1, "X"))
    }

    @Test
    fun backspaceDeletesAWholeCharacter() {
        assertEquals(TextEdit("a", 1), backspace("a\uD83D\uDE00", -1, -1))
        assertEquals(TextEdit("c", 0), backspace("abc", 0, 2))
        assertEquals(TextEdit("abc", 0), backspace("abc", 0, 0))
    }
}
