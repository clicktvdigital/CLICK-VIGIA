package com.voidnullvalue.icseelocal.discovery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanCameraScannerTest {

    private fun beacon(ip: String, tcp: Int = 0, rtsp: Int = 0, onvif: Int = 0, netip: Boolean = tcp > 0, mac: String = "") =
        DiscoveryBeacon(
            hostIp = ip, hostName = "", httpPort = 0, mac = mac, pid = "", serialNumber = "",
            sslPort = 0, tcpPort = tcp, udpPort = 0, version = "", rtspPort = rtsp, onvifPort = onvif, netip = netip,
        )

    @Test
    fun `rtsp reply needs a real RTSP status line`() {
        assertTrue(LanCameraScanner.looksLikeRtsp("RTSP/1.0 200 OK\r\nCSeq: 1\r\n\r\n"))
        assertTrue(LanCameraScanner.looksLikeRtsp("RTSP/1.0 401 Unauthorized\r\n"))
        assertFalse(LanCameraScanner.looksLikeRtsp("HTTP/1.1 400 Bad Request\r\n"))
        assertFalse(LanCameraScanner.looksLikeRtsp(""))
    }

    @Test
    fun `onvif reply must be an HTTP SOAP envelope`() {
        val ok = "HTTP/1.1 200 OK\r\nContent-Type: application/soap+xml\r\n\r\n" +
            "<SOAP-ENV:Envelope xmlns:tds=\"http://www.onvif.org/ver10/device/wsdl\"><tds:GetSystemDateAndTimeResponse/></SOAP-ENV:Envelope>"
        val fault = "HTTP/1.1 400 Bad Request\r\n\r\n<env:Envelope><env:Body><env:Fault>soap fault</env:Fault></env:Body></env:Envelope>"
        val router = "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\n\r\n<html>Router login</html>"
        assertTrue(LanCameraScanner.looksLikeOnvif(ok))
        assertTrue(LanCameraScanner.looksLikeOnvif(fault))
        assertFalse(LanCameraScanner.looksLikeOnvif(router))
        assertFalse(LanCameraScanner.looksLikeOnvif("RTSP/1.0 200 OK"))
    }

    @Test
    fun `xaddrs port is taken from the url that matches the sender`() {
        val match = "<d:ProbeMatch><d:XAddrs>http://192.168.1.100:8899/onvif/device_service http://[fe80::1]/onvif</d:XAddrs></d:ProbeMatch>"
        assertEquals(8899, LanCameraScanner.parseXAddrPort(match, "192.168.1.100"))
        assertEquals(80, LanCameraScanner.parseXAddrPort("<XAddrs>http://192.168.1.7/onvif/device_service</XAddrs>", "192.168.1.7"))
        assertNull(LanCameraScanner.parseXAddrPort("<XAddrs>http://192.168.1.8/x</XAddrs>", "192.168.1.7"))
    }

    @Test
    fun `merge keeps beacon metadata and unions ports`() {
        val udp = beacon("192.168.1.100", tcp = 34567, mac = "00:12:34:56:78:9a")
        val sweep = beacon("192.168.1.100", rtsp = 554, onvif = 8899, netip = false)
        val merged = LanCameraScanner.mergeBeacons(sweep, udp)
        assertEquals("00:12:34:56:78:9a", merged.mac)
        assertEquals(34567, merged.tcpPort)
        assertEquals(554, merged.rtspPort)
        assertEquals(8899, merged.onvifPort)
        assertTrue(merged.netip)
        assertEquals(listOf("NETIP 34567", "RTSP 554", "ONVIF 8899"), merged.serviceLabels)
    }

    @Test
    fun `rtsp-only host is not marked as NETIP`() {
        val merged = LanCameraScanner.mergeBeacons(beacon("192.168.1.9", rtsp = 554, netip = false), beacon("192.168.1.9", onvif = 80, netip = false))
        assertFalse(merged.netip)
        assertEquals(listOf("RTSP 554", "ONVIF 80"), merged.serviceLabels)
    }

    @Test
    fun `results are sorted numerically by ip`() {
        val sorted = LanCameraScanner.sortByIp(listOf(beacon("192.168.1.20"), beacon("192.168.1.3"), beacon("192.168.1.100")))
        assertEquals(listOf("192.168.1.3", "192.168.1.20", "192.168.1.100"), sorted.map { it.hostIp })
    }

    @Test
    fun `subnet of an IPv4 address`() {
        assertEquals("192.168.1", LanCameraScanner.subnetOf("192.168.1.37"))
        assertNull(LanCameraScanner.subnetOf("192.168.1"))
        assertNull(LanCameraScanner.subnetOf("300.1.1.1"))
        assertNull(LanCameraScanner.subnetOf("fe80::1"))
    }

    @Test
    fun `ws-discovery probe asks for network video transmitters`() {
        val msg = LanCameraScanner.wsProbeMessage("abc")
        assertTrue(msg.contains("uuid:abc"))
        assertTrue(msg.contains("NetworkVideoTransmitter"))
    }

    @Test
    fun `cleanHost always yields a clean IPv4`() {
        assertEquals("192.168.1.10", LanCameraScanner.cleanHost(" 192.168.001.010 "))
        assertEquals("192.168.1.10", LanCameraScanner.cleanHost("rtsp://admin:x@192.168.1.10:554/onvif1"))
        assertEquals("192.168.1.10", LanCameraScanner.cleanHost("http://192.168.1.10:8899/onvif/device_service"))
        assertEquals("192.168.1.10", LanCameraScanner.cleanHost("192.168.1.10:34567"))
        assertEquals("camara.local", LanCameraScanner.cleanHost(" camara.local "))
        assertTrue(LanCameraScanner.isIpv4("10.0.0.5"))
        assertFalse(LanCameraScanner.isIpv4("fe80::1"))
    }

    @Test
    fun `v380 needs 8800 open and a refused control port`() {
        val scanner = LanCameraScanner(CameraDiscoveryClient(), connectTimeoutMs = 500, readTimeoutMs = 500)
        java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1")).use { server ->
            assertTrue(scanner.isV380("127.0.0.1", server.localPort))
        }
        // Nothing listens on a freshly closed port.
        val closed = java.net.ServerSocket(0).use { it.localPort }
        assertFalse(scanner.isV380("127.0.0.1", closed))
    }

    @Test
    fun `v380-only host is labelled and flagged`() {
        val b = beacon("192.168.1.50").copy(v380Port = 8800, netip = false)
        assertTrue(b.v380Only)
        assertEquals(listOf("V380 8800"), b.serviceLabels)
        assertFalse(beacon("192.168.1.51", tcp = 34567).copy(v380Port = 8800).v380Only)
    }
}
