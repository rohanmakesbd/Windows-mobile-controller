package com.universalgamepad.app.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {

    @Test
    fun `phone input from the pc is read exactly as rust writes it`() {
        val line = """{"t":"phone_input","events":[{"k":"gesture","x0":0.5,"y0":0.25,"x1":0.5,"y1":0.25,"ms":90},""" +
            """{"k":"text","text":"ক"},{"k":"key","key":"back"}]}"""
        assertEquals(
            ServerMsg.PhoneInput(
                listOf(
                    PhoneEvent.Gesture(0.5f, 0.25f, 0.5f, 0.25f, 90),
                    PhoneEvent.Text("ক"),
                    PhoneEvent.Key("back"),
                ),
            ),
            decodeServerMsg(line),
        )
    }

    @Test
    fun `button message round trips through json exactly like the rust wire format`() {
        val m = ClientMsg.Button(seq = 7, action = "JUMP", state = ButtonState.PRESS)
        val line = encode(m)
        assertTrue(line.endsWith("\n"))
        // The tag field and snake_case names must match crates/protocol/src/lib.rs byte for byte.
        assertTrue(line.contains("\"t\":\"button\""))
        assertTrue(line.contains("\"state\":\"press\""))
        assertEquals(m, decodeClientMsg(line))
    }

    @Test
    fun `axis message round trips`() {
        val m = ClientMsg.Axis(seq = 8, action = "MOVE", x = 0.5f, y = -1.0f)
        assertEquals(m, decodeClientMsg(encode(m)))
    }

    @Test
    fun `hello message encodes expected field names`() {
        val m = ClientMsg.Hello(
            protocolVersion = PROTOCOL_VERSION,
            deviceId = "phone1",
            deviceName = "My Phone",
            secret = "tok123",
        )
        val line = encode(m)
        assertTrue(line.contains("\"t\":\"hello\""))
        assertTrue(line.contains("\"protocol_version\":1"))
        assertTrue(line.contains("\"device_id\":\"phone1\""))
        assertTrue(line.contains("\"device_name\":\"My Phone\""))
        assertEquals(m, decodeClientMsg(line))
    }

    @Test
    fun `server hello_ack decodes with device secret`() {
        val json = """{"t":"hello_ack","accepted":true,"protocol_version":1,"reason":null,"session_id":"abc123","server_name":"Test PC","device_secret":"sek"}"""
        val msg = decodeServerMsg(json)
        val ack = msg as ServerMsg.HelloAck
        assertTrue(ack.accepted)
        assertEquals("Test PC", ack.serverName)
        assertEquals("sek", ack.deviceSecret)
    }

    @Test
    fun `server status decodes with profiles`() {
        val json = """{"t":"status","active_game":"demo.exe","active_profile":"demo","profiles":[{"profile_id":"demo","game_name":"Demo","input_mode":"keyboard_mouse","confidence":"verified","actions":[{"id":"JUMP","display_name":"Jump","control_type":"button"}]}],"input_enabled":true}"""
        val status = decodeServerMsg(json) as ServerMsg.Status
        assertEquals("demo.exe", status.activeGame)
        assertEquals(1, status.profiles.size)
        assertEquals("JUMP", status.profiles[0].actions[0].id)
    }

    @Test
    fun `rejects garbage and oversize lines`() {
        try {
            decodeClientMsg("not json")
            org.junit.Assert.fail("expected ProtocolError.Malformed")
        } catch (e: ProtocolError.Malformed) {
            // expected
        }
        val big = "x".repeat(MAX_LINE_BYTES + 1)
        try {
            decodeClientMsg(big)
            org.junit.Assert.fail("expected ProtocolError.TooLong")
        } catch (e: ProtocolError.TooLong) {
            // expected
        }
    }

    @Test
    fun `seq guard drops replays exactly like the rust SeqGuard`() {
        val g = SeqGuard()
        assertTrue(g.accept(1))
        assertTrue(g.accept(5))
        assertFalse(g.accept(5))
        assertFalse(g.accept(3))
        assertTrue(g.accept(6))
    }

    @Test
    fun `version negotiation matches rust check_version`() {
        assertTrue(checkVersion(1))
        assertFalse(checkVersion(0))
        assertFalse(checkVersion(PROTOCOL_VERSION + 1))
    }

    @Test
    fun `client msg seq extraction matches rust ClientMsg seq`() {
        assertNull(ClientMsg.Hello(1, "a", "b", "c").seq())
        assertNull(ClientMsg.Bye.seq())
        assertEquals(5L, ClientMsg.Button(5, "JUMP", ButtonState.PRESS).seq())
        assertEquals(9L, ClientMsg.GetStatus(9).seq())
    }
}
