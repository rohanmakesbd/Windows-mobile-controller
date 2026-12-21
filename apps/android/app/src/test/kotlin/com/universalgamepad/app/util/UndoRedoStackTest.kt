package com.universalgamepad.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoRedoStackTest {

    @Test
    fun `starts with nothing to undo or redo`() {
        val stack = UndoRedoStack<Int>()
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)
        assertNull(stack.undo(current = 1))
        assertNull(stack.redo(current = 1))
    }

    @Test
    fun `undo restores the pushed state and enables redo`() {
        val stack = UndoRedoStack<Int>()
        stack.push(previous = 1)
        assertTrue(stack.canUndo)

        val restored = stack.undo(current = 2)

        assertEquals(1, restored)
        assertFalse(stack.canUndo)
        assertTrue(stack.canRedo)
    }

    @Test
    fun `redo restores what undo replaced`() {
        val stack = UndoRedoStack<Int>()
        stack.push(previous = 1)
        stack.undo(current = 2)

        val restored = stack.redo(current = 1)

        assertEquals(2, restored)
        assertTrue(stack.canUndo)
        assertFalse(stack.canRedo)
    }

    @Test
    fun `a new push after an undo clears redo history`() {
        val stack = UndoRedoStack<Int>()
        stack.push(previous = 1)
        stack.undo(current = 2)
        assertTrue(stack.canRedo)

        stack.push(previous = 1)

        assertFalse(stack.canRedo)
        assertNull(stack.redo(current = 3))
    }

    @Test
    fun `multiple undo-redo round trips restore states in the right order`() {
        val stack = UndoRedoStack<Int>()
        stack.push(previous = 1) // current becomes 2
        stack.push(previous = 2) // current becomes 3

        assertEquals(2, stack.undo(current = 3))
        assertEquals(1, stack.undo(current = 2))
        assertFalse(stack.canUndo)

        assertEquals(2, stack.redo(current = 1))
        assertEquals(3, stack.redo(current = 2))
        assertFalse(stack.canRedo)
    }

    @Test
    fun `history is capped so it never grows unbounded`() {
        val stack = UndoRedoStack<Int>(maxHistory = 3)
        for (i in 1..10) stack.push(previous = i)

        // Only the last 3 pushes (8, 9, 10) should still be undoable.
        assertEquals(10, stack.undo(current = 11))
        assertEquals(9, stack.undo(current = 10))
        assertEquals(8, stack.undo(current = 9))
        assertFalse(stack.canUndo)
    }
}
