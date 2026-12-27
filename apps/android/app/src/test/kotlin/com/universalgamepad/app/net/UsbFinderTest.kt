package com.universalgamepad.app.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbFinderTest {
    @Test
    fun onlyCableNetworksCount() {
        assertTrue(isUsbNetwork("rndis0"))
        assertTrue(isUsbNetwork("ncm0"))
        assertFalse(isUsbNetwork("wlan0"))
        assertFalse(isUsbNetwork("rmnet_data0"))
    }

    @Test
    fun theAddressTheReplyCameFromWins() {
        val reply = """{"magic":"UGP_AGENT_V1","host":"192.168.1.5","port":47615,"fingerprint":"ab","name":"PC"}"""
        assertEquals(FoundPc("192.168.42.10", 47615, "ab", "PC"), parseDiscoveryReply(reply, "192.168.42.10"))
        assertNull(parseDiscoveryReply(reply.replace("UGP_AGENT_V1", "other"), "192.168.42.10"))
        assertNull(parseDiscoveryReply("noise", "192.168.42.10"))
    }

    @Test
    fun picksTheAnswerWithTheSameFingerprint() {
        val pcs = listOf(FoundPc("10.0.0.2", 1, "aa11", "A"), FoundPc("10.0.0.3", 1, "bb22", "B"))
        assertEquals("10.0.0.3", pcs.withFingerprint("BB22")?.host)
        assertNull(pcs.withFingerprint("cc33"))
    }
}
