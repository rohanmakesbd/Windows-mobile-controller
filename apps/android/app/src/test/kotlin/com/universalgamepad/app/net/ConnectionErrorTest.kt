package com.universalgamepad.app.net

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.ConnectException

class ConnectionErrorTest {

    @Test
    fun `shows the kind and the real message`() {
        assertEquals(
            "ConnectException: failed to connect: ECONNREFUSED",
            connectionErrorText(ConnectException("failed to connect: ECONNREFUSED")),
        )
    }

    @Test
    fun `an error without a message still names its kind`() {
        assertEquals("IOException", connectionErrorText(IOException()))
    }

    @Test
    fun `adds the underlying cause when it says more`() {
        val error = IOException("handshake failed", IllegalStateException("fingerprint mismatch"))
        assertEquals(
            "IOException: handshake failed (IllegalStateException: fingerprint mismatch)",
            connectionErrorText(error),
        )
    }

    @Test
    fun `does not repeat a cause already in the message`() {
        val error = IOException("fingerprint mismatch", IllegalStateException("fingerprint mismatch"))
        assertEquals("IOException: fingerprint mismatch", connectionErrorText(error))
    }
}
