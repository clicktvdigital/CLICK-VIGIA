package com.voidnullvalue.icseelocal.video

import org.junit.Assert.assertEquals
import org.junit.Test

/** App UID byte deltas are LAN+Internet traffic, not ISP speed or camera-only bitrate. */
class TrafficRateTest {
    @Test fun bytesToBitsPerSecond() {
        assertEquals(8_000_000L, calculateObservedBps(0L, 1_000_000L, 1000L))
        assertEquals(16_000_000L, calculateObservedBps(0L, 1_000_000L, 500L))
        assertEquals(0L, calculateObservedBps(1000L, 1000L, 1000L))
    }

    @Test fun unsupportedCountersAndResetDoNotClaimValidTraffic() {
        assertEquals(-1L, calculateObservedBps(-1L, 9999L, 1000L))
        assertEquals(-1L, calculateObservedBps(9999L, 1L, 1000L))
        assertEquals(-1L, calculateObservedBps(100L, 200L, 0L))
    }
}
