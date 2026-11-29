package com.voidnullvalue.icseelocal.screenlink

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * "Enviar a pantalla": a phone running CLICK VIGÍA tells an Android TV running
 * CLICK VIGÍA (same LAN) which saved camera to open, then works as its remote.
 *
 * Why not Google Cast: Chromecast receivers only play HTTP media (HLS/DASH/MP4),
 * never the cameras' RTSP; the TV app connects to the camera directly instead,
 * which is also the lowest-latency path. Plain Chromecasts get screen mirroring.
 *
 * Wire format: one JSON object per line over TCP, request -> one reply line.
 * Security: the TV accepts commands only with its 4-digit code (shown on the TV),
 * only from site-local IPv4 peers, and never receives camera passwords — it can
 * only open cameras already saved on the TV.
 */
object ScreenLinkProtocol {
    const val SERVICE_TYPE = "_clickvigia._tcp."
    const val VERSION = 1
    const val MAX_LINE = 2048

    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(message: LinkMessage): String = json.encodeToString(LinkMessage.serializer(), message)
    fun encode(reply: LinkReply): String = json.encodeToString(LinkReply.serializer(), reply)

    fun decodeMessage(line: String): LinkMessage? =
        if (line.length > MAX_LINE) null else runCatching { json.decodeFromString(LinkMessage.serializer(), line) }.getOrNull()

    fun decodeReply(line: String?): LinkReply? =
        line?.let { runCatching { json.decodeFromString(LinkReply.serializer(), it) }.getOrNull() }

    /** 4 digits, so it is easy to read on a TV and type on a phone. */
    fun isValidCode(code: String?): Boolean = code != null && code.length == 4 && code.all { it.isDigit() }
}

/** Commands understood by the TV. */
object LinkCommand {
    const val HELLO = "hello"
    const val OPEN = "open"
    const val CLOSE = "close"
    const val PTZ = "ptz"          // arg = PtzCommand name (DIRECTION_UP…) or "stop"
    const val ZOOM = "zoom"        // arg = "in" | "out" | "reset"
    const val PHOTO = "photo"
    const val VIDEO = "video"
    const val AUDIO = "audio"
    const val QUALITY = "quality"  // toggle HD/SD

    val ALL = setOf(HELLO, OPEN, CLOSE, PTZ, ZOOM, PHOTO, VIDEO, AUDIO, QUALITY)
}

@Serializable
data class LinkMessage(
    val v: Int = ScreenLinkProtocol.VERSION,
    val code: String,
    val cmd: String,
    val host: String? = null,
    val channel: Int = 0,
    val arg: String? = null,
)

@Serializable
data class LinkReply(
    val ok: Boolean,
    val msg: String,
    val tv: String? = null,
)

/** A TV found on the LAN. */
data class LinkTarget(val name: String, val host: String, val port: Int)
