package com.voidnullvalue.icseelocal.video

import com.voidnullvalue.icseelocal.dvrip.DvripMessageIds
import com.voidnullvalue.icseelocal.dvrip.DvripTransport
import com.voidnullvalue.icseelocal.session.DvripCommandChannel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Fetches the camera-generated JPEG preview for one SD-card interval. */
class DvripBreviaryThumbnailClient(
    private val transport: DvripTransport,
    private val commandChannel: DvripCommandChannel,
    private val sessionId: UInt,
    private val timeoutMillis: Long = 4_000L,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private fun sidHex() = "0x%08x".format(sessionId.toLong())

    suspend fun fetch(channel: Int, start: String, end: String): ByteArray? = coroutineScope {
        val ackDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            transport.incomingFrames.filter { frame ->
                if (frame.header.messageId != DvripMessageIds.BREVIARY_PIC_RESPONSE) return@filter false
                val text = commandChannel.decodeResponse(frame) ?: return@filter false
                val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return@filter false
                (obj["Name"] as? JsonPrimitive)?.content == "OPBreviaryPic"
            }.first()
        }
        val jpegDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            transport.incomingFrames.filter {
                it.header.messageId == DvripMessageIds.BREVIARY_PIC_DATA && it.payload.isNotEmpty()
            }.first()
        }

        val body = buildJsonObject {
            put("Name", "OPBreviaryPic")
            put("OPBreviaryPic", buildJsonObject {
                put("Channel", channel)
                put("NumJpg", 1)
                put("Type", "*")
                put("StartTime", start)
                put("EndTime", end)
            })
            put("SessionID", sidHex())
        }
        commandChannel.sendJson(
            DvripMessageIds.BREVIARY_PIC_REQUEST,
            json.encodeToString(JsonObject.serializer(), body),
        )

        val ack = withTimeoutOrNull(timeoutMillis) { ackDeferred.await() }
        if (ack == null) {
            jpegDeferred.cancel()
            return@coroutineScope null
        }
        val ackText = commandChannel.decodeResponse(ack)
        val ackObj = ackText?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
        val ret = (ackObj?.get("Ret") as? JsonPrimitive)?.content?.toIntOrNull()
        if (ret != 100) {
            jpegDeferred.cancel()
            return@coroutineScope null
        }

        val binary = withTimeoutOrNull(timeoutMillis) { jpegDeferred.await().payload }
            ?: return@coroutineScope null
        extractJpeg(binary)
    }

    private fun extractJpeg(bytes: ByteArray): ByteArray? {
        var start = -1
        var end = -1
        for (i in 0 until bytes.size - 1) {
            val a = bytes[i].toInt() and 0xff
            val b = bytes[i + 1].toInt() and 0xff
            if (start < 0 && a == 0xff && b == 0xd8) start = i
            if (start >= 0 && a == 0xff && b == 0xd9) end = i + 2
        }
        if (start < 0 || end <= start) return null
        return bytes.copyOfRange(start, end)
    }
}
