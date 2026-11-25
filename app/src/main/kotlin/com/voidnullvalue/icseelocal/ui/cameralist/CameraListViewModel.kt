package com.voidnullvalue.icseelocal.ui.cameralist

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voidnullvalue.icseelocal.discovery.AndroidMulticastLockController
import com.voidnullvalue.icseelocal.discovery.CameraDiscoveryClient
import com.voidnullvalue.icseelocal.discovery.DiscoveryBeacon
import com.voidnullvalue.icseelocal.discovery.LanCameraScanner
import android.content.Context
import android.net.ConnectivityManager
import java.net.Inet4Address
import java.net.NetworkInterface
import com.voidnullvalue.icseelocal.model.CameraDescriptor
import com.voidnullvalue.icseelocal.storage.CameraStore
import com.voidnullvalue.icseelocal.storage.CameraThumbStore
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** List-row thumbnail; [generation] forces UI reload when the same path is overwritten. */
data class CameraListThumb(
    val path: String,
    val modifiedMs: Long,
    val generation: Long,
)

class CameraListViewModel(application: Application) : AndroidViewModel(application) {
    private val store = CameraStore(application)
    private val cameraThumbs = CameraThumbStore(application)
    private val discoveryClient = CameraDiscoveryClient(multicastLock = AndroidMulticastLockController(application))
    private val lanScanner = LanCameraScanner(discoveryClient)

    /** Progress of the automatic LAN scan (null when idle). */
    val scanProgress: StateFlow<LanCameraScanner.Progress?> = lanScanner.progress

    private val _scanMessage = MutableStateFlow<String?>(null)
    val scanMessage: StateFlow<String?> = _scanMessage.asStateFlow()

    val savedCameras: StateFlow<List<CameraDescriptor>> = store.cameras
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _discovered = MutableStateFlow<List<DiscoveryBeacon>>(emptyList())

