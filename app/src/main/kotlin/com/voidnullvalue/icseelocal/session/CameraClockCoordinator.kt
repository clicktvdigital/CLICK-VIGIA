package com.voidnullvalue.icseelocal.session

import com.voidnullvalue.icseelocal.dvrip.DvripMessageIds
import com.voidnullvalue.icseelocal.dvrip.DvripTransport
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Performs clock operations exclusively on an EXISTING authenticated DVRIP control socket.
 * No login, network restart, or background connection is ever started for a clock check.
 * The mutex prevents the automatic and manual buttons from racing on reply ids 1451/1453.
 */
class CameraClockCoordinator(
    private val getLastAutoAttempt: () -> Long = { 0L },
    private val saveLastAutoAttempt: (Long) -> Unit = {},
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    data class Result(
        val ok: Boolean,
        val cameraTime: String? = null,
        val detail: String,
        val changed: Boolean = false,
    )

    private val lock = Mutex()
    private val format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val _status = MutableStateFlow("Automática: pendiente de conexión")
    val status: StateFlow<String> = _status.asStateFlow()

    private suspend fun exchange(
        transport: DvripTransport,
        channel: DvripCommandChannel,
        requestId: Int,
        responseId: Int,
        name: String,
        sid: UInt,
        payload: String,
    ): JsonObject? = withTimeoutOrNull(5_000L) {
        coroutineScope {
            // Subscribe BEFORE sending to avoid missing fast replies. Time query and setting
            // use their own response ids; additionally check the Name/response payload.
            val pending = async(start = CoroutineStart.UNDISPATCHED) {
                transport.incomingFrames.filter { frame ->
                    if (frame.header.messageId != responseId) return@filter false
                    val decoded = channel.decodeResponse(frame) ?: return@filter false
                    val obj = runCatching { json.parseToJsonElement(decoded) as? JsonObject }
                        .getOrNull() ?: return@filter false
                    val returned = obj["Name"]?.jsonPrimitive?.contentOrNull
                    returned == name || (returned == null && obj.containsKey(name))
                }.first()
            }
            val body = "{\"Name\":\"$name\",\"SessionID\":\"0x%08x\"".format(sid.toLong()) +
                if (payload.isEmpty()) "}" else ",\"$name\":\"$payload\"}"
            channel.sendJson(requestId, body)
            val frame = pending.await()
            runCatching { json.parseToJsonElement(channel.decodeResponse(frame) ?: "") as? JsonObject }.getOrNull()
        }
    }

    private suspend fun queryUnlocked(t: DvripTransport, c: DvripCommandChannel, sid: UInt): String? {
        val reply = exchange(t, c, DvripMessageIds.TIME_QUERY, DvripMessageIds.TIME_QUERY + 1,
            "OPTimeQuery", sid, "") ?: return null
        if (reply["Ret"]?.jsonPrimitive?.contentOrNull != "100") return null
        return reply["OPTimeQuery"]?.jsonPrimitive?.contentOrNull
    }

    suspend fun readClock(t: DvripTransport, c: DvripCommandChannel, sid: UInt): String? =
        lock.withLock { queryUnlocked(t, c, sid) }

    /** Manual operation always writes; automatic operation writes only when >60 s out of sync. */
    suspend fun sync(t: DvripTransport, c: DvripCommandChannel, sid: UInt, manual: Boolean): Result =
        lock.withLock {
            val attemptTime = nowMillis()
            if (!manual) {
                val previous = getLastAutoAttempt()
                // Persist before any network I/O: quickly reopening the app cannot flood the camera.
                if (previous > 0L && attemptTime >= previous && attemptTime - previous < AUTO_THROTTLE_MS) {
                    return@withLock Result(true, detail = "Automática: revisión reciente; próxima comprobación pendiente")
                }
                saveLastAutoAttempt(attemptTime)
            }
            val before = queryUnlocked(t, c, sid)
            val current = LocalDateTime.now()
            val remote = before?.let { runCatching { LocalDateTime.parse(it, format) }.getOrNull() }
            if (!manual && remote == null) {
                return@withLock Result(false, detail = "Automática: no fue posible consultar el reloj; no se modificó")
                    .also { _status.value = it.detail }
            }
            if (!manual && remote != null && abs(Duration.between(remote, current).seconds) <= DRIFT_SECONDS) {
                return@withLock Result(true, before, "Automática: hora correcta (${before})")
                    .also { _status.value = it.detail }
            }

            // Generate the time at the instant of writing; never reuse a stale query timestamp.
            val phoneTime = LocalDateTime.now().format(format)
            suspend fun write(name: String, requestId: Int, responseId: Int): Boolean {
                val reply = exchange(t, c, requestId, responseId, name, sid, phoneTime) ?: return false
                return reply["Ret"]?.jsonPrimitive?.contentOrNull == "100"
            }
            var written = write("OPTimeSetting", DvripMessageIds.MACHINE_CONTROL, DvripMessageIds.MACHINE_CONTROL + 1)
            if (!written) {
                written = write("OPTimeSettingNoRTC", DvripMessageIds.TIME_SET_NO_RTC,
                    DvripMessageIds.TIME_SET_NO_RTC_RESPONSE)
            }
            if (!written) {
                return@withLock Result(false, before, "No se pudo ajustar el reloj; la cámara rechazó la orden")
                    .also { _status.value = it.detail }
            }
            // Verify actual camera clock, not only a Ret:100 acknowledgement.
            val after = queryUnlocked(t, c, sid)
            val verified = after?.let { runCatching { LocalDateTime.parse(it, format) }.getOrNull() }
                ?.let { abs(Duration.between(it, LocalDateTime.now()).seconds) <= DRIFT_SECONDS } == true
            val result = if (verified) {
                Result(true, after, if (manual) "Hora sincronizada y verificada" else "Automática: hora sincronizada y verificada", true)
            } else {
                Result(false, after, "La cámara aceptó el ajuste, pero no se pudo verificar la hora", true)
            }
            _status.value = result.detail
            result
        }

    companion object {
        private const val DRIFT_SECONDS = 60L
        private const val AUTO_THROTTLE_MS = 5 * 60_000L
        const val ACTIVE_CHECK_INTERVAL_MS = 6 * 60 * 60_000L
    }
}
