package com.universalgamepad.app.net

/**
 * The real reason a connection attempt failed, for the Connect screen: the
 * exception's kind and message, plus the underlying cause when it says more
 * (a TLS failure usually hides the certificate problem there).
 */
fun connectionErrorText(error: Throwable): String {
    fun describe(t: Throwable): String {
        val name = t.javaClass.simpleName.ifBlank { "Error" }
        val message = t.message?.trim().orEmpty()
        return if (message.isEmpty()) name else "$name: $message"
    }
    val top = describe(error)
    val cause = generateSequence(error.cause) { it.cause }.take(8).lastOrNull() ?: return top
    val causeMessage = cause.message?.trim().orEmpty()
    return if (causeMessage.isEmpty() || causeMessage in top) top else "$top (${describe(cause)})"
}
