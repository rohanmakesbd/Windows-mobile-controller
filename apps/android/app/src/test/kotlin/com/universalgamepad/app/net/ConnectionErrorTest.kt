package com.universalgamepad.app.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException

class ConnectionErrorTest {
    @Test
    fun keepsTheRealErrorText() {
        val text = describeConnectionError(ConnectException("Connection refused"))
        assertTrue(text.endsWith("(ConnectException: Connection refused)"))
        assertTrue(text.startsWith("Could not reach the PC program"))
    }

    @Test
    fun explainsTimeoutAndSecurityFailures() {
        assertTrue(describeConnectionError(SocketTimeoutException("x")).startsWith("The PC did not answer"))
        assertTrue(describeConnectionError(SSLHandshakeException("x")).startsWith("The secure connection failed"))
    }

    @Test
    fun worksWithoutAMessage() {
        assertEquals("The connection failed.\n(IOException)", describeConnectionError(IOException()))
    }
}
