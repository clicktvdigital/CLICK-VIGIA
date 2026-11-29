package com.voidnullvalue.icseelocal.screenlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenLinkProtocolTest {
    @Test
    fun `message round-trips as one json line`() {
        val m = LinkMessage(code = "4821", cmd = LinkCommand.OPEN, host = "10.0.0.5", channel = 1)
        val line = ScreenLinkProtocol.encode(m)
        assertFalse(line.contains('\n'))
        assertEquals(m, ScreenLinkProtocol.decodeMessage(line))
    }

    @Test
    fun `garbage and oversized lines are rejected`() {
        assertNull(ScreenLinkProtocol.decodeMessage("not json"))
        assertNull(ScreenLinkProtocol.decodeMessage("{\"cmd\":\"x\"}"))
        assertNull(ScreenLinkProtocol.decodeMessage("x".repeat(ScreenLinkProtocol.MAX_LINE + 1)))
    }

    @Test
    fun `code must be exactly four digits`() {
        assertTrue(ScreenLinkProtocol.isValidCode("0042"))
        assertFalse(ScreenLinkProtocol.isValidCode("042"))
        assertFalse(ScreenLinkProtocol.isValidCode("12a4"))
        assertFalse(ScreenLinkProtocol.isValidCode(null))
    }

    @Test
    fun `reply decodes and tolerates null`() {
        val r = ScreenLinkProtocol.decodeReply(ScreenLinkProtocol.encode(LinkReply(true, "ok", "TV")))
        assertEquals(LinkReply(true, "ok", "TV"), r)
        assertNull(ScreenLinkProtocol.decodeReply(null))
    }
}
