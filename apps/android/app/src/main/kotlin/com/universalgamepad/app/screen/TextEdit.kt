package com.universalgamepad.app.screen

/** A text field's content and where its cursor is afterwards. */
data class TextEdit(val text: String, val cursor: Int)

/** Puts [insert] in place of the selection; a selection of -1 means the end. */
fun insertText(text: String, start: Int, end: Int, insert: String): TextEdit {
    val (from, to) = selection(text, start, end)
    return TextEdit(text.substring(0, from) + insert + text.substring(to), from + insert.length)
}

/** Deletes the selection, or the whole character before the cursor. */
fun backspace(text: String, start: Int, end: Int): TextEdit {
    var (from, to) = selection(text, start, end)
    if (from == to && from > 0) from = text.offsetByCodePoints(from, -1)
    return TextEdit(text.removeRange(from, to), from)
}

private fun selection(text: String, start: Int, end: Int): Pair<Int, Int> {
    if (start < 0 || end < 0) return text.length to text.length
    val a = start.coerceAtMost(text.length)
    val b = end.coerceAtMost(text.length)
    return minOf(a, b) to maxOf(a, b)
}
