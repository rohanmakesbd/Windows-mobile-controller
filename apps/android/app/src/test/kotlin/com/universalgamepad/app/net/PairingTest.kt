package com.universalgamepad.app.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PairingTest {

    @Test
    fun `pairing uri round trips including a name needing percent-encoding`() {
        val p = PairingInfo(
            host = "192.168.0.5",
            port = 47615,
            fingerprint = "ab12",
            token = "tok123",
            name = "My PC & Co",
        )
        val uri = p.toUri()
        assertEquals(p, PairingInfo.parse(uri))
    }

    @Test
    fun `rejects a uri with the wrong scheme`() {
        assertNull(PairingInfo.parse("http://x"))
    }

    @Test
    fun `rejects a uri missing required query params`() {
        assertNull(PairingInfo.parse("ugp://host:1234?name=x"))
    }

    @Test
    fun `parses a real looking qr payload`() {
        val info = PairingInfo.parse("ugp://192.168.1.42:47615?fp=deadbeef&tok=abc123&name=Living%20Room%20PC")
        assertEquals("192.168.1.42", info?.host)
        assertEquals(47615, info?.port)
        assertEquals("deadbeef", info?.fingerprint)
        assertEquals("abc123", info?.token)
        assertEquals("Living Room PC", info?.name)
    }
}
