package com.universalgamepad.app.net

import kotlinx.serialization.Serializable
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

// Mirrors the discovery constants and reply in crates/protocol/src/lib.rs.
private const val DISCOVERY_PORT = 47616
private const val DISCOVERY_REQUEST = "UGP_DISCOVER_V1"
private const val DISCOVERY_REPLY = "UGP_AGENT_V1"
private const val WAIT_MS = 1_500
private const val TRIES = 3

@Serializable
private data class DiscoveryReply(val magic: String, val port: Int, val fingerprint: String, val name: String)

/** A PC that answered over Wi-Fi or the cable. [host] is where the answer came from. */
data class FoundPc(val host: String, val port: Int, val fingerprint: String, val name: String)

/** The names Android gives the network it makes over a USB cable ("USB tethering"). */
fun isUsbNetwork(name: String): Boolean = listOf("rndis", "usb", "ncm").any { name.startsWith(it) }

/**
 * The reply's own "host" is the PC's main (often Wi-Fi) address, so the address it came
 * from is used instead. Null for anything that is not a reply from the PC program.
 */
fun parseDiscoveryReply(text: String, from: String): FoundPc? = try {
    val r = protocolJson.decodeFromString(DiscoveryReply.serializer(), text)
    if (r.magic == DISCOVERY_REPLY) FoundPc(from, r.port, r.fingerprint, r.name) else null
} catch (e: Exception) {
    null
}

/** Where to shout on the USB network; empty when USB tethering is off. */
fun usbBroadcastAddresses(): List<InetAddress> = try {
    NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        .filter { it.isUp && isUsbNetwork(it.name) }
        .flatMap { it.interfaceAddresses }
        .mapNotNull { it.broadcast }
} catch (e: IOException) {
    emptyList()
}

/** Where to shout on Wi-Fi (or a hotspot); empty when the phone is on no local network. */
fun lanBroadcastAddresses(): List<InetAddress> = try {
    NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.interfaceAddresses }
        .mapNotNull { it.broadcast }
} catch (e: IOException) {
    emptyList()
}

/** The PC with this certificate fingerprint, if it answered. */
fun List<FoundPc>.withFingerprint(fingerprint: String): FoundPc? =
    firstOrNull { it.fingerprint.equals(fingerprint, ignoreCase = true) }

/** Asks who is there on these networks. Blocks for a few seconds at most; call off the main thread. */
fun findPcs(addresses: List<InetAddress>): List<FoundPc> {
    val found = linkedMapOf<String, FoundPc>()
    try {
        DatagramSocket().use { socket ->
            socket.broadcast = true
            socket.soTimeout = WAIT_MS
            val ask = DISCOVERY_REQUEST.toByteArray()
            val buffer = ByteArray(1024)
            // The PC can take a moment to set up the new network, and UDP can get lost.
            repeat(TRIES) {
                addresses.forEach { socket.send(DatagramPacket(ask, ask.size, it, DISCOVERY_PORT)) }
                try {
                    while (true) {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val from = packet.address.hostAddress ?: continue
                        val pc = parseDiscoveryReply(String(packet.data, 0, packet.length), from) ?: continue
                        found[pc.fingerprint.lowercase()] = pc
                    }
                } catch (e: SocketTimeoutException) {
                    // Nobody else is answering.
                }
                if (found.isNotEmpty()) return found.values.toList()
            }
        }
    } catch (e: IOException) {
        // Network lost or cable pulled out while asking.
    }
    return found.values.toList()
}
