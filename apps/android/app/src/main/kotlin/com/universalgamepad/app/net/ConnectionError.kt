package com.universalgamepad.app.net

import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** A plain-words hint, followed by the real error so it can be reported. */
fun describeConnectionError(error: Throwable): String {
    val hint = when (error) {
        is SocketTimeoutException ->
            "The PC did not answer in time. Check that both are on the same Wi-Fi."
        is ConnectException ->
            "Could not reach the PC program. Check that it is open and allowed through the firewall."
        is NoRouteToHostException ->
            "No network path to the PC. Check the Wi-Fi or the cable."
        is UnknownHostException ->
            "The PC address was not found. Check the IP address."
        is SSLException ->
            "The secure connection failed. Try scanning the QR code again."
        else -> "The connection failed."
    }
    val name = error.javaClass.simpleName
    val detail = error.message?.takeIf { it.isNotBlank() }?.let { "$name: $it" } ?: name
    return "$hint\n($detail)"
}