    // Cameras already saved must never also appear in "Encontrada en la red local" --
    // both lists render in the same LazyColumn keyed by the same identity
    // (beacon.identityKey == CameraDescriptor.id), and Compose crashes on a
    // duplicate key across items() calls in one scope.
    val discovered: StateFlow<List<DiscoveryBeacon>> = combine(_discovered, savedCameras) { beacons, saved ->
        val savedIds = saved.map { it.id }.toSet()
        beacons.filterNot { it.identityKey in savedIds }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _discovering = MutableStateFlow(false)
    val discovering: StateFlow<Boolean> = _discovering.asStateFlow()

    private val _onlineCameras = MutableStateFlow<Set<String>>(emptySet())
    val onlineCameras: StateFlow<Set<String>> = _onlineCameras.asStateFlow()

    private val _previewThumbs = MutableStateFlow<Map<String, CameraListThumb>>(emptyMap())
    val previewThumbs: StateFlow<Map<String, CameraListThumb>> = _previewThumbs.asStateFlow()

    private var onlineProbeJob: Job? = null

    init {
        viewModelScope.launch {
            var seenRealList = false
            savedCameras.collect { cameras ->
                refreshPreviews(cameras)
                // stateIn replays emptyList() before DataStore emits. Skip that
                // placeholder so we don't mark every camera offline, then never
                // probe again.
                val placeholder = !seenRealList && cameras.isEmpty()
                seenRealList = true
                if (!placeholder) startOnlineProbe(cameras)
            }
        }
        // LiveControl writes thumbs on leave / while streaming — refresh list rows.
        viewModelScope.launch {
            CameraThumbStore.generation.collect {
                refreshPreviews(savedCameras.value)
            }
        }
    }

    /**
     * Automatic scan of the network this phone/TV is on: NETIP beacon, ONVIF
     * WS-Discovery and a sweep of 34567 / 554 / 80 / 8080 / 8899 over the
     * device's own `/24`. Falls back to the plain NETIP beacon when no IPv4 LAN
     * is found (e.g. mobile data only).
     */
    fun refreshDiscovery() {
        if (_discovering.value) return
        val subnet = localSubnet()
        val savedIps = savedCameras.value.map { it.host }.toSet()
        if (subnet == null) {
            runScan("Sin red IPv4 local detectada; solo aviso NETIP") { discoveryClient.discoverOnce() }
        } else {
            runScan("Red $subnet.0/24 revisada") { lanScanner.scan(subnet, skipHosts = savedIps) }
        }
    }

    /** First three octets of the active Wi-Fi/Ethernet IPv4 address, or null. */
    private fun localSubnet(): String? {
        // 1) Active network (Wi-Fi on the phone, Ethernet on most TV boxes), IPv4 only.
        val active = runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.getLinkProperties(cm.activeNetwork)?.linkAddresses?.map { it.address }
                ?.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()
        // 2) Any other up interface with a private IPv4 (e.g. Wi-Fi while mobile data is the default).
        val any = active ?: runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()
        return any?.let { LanCameraScanner.subnetOf(it) }
    }

    /** Subnet of the device itself, to prefill the manual (VPN) sweep field. */
    fun deviceSubnet(): String = localSubnet() ?: ""

    /**
     * Broadcast discovery can't cross a routed VPN (WireGuard). This sweeps a
     * `/24` with unicast TCP knocks instead, which does. [prefix] is the first
     * three octets, e.g. "192.168.88".
     */
    /**
     * Manual IPv4 target: three octets ("192.168.1") sweeps that `/24`; a full IPv4
     * ("192.168.1.10", also pasted as "rtsp://…" or with ":port") probes only that host.
     */
    fun sweepSubnet(prefix: String) {
        if (_discovering.value) return
        val raw = prefix.trim().removeSuffix(".")
        val host = LanCameraScanner.cleanHost(raw)
        val (subnet, range) = when {
            raw.matches(Regex("""\d{1,3}\.\d{1,3}\.\d{1,3}""")) &&
                LanCameraScanner.subnetOf("$raw.1") != null -> LanCameraScanner.subnetOf("$raw.1")!! to 1..254
            LanCameraScanner.isIpv4(host) -> {
                val last = host.substringAfterLast('.').toInt()
                LanCameraScanner.subnetOf(host)!! to last..last
            }
            else -> {
                _scanMessage.value = "Escribe una IPv4 (192.168.1.10) o tres octetos (192.168.1)."
                return
            }
        }
        // Saved cameras are filtered out of the discovered list anyway; probing them is wasted traffic.
        val savedIps = savedCameras.value.map { it.host }.toSet()
        runScan("Red $subnet revisada") { lanScanner.scanSubnets(listOf(subnet), savedIps, range, fullPorts = true) }
    }

    /**
     * "Escaneo ampliado": the device's own IPv4 `/24` plus the usual router subnets,
     * NETIP 34567 + RTSP 554 only, to find cameras with a fixed IP wired behind a
     * Wi-Fi repeater. Strictly IPv4; IPv6 routes the repeater announces are ignored.
     */
    fun scanExtended() {
        if (_discovering.value) return
        val subnets = (listOfNotNull(localSubnet()) + LanCameraScanner.COMMON_SUBNETS).distinct()
        val savedIps = savedCameras.value.map { it.host }.toSet()
        runScan("Escaneo ampliado de ${subnets.size} subredes IPv4") {
            lanScanner.scanSubnets(subnets, savedIps, fullPorts = false)
        }
    }

    private fun runScan(label: String, block: suspend () -> List<DiscoveryBeacon>) {
        viewModelScope.launch {
            _discovering.value = true
            _scanMessage.value = null
            val partialJob = launch { lanScanner.partial.collect { _discovered.value = it } }
            try {
                _discovered.value = block()
                _scanMessage.value = "$label: ${_discovered.value.size} dispositivo(s) con cámara."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _scanMessage.value = "El escaneo se interrumpió: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                partialJob.cancel()
                _discovering.value = false
            }
        }
    }

    /** First three octets of an already-saved camera, to prefill the sweep field. */
    fun suggestedSubnet(): String =
        savedCameras.value.firstOrNull()?.host?.substringBeforeLast('.', "")?.takeIf { it.count { c -> c == '.' } == 2 }
            ?: deviceSubnet()

    fun refreshPreviews() {
        viewModelScope.launch { refreshPreviews(savedCameras.value) }
    }

    private suspend fun refreshPreviews(cameras: List<CameraDescriptor>) {
        _previewThumbs.value = buildMap {
            cameras.forEach { cam ->
                val file = cameraThumbs.fileFor(cam.id).takeIf { it.exists() && it.length() > 0L }
                    ?: return@forEach
                put(
                    cam.id,
                    CameraListThumb(
                        path = file.absolutePath,
                        modifiedMs = file.lastModified(),
                        generation = CameraThumbStore.generation.value,
                    ),
                )
            }
        }
    }

    private fun startOnlineProbe(cameras: List<CameraDescriptor>) {
        onlineProbeJob?.cancel()
        onlineProbeJob = viewModelScope.launch {
            _onlineCameras.value = probeReachable(cameras)
        }
    }

    fun checkOnlineStatus() {
        val cameras = savedCameras.value
        if (cameras.isEmpty()) return
        startOnlineProbe(cameras)
    }

    private suspend fun probeReachable(cameras: List<CameraDescriptor>): Set<String> {
        if (cameras.isEmpty()) return emptySet()
        return coroutineScope {
            cameras.map { cam ->
                async(Dispatchers.IO) {
                    try {
                        if (discoveryClient.isReachable(cam.host, cam.dvripPort)) cam.id else null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
            }.awaitAll().filterNotNull().toSet()
        }
    }

    fun deleteCamera(id: String) {
        viewModelScope.launch { store.delete(id) }
    }
}
