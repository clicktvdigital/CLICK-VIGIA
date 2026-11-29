package com.voidnullvalue.icseelocal.discovery

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Automatic, local-only camera scan for one `/24`:
 *
 * 1. NETIP/Sofia UDP beacon (port 34569) via [CameraDiscoveryClient.discoverOnce].
 * 2. ONVIF WS-Discovery multicast probe (239.255.255.250:3702).
 * 3. Unicast sweep of every host on the usual camera ports:
 *    34567 (NETIP, non-authenticating 1010 negotiate), 554 (RTSP `OPTIONS`),
 *    80 / 8080 / 8899 (ONVIF SOAP `GetSystemDateAndTime`, no credentials).
 *
 * Every positive result must be a real protocol reply -- a bare TCP connect never
 * counts, because some routers/VPN endpoints ACK every port of the subnet. Nothing
 * here authenticates, so a scan can never trip a camera's login lockout, and no
 * traffic leaves the local network.
 */
class LanCameraScanner(
    private val netipClient: CameraDiscoveryClient,
    private val connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = READ_TIMEOUT_MS,
) {
    data class Progress(val done: Int, val total: Int)

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()

    private val _partial = MutableStateFlow<List<DiscoveryBeacon>>(emptyList())
    /** Results so far, updated while the sweep runs so the UI can list cameras as they appear. */
    val partial: StateFlow<List<DiscoveryBeacon>> = _partial.asStateFlow()

    suspend fun scan(
        subnetPrefix: String,
        skipHosts: Set<String> = emptySet(),
        hostRange: IntRange = 1..254,
    ): List<DiscoveryBeacon> = scanSubnets(listOf(subnetPrefix), skipHosts, hostRange, fullPorts = true)

    /**
     * IPv4-only sweep of several `/24`s. [fullPorts] = false probes only NETIP 34567
     * and RTSP 554 (the "escaneo ampliado" over common subnets, to find cameras with a
     * static IP wired behind a repeater). The NETIP broadcast beacon and WS-Discovery
     * run once regardless and also reveal cameras sitting on another subnet.
     */
    suspend fun scanSubnets(
        subnetPrefixes: List<String>,
        skipHosts: Set<String> = emptySet(),
        hostRange: IntRange = 1..254,
        fullPorts: Boolean = true,
    ): List<DiscoveryBeacon> = withContext(Dispatchers.IO) {
        val hosts = ConcurrentHashMap<String, DiscoveryBeacon>()
        _partial.value = emptyList()
        fun publish(b: DiscoveryBeacon) {
            hosts.merge(b.hostIp, b) { old, new -> mergeBeacons(old, new) }
            _partial.value = sortByIp(hosts.values)
        }
        try {
            coroutineScope {
                val beacon = async { runCatching { netipClient.discoverOnce() }.getOrDefault(emptyList()) }
                val wsd = async { runCatching { wsDiscovery() }.getOrDefault(emptyList()) }

                val targets = subnetPrefixes.distinct().flatMap { prefix -> hostRange.map { "$prefix.$it" } }
                    .filterNot { it in skipHosts }
                val total = targets.size
                val done = AtomicInteger(0)
                _progress.value = Progress(0, total)
                val gate = Semaphore(SCAN_CONCURRENCY)
                targets.map { ip ->
                    async {
                        gate.withPermit {
                            if (currentCoroutineContext().isActive) probeHost(ip, fullPorts)?.let(::publish)
                        }
                        _progress.value = Progress(done.incrementAndGet(), total)
                    }
                }.awaitAll()

                beacon.await().filter { it.hostIp !in skipHosts }.forEach(::publish)
                wsd.await().filter { it.hostIp !in skipHosts }.forEach(::publish)
            }
        } finally {
            _progress.value = null
        }
        sortByIp(hosts.values)
    }

    /** Probes the usual camera ports of one host in parallel; null when nothing camera-like answers. */
    private suspend fun probeHost(ip: String, fullPorts: Boolean = true): DiscoveryBeacon? = coroutineScope {
        val netip = async { isNetip(ip, NETIP_PORT) }
        val rtsp = async { isRtsp(ip, RTSP_PORT) }
        val onvif = (if (fullPorts) ONVIF_PORTS else emptyList()).map { port -> async { if (isOnvif(ip, port)) port else 0 } }
        val v380 = async { isV380(ip, V380_PORT) }
        val hasNetip = netip.await()
        val hasRtsp = rtsp.await()
        val onvifPort = onvif.awaitAll().firstOrNull { it > 0 } ?: 0
        val hasV380 = v380.await()
        // Routers/repeaters only answer plain HTTP: no camera protocol, so they never get here.
        if (!hasNetip && !hasRtsp && onvifPort == 0 && !hasV380) return@coroutineScope null
        DiscoveryBeacon(
            hostIp = ip, hostName = "", httpPort = 0, mac = "", pid = "", serialNumber = "",
            sslPort = 0, tcpPort = if (hasNetip) NETIP_PORT else 0, udpPort = 0, version = "",
            rtspPort = if (hasRtsp) RTSP_PORT else 0,
            onvifPort = onvifPort,
            netip = hasNetip,
            v380Port = if (hasV380) V380_PORT else 0,
        )
    }

    /**
     * V380's 8800 protocol is not documented here, so an open 8800 only counts if the
     * same host REFUSES a port that is never served ([CATCH_ALL_PROBE_PORT]): routers and
     * VPN endpoints that accept every port are filtered out that way.
     */
    internal fun isV380(ip: String, port: Int): Boolean =
        tcpOpenTolerant(ip, port) && !tcpOpen(ip, CATCH_ALL_PROBE_PORT)

    /**
     * V380 cameras often sit behind a Wi-Fi repeater (extra hop, latency spikes of
     * ~300 ms, a few % loss). Give 8800 a longer timeout and one retry so a single
     * lost SYN does not hide the camera; the catch-all guard keeps the fast timeout.
     */
    private fun tcpOpenTolerant(ip: String, port: Int): Boolean {
        val timeout = maxOf(connectTimeoutMs, V380_CONNECT_TIMEOUT_MS)
        repeat(V380_CONNECT_ATTEMPTS) {
            val ok = runCatching {
                Socket().use { it.connect(InetSocketAddress(ip, port), timeout); true }
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    private fun tcpOpen(ip: String, port: Int): Boolean = runCatching {
        Socket().use { it.connect(InetSocketAddress(ip, port), connectTimeoutMs); true }
    }.getOrDefault(false)

    private fun isNetip(ip: String, port: Int): Boolean = netipClient.isReachable(ip, port)

    /** True when [ip]:[port] answers an unauthenticated `OPTIONS` with an `RTSP/1.0` status line. */
    internal fun isRtsp(ip: String, port: Int): Boolean = exchange(
        ip, port,
        "OPTIONS rtsp://$ip:$port/ RTSP/1.0\r\nCSeq: 1\r\nUser-Agent: ClickVigia\r\n\r\n",
        stopAtHeaderEnd = true,
    )?.let { looksLikeRtsp(it) } ?: false

    /** True when [ip]:[port] answers an ONVIF device-service SOAP call (a SOAP fault still proves ONVIF). */
    internal fun isOnvif(ip: String, port: Int): Boolean {
        val body = ONVIF_SYSTEM_TIME_BODY
        val req = "POST /onvif/device_service HTTP/1.1\r\n" +
            "Host: $ip:$port\r\n" +
            "Content-Type: application/soap+xml; charset=utf-8\r\n" +
            "Content-Length: ${body.toByteArray(StandardCharsets.UTF_8).size}\r\n" +
            "Connection: close\r\n\r\n" + body
        return exchange(ip, port, req)?.let { looksLikeOnvif(it) } ?: false
    }

    private fun exchange(ip: String, port: Int, request: String, stopAtHeaderEnd: Boolean = false): String? = runCatching {
        Socket().use { s ->
            s.connect(InetSocketAddress(ip, port), connectTimeoutMs)
            s.soTimeout = readTimeoutMs
            s.getOutputStream().apply { write(request.toByteArray(StandardCharsets.UTF_8)); flush() }
            val buf = ByteArray(MAX_REPLY_BYTES)
            val ins = s.getInputStream()
            var read = 0
            while (read < buf.size) {
                val n = try { ins.read(buf, read, buf.size - read) } catch (_: SocketTimeoutException) { -1 }
                if (n <= 0) break
                read += n
                // RTSP keeps the socket open: stop as soon as the response head is complete.
                if (stopAtHeaderEnd && String(buf, 0, read, StandardCharsets.ISO_8859_1).contains("\r\n\r\n")) break
            }
            if (read == 0) null else String(buf, 0, read, StandardCharsets.ISO_8859_1)
        }
    }.getOrNull()

    /** ONVIF WS-Discovery: one multicast Probe, then listen for ProbeMatches during a short window. */
    private suspend fun wsDiscovery(): List<DiscoveryBeacon> = withContext(Dispatchers.IO) {
        val found = linkedMapOf<String, DiscoveryBeacon>()
        DatagramSocket(null).use { socket ->
            socket.reuseAddress = true
            socket.soTimeout = 400
            socket.bind(InetSocketAddress(0))
            val msg = wsProbeMessage(UUID.randomUUID().toString()).toByteArray(StandardCharsets.UTF_8)
            socket.send(DatagramPacket(msg, msg.size, InetAddress.getByName(WSD_ADDRESS), WSD_PORT))
            val deadline = System.currentTimeMillis() + WSD_WINDOW_MS
            val buf = ByteArray(16 * 1024)
            while (currentCoroutineContext().isActive && System.currentTimeMillis() < deadline) {
                try {
                    val p = DatagramPacket(buf, buf.size)
                    socket.receive(p)
                    val text = String(p.data, p.offset, p.length, StandardCharsets.UTF_8)
                    // IPv4 only: repeaters often answer over IPv6 link-local, which the
                    // camera connection never uses.
                    val sender = p.address as? Inet4Address ?: continue
                    val ip = sender.hostAddress ?: continue
                    if (!text.contains("ProbeMatch")) continue
                    val port = parseXAddrPort(text, ip) ?: 80
                    found[ip] = DiscoveryBeacon(
                        hostIp = ip, hostName = "", httpPort = 0, mac = "", pid = "", serialNumber = "",
                        sslPort = 0, tcpPort = 0, udpPort = 0, version = "", onvifPort = port, netip = false,
                    )
                } catch (_: SocketTimeoutException) {
                    // keep listening until the window closes
                } catch (e: CancellationException) {
                    throw e
                }
            }
        }
        found.values.toList()
    }

    companion object {
        const val NETIP_PORT = 34567
        const val RTSP_PORT = 554
        const val V380_PORT = 8800
        private const val CATCH_ALL_PROBE_PORT = 1
        val ONVIF_PORTS = listOf(80, 8080, 8899)

        private const val SCAN_CONCURRENCY = 48
        private const val CONNECT_TIMEOUT_MS = 700
        private const val V380_CONNECT_TIMEOUT_MS = 1_500
        private const val V380_CONNECT_ATTEMPTS = 2
        private const val READ_TIMEOUT_MS = 1500
        private const val MAX_REPLY_BYTES = 2048
        private const val WSD_ADDRESS = "239.255.255.250"
        private const val WSD_PORT = 3702
        private const val WSD_WINDOW_MS = 3000L

        private const val ONVIF_SYSTEM_TIME_BODY =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<s:Envelope xmlns:s=\"http://www.w3.org/2003/05/soap-envelope\">" +
                "<s:Body xmlns:tds=\"http://www.onvif.org/ver10/device/wsdl\">" +
                "<tds:GetSystemDateAndTime/></s:Body></s:Envelope>"

        internal fun looksLikeRtsp(reply: String): Boolean = reply.startsWith("RTSP/1.")

        internal fun looksLikeOnvif(reply: String): Boolean {
            if (!reply.startsWith("HTTP/1.")) return false
            val lower = reply.lowercase()
            return lower.contains("envelope") &&
                (lower.contains("onvif.org") || lower.contains("getsystemdateandtime") || lower.contains("soap"))
        }

        internal fun wsProbeMessage(messageId: String): String =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<e:Envelope xmlns:e=\"http://www.w3.org/2003/05/soap-envelope\" " +
                "xmlns:w=\"http://schemas.xmlsoap.org/ws/2004/08/addressing\" " +
                "xmlns:d=\"http://schemas.xmlsoap.org/ws/2005/04/discovery\" " +
                "xmlns:dn=\"http://www.onvif.org/ver10/network/wsdl\">" +
                "<e:Header><w:MessageID>uuid:$messageId</w:MessageID>" +
                "<w:To e:mustUnderstand=\"true\">urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To>" +
                "<w:Action e:mustUnderstand=\"true\">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action>" +
                "</e:Header><e:Body><d:Probe><d:Types>dn:NetworkVideoTransmitter</d:Types></d:Probe></e:Body></e:Envelope>"

        /** Port of the first XAddrs URL that points at [ip]; null if none (caller defaults to 80). */
        internal fun parseXAddrPort(probeMatch: String, ip: String): Int? {
            val xaddrs = Regex("<[^>]*XAddrs>([^<]+)</").find(probeMatch)?.groupValues?.get(1) ?: return null
            return xaddrs.trim().split(Regex("\\s+")).mapNotNull { runCatching { URI(it) }.getOrNull() }
                .firstOrNull { it.host == ip }
                ?.let { uri -> if (uri.port > 0) uri.port else 80 }
        }

        /** Combines two findings for the same IP: NETIP beacon metadata wins, ports are unioned. */
        internal fun mergeBeacons(a: DiscoveryBeacon, b: DiscoveryBeacon): DiscoveryBeacon {
            val rich = if (a.mac.isNotBlank() || a.serialNumber.isNotBlank()) a else if (b.mac.isNotBlank() || b.serialNumber.isNotBlank()) b else a
            return rich.copy(
                hostName = rich.hostName.ifBlank { a.hostName.ifBlank { b.hostName } },
                tcpPort = maxOf(a.tcpPort, b.tcpPort),
                rtspPort = maxOf(a.rtspPort, b.rtspPort),
                onvifPort = if (a.onvifPort > 0) a.onvifPort else b.onvifPort,
                v380Port = maxOf(a.v380Port, b.v380Port),
                netip = (a.netip && a.tcpPort > 0) || (b.netip && b.tcpPort > 0),
            )
        }

        internal fun sortByIp(values: Collection<DiscoveryBeacon>): List<DiscoveryBeacon> =
            values.sortedBy { b -> b.hostIp.split('.').map { it.toIntOrNull() ?: 0 }.fold(0L) { acc, o -> acc * 256 + o } }

        /**
         * Common home/ISP router subnets for the extended IPv4 scan (cameras with a fixed
         * IP wired behind a repeater). The device's own subnet is added by the caller.
         */
        val COMMON_SUBNETS = listOf(
            "192.168.0", "192.168.1", "192.168.2", "192.168.8", "192.168.10",
            "192.168.18", "192.168.31", "192.168.88", "192.168.100", "10.0.0",
        )

        /**
         * Normalises what a user (or a scan) gives as a camera address to a clean
         * IPv4: trims, drops `scheme://`, `user:pass@`, path and `:port`, and removes
         * leading zeros (`192.168.001.010` -> `192.168.1.10`). Anything that is not a
         * dotted IPv4 (a hostname) is returned trimmed, unchanged.
         */
        fun cleanHost(input: String): String {
            var h = input.trim()
            h = h.substringAfter("://", h)
            h = h.substringAfterLast('@')
            h = h.substringBefore('/').substringBefore('?').substringBefore('#')
            val v4 = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})(:\d+)?$""").find(h)
            if (v4 != null) {
                val octets = v4.groupValues.subList(1, 5).map { it.toInt() }
                if (octets.all { it in 0..255 }) return octets.joinToString(".")
            }
            return h.removePrefix("[").removeSuffix("]").trim()
        }

        /** True for a dotted-quad IPv4 literal. */
        fun isIpv4(host: String): Boolean = subnetOf(host) != null

        /** "192.168.1.37" -> "192.168.1"; null when [ip] is not a dotted IPv4. */
        fun subnetOf(ip: String): String? {
            val parts = ip.split('.')
            if (parts.size != 4 || parts.any { (it.toIntOrNull() ?: -1) !in 0..255 }) return null
            return parts.take(3).joinToString(".")
        }
    }
}
