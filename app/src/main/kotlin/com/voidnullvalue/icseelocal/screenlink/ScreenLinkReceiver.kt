package com.voidnullvalue.icseelocal.screenlink

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom

/**
 * TV side of "Enviar a pantalla". Runs only while CLICK VIGÍA is in the foreground
 * on a TV: announces itself via NSD and accepts [LinkMessage]s that carry the TV's
 * 4-digit code. [handler] executes each command on the main thread and returns the
 * reply shown on the phone.
 */
class ScreenLinkReceiver(
    context: Context,
    private val handler: suspend (LinkMessage) -> LinkReply,
) {
    private val appContext = context.applicationContext
    private val nsd = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var scope: CoroutineScope? = null
    private var server: ServerSocket? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var failedAttempts = 0
    private var lockedUntil = 0L

    val code: String get() = codeFor(appContext)
    val tvName: String get() = "Click Vigía TV (${Build.MODEL})"

    fun start() {
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = s
        s.launch {
            val socket = runCatching { ServerSocket(0) }.getOrNull() ?: return@launch
            server = socket
            register(socket.localPort)
            while (isActive) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                launch { serve(client) }
            }
        }
    }

    fun stop() {
        registration?.let { runCatching { nsd?.unregisterService(it) } }
        registration = null
        runCatching { server?.close() }
        server = null
        scope?.cancel()
        scope = null
    }

    private fun register(port: Int) {
        val info = NsdServiceInfo().apply {
            serviceName = tvName
            serviceType = ScreenLinkProtocol.SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) { Log.i(TAG, "Announced ${info.serviceName}:$port") }
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) { Log.w(TAG, "NSD register failed $code") }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) = Unit
        }
        registration = listener
        runCatching { nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private suspend fun serve(client: Socket) {
        client.use { sock -> serveOne(sock) }
    }

    private suspend fun serveOne(sock: Socket) {
        val peer = (sock.remoteSocketAddress as? InetSocketAddress)?.address
        // LAN only: the phone and the TV are on the same home network.
        if (peer !is Inet4Address || !(peer.isSiteLocalAddress || peer.isLoopbackAddress)) return
        sock.soTimeout = 5_000
        val reader = sock.getInputStream().bufferedReader(Charsets.UTF_8)
        val writer = sock.getOutputStream().bufferedWriter(Charsets.UTF_8)
        val line = runCatching { readLimited(reader) }.getOrNull() ?: return
        val reply = check(ScreenLinkProtocol.decodeMessage(line))
        writer.write(ScreenLinkProtocol.encode(reply))
        writer.write("\n")
        writer.flush()
    }

    private suspend fun check(message: LinkMessage?): LinkReply {
        if (message == null || message.cmd !in LinkCommand.ALL) return LinkReply(false, "Orden no reconocida.")
        val now = System.currentTimeMillis()
        synchronized(this) {
            if (now < lockedUntil) return LinkReply(false, "Demasiados códigos incorrectos. Espera un minuto.")
            if (message.code != code) {
                failedAttempts++
                if (failedAttempts >= MAX_FAILED) {
                    failedAttempts = 0
                    lockedUntil = now + LOCK_MS
                }
                return LinkReply(false, "Código incorrecto. Míralo en la pantalla de inicio de la TV.")
            }
            failedAttempts = 0
        }
        return withContext(Dispatchers.Main) { handler(message) }.copy(tv = tvName)
    }

    private fun readLimited(reader: java.io.BufferedReader): String? {
        val sb = StringBuilder()
        while (sb.length <= ScreenLinkProtocol.MAX_LINE) {
            val c = reader.read()
            if (c < 0 || c == '\n'.code) break
            sb.append(c.toChar())
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }

    companion object {
        private const val TAG = "CLICK_VIGIA_LINK"
        private const val MAX_FAILED = 5
        private const val LOCK_MS = 60_000L
        private const val PREFS = "screen_link"
        private const val KEY_CODE = "tv_code"

        /** Stable per install; generated once with SecureRandom. */
        fun codeFor(context: Context): String {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.getString(KEY_CODE, null)?.takeIf { ScreenLinkProtocol.isValidCode(it) }?.let { return it }
            val fresh = "%04d".format(SecureRandom().nextInt(10_000))
            prefs.edit().putString(KEY_CODE, fresh).apply()
            return fresh
        }
    }
}
