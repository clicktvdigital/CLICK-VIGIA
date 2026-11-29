package com.voidnullvalue.icseelocal.screenlink

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Phone side of "Enviar a pantalla": finds TVs running CLICK VIGÍA on the LAN and
 * sends them one-line commands. Short timeouts keep the remote responsive.
 */
class ScreenLinkSender(context: Context) {
    private val appContext = context.applicationContext
    private val nsd = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val prefs = appContext.getSharedPreferences("screen_link", Context.MODE_PRIVATE)

    private val _targets = MutableStateFlow<List<LinkTarget>>(emptyList())
    val targets: StateFlow<List<LinkTarget>> = _targets.asStateFlow()
    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private var discovery: NsdManager.DiscoveryListener? = null

    fun startDiscovery() {
        val mgr = nsd ?: return
        if (discovery != null) return
        _targets.value = emptyList()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) { _searching.value = true }
            override fun onDiscoveryStopped(serviceType: String) { _searching.value = false }
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { _searching.value = false }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onServiceLost(info: NsdServiceInfo) {
                _targets.value = _targets.value.filterNot { it.name == info.serviceName }
            }
            override fun onServiceFound(info: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                runCatching {
                    mgr.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val host = hostOf(info) ?: return
                            val t = LinkTarget(info.serviceName, host, info.port)
                            _targets.value = (_targets.value.filterNot { it.name == t.name } + t).sortedBy { it.name }
                        }
                    })
                }
            }
        }
        discovery = listener
        runCatching { mgr.discoverServices(ScreenLinkProtocol.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { discovery = null }
    }

    fun stopDiscovery() {
        discovery?.let { runCatching { nsd?.stopServiceDiscovery(it) } }
        discovery = null
        _searching.value = false
    }

    fun savedCode(target: LinkTarget): String? = prefs.getString("code:" + target.name, null)
    fun saveCode(target: LinkTarget, code: String) = prefs.edit().putString("code:" + target.name, code).apply()
    fun forgetCode(target: LinkTarget) = prefs.edit().remove("code:" + target.name).apply()

    suspend fun send(target: LinkTarget, message: LinkMessage): LinkReply = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress(target.host, target.port), CONNECT_TIMEOUT_MS)
                s.soTimeout = READ_TIMEOUT_MS
                val w = s.getOutputStream().bufferedWriter(Charsets.UTF_8)
                w.write(ScreenLinkProtocol.encode(message)); w.write("\n"); w.flush()
                ScreenLinkProtocol.decodeReply(s.getInputStream().bufferedReader(Charsets.UTF_8).readLine())
                    ?: LinkReply(false, "La TV no respondió. ¿Sigue abierta Click Vigía en la TV?")
            }
        }.getOrElse { LinkReply(false, "No se pudo conectar con la TV. Abre Click Vigía en la TV y usa la misma red Wi-Fi.") }
    }

    private fun hostOf(info: NsdServiceInfo): String? {
        val addr = if (Build.VERSION.SDK_INT >= 34) {
            info.hostAddresses.firstOrNull { it is Inet4Address }
        } else {
            @Suppress("DEPRECATION")
            info.host
        }
        return (addr as? Inet4Address)?.hostAddress
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 2_000
        private const val READ_TIMEOUT_MS = 4_000
    }
}
