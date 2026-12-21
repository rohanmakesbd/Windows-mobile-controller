package com.universalgamepad.app.util

/**
 * A plain, Android-framework-free undo/redo history over a sequence of
 * immutable states of type [T]. Deliberately has no dependency on
 * ViewModel, Context, or anything else Android — kept separate so it can
 * be unit-tested directly, the same way this project already tests its
 * other pure logic (layout JSON round-tripping, protocol parsing,
 * version comparison) without any Android test harness.
 *
 * Usage is "record, then maybe restore": before applying a new edit, call
 * [push] with the state being replaced; [undo]/[redo] hand back the state
 * to switch to (or null if there's nothing to do) and expect the caller
 * to pass back whatever is the *current* state so it can be queued on the
 * other stack.
 */
class UndoRedoStack<T>(private val maxHistory: Int = 50) {
    private val undoStack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /**
     * Records [previous] as the state a new edit is about to replace.
     * Always clears the redo history, matching the usual editor
     * convention: once you make a fresh edit, "redo" no longer makes sense.
     */
    fun push(previous: T) {
        undoStack.addLast(previous)
        while (undoStack.size > maxHistory) undoStack.removeFirst()
        redoStack.clear()
    }

    /** Returns the state to restore, or null if there's nothing to undo. */
    fun undo(current: T): T? {
        val previous = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        return previous
    }

    /** Returns the state to restore, or null if there's nothing to redo. */
    fun redo(current: T): T? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        return next
    }
}
