package com.voidnullvalue.icseelocal.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RtspGenericCandidatesTest {

    @Test
    fun `generic candidates use standard userinfo and encode credentials`() {
        val urls = RtspUrlBuilder.genericCandidates("192.168.1.100", 554, "admin", "p@ss word", channel = 1, mainStream = true)
        assertEquals("rtsp://admin:p%40ss%20word@192.168.1.100:554/onvif1", urls.first())
        assertTrue("rtsp://admin:p%40ss%20word@192.168.1.100:554/Streaming/Channels/101" in urls)
        assertTrue("rtsp://admin:p%40ss%20word@192.168.1.100:554/cam/realmonitor?channel=1&subtype=0" in urls)
    }

    @Test
    fun `sub stream candidates and anonymous access`() {
        val urls = RtspUrlBuilder.genericCandidates("192.168.1.100", 554, "", "", channel = 1, mainStream = false)
        assertTrue("rtsp://192.168.1.100:554/12" in urls)
        assertTrue("rtsp://192.168.1.100:554/onvif2" in urls)
        assertTrue("rtsp://192.168.1.100:554/live/ch00_1" in urls)
    }
}
