package com.voidnullvalue.icseelocal.video

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.view.Surface
import com.voidnullvalue.icseelocal.dvrip.DvripTransport
import com.voidnullvalue.icseelocal.session.DvripCommandChannel
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

sealed interface SdPlaybackState {
    data object Idle : SdPlaybackState
    data object Buffering : SdPlaybackState
    data class Playing(
        val framesRendered: Long,
        /** Media time elapsed since this OPPlayBack Start. */
        val positionMs: Long,
        /** Source frame dimensions, for aspect-correct fullscreen rendering. */
        val videoWidth: Int,
        val videoHeight: Int,
    ) : SdPlaybackState
    data class Error(val message: String) : SdPlaybackState
}

/**
 * Direct DVRIP SD-card playback.
 *
 * Important: message 1422 does NOT carry a naked Annex-B stream. Xiongmai/Sofia
 * wraps each encoded media frame in its own 0x000001FC/FD/FA/F9 header and may
 * split that media frame across several 1422 packets. Treating every packet as
 * raw H.264 makes the decoder wait a long time for accidental start codes and is
 * the main reason playback used to appear to hang.
 *
 * This controller first reassembles those DVRIP media frames, then sends complete
 * H.264/H.265 access units to MediaCodec. DVR audio frames (0x000001FA) are
 * decoded as G.711 A-law, which is the audio format used by the target camera,
 * and played through AudioTrack at normal speed. Evidence downloads still keep
 * the original A/V stream untouched.
 */
class SdPlaybackController(
    private val transport: DvripTransport,
    private val commandChannel: DvripCommandChannel,
    private val sessionId: UInt,
) {
    private var collectJob: Job? = null
    private var firstFrameWatchdog: Job? = null
    private var decoder: HardwareVideoDecoder? = null
    private var activeSurface: Surface? = null
    private var audioTrack: AudioTrack? = null
    private var audioJob: Job? = null
    private var audioQueue: Channel<ByteArray>? = null

    private val parser = DvripMediaParser()

    private var waitingForKeyFrame = true
    private var ptsUs = 0L
    private var rendered = 0L
    private var frameDurationUs = 50_000L
    private var playbackSpeed = 1f
    private var lastStateEmitPtsUs = -1L

    private var activeFileName: String? = null
    private var activeBegin: String? = null
    private var activeEnd: String? = null
    private var activeStreamType: Int = 0

    private val _state = MutableStateFlow<SdPlaybackState>(SdPlaybackState.Idle)
    val state: StateFlow<SdPlaybackState> = _state.asStateFlow()

    fun start(
        scope: CoroutineScope,
        surface: Surface,
        fileName: String,
        begin: String,
        end: String,
        streamType: Int = 0,
    ) {
        stopLocal()

        activeFileName = fileName
        activeBegin = begin
        activeEnd = end
        activeStreamType = if (streamType == 0) 0 else 1

        parser.reset()
        waitingForKeyFrame = true
        ptsUs = 0L
        rendered = 0L
        frameDurationUs = 50_000L
        lastStateEmitPtsUs = -1L
        activeSurface = surface
        decoder = null
        startAudio(scope)
        _state.value = SdPlaybackState.Buffering

        // Subscribe BEFORE Claim/Start so the first playback data packet is kept.
        // Parsing + MediaCodec submission must never run on viewModelScope's
        // Main dispatcher. A full input-buffer wait can otherwise freeze Compose
        // long enough for Android to report "la aplicación no responde".
        collectJob = scope.launch(Dispatchers.Default) {
            try {
                transport.incomingFrames.collect { frame ->
                    when (frame.header.messageId) {
                        PB_STREAM -> {
                            if (frame.header.payloadLength <= 0) return@collect
                            parser.offer(frame.payload).forEach(::handleMediaFrame)
                        }
                        PB_EOF -> {
                            decoder?.drainOutput()
                        }
                    }
                }
            } catch (t: Throwable) {
                _state.value = SdPlaybackState.Error(
                    t.message ?: "Falló el flujo de reproducción DVR"
                )
            }
        }

        scope.launch(Dispatchers.IO) {
            try {
                commandChannel.sendJson(
                    PB_CLAIM,
                    playbackBody(
                        action = "Claim",
                        fileName = fileName,
                        begin = begin,
                        end = end,
                    ),
                )
                commandChannel.sendJson(
                    PB_CONTROL,
                    playbackBody(
                        action = "Start",
                        fileName = fileName,
                        begin = begin,
                        end = end,
                    ),
                )
            } catch (t: Throwable) {
                _state.value = SdPlaybackState.Error(
                    t.message ?: "No se pudo iniciar la reproducción DVR"
                )
            }
        }

        // Never leave the UI spinning forever. This does not stop a stream that
        // arrives later; the next decoded frame can still move state to Playing.
        firstFrameWatchdog = scope.launch(Dispatchers.Default) {
            delay(FIRST_FRAME_TIMEOUT_MS)
            if (_state.value is SdPlaybackState.Buffering) {
                // Stop the orphaned card stream and release decoder/audio resources.
                // The UI keeps the Surface and can restart with the V16 refresh button.
                val f = activeFileName
                val b = activeBegin
                val e = activeEnd
                if (f != null && b != null && e != null) {
                    runCatching {
                        commandChannel.sendJson(
                            PB_CONTROL,
                            playbackBody(
                                action = "Stop",
                                fileName = f,
                                begin = b,
                                end = e,
                            ),
                        )
                    }
                }
                collectJob?.cancel()
                collectJob = null
                runCatching { decoder?.release() }
                decoder = null
                stopAudio()
                parser.reset()
                _state.value = SdPlaybackState.Error(
                    "La cámara no entregó vídeo en 8 s. Pulsa ↻ para recargar."
                )
            }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        playbackSpeed = speed.coerceIn(0.5f, 4f)
        decoder?.setPlaybackSpeed(playbackSpeed)
        // At 2x/4x, skip DVR audio instead of producing chipmunk/distorted sound.
        // Normal 1x playback resumes audio automatically.
        if (playbackSpeed != 1f) {
            runCatching { audioTrack?.pause() }
            runCatching { audioTrack?.flush() }
        } else {
            runCatching { audioTrack?.play() }
        }
    }

    suspend fun stop() {
        val fileName = activeFileName
        val begin = activeBegin
        val end = activeEnd
        if (fileName != null && begin != null && end != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    commandChannel.sendJson(
                        PB_CONTROL,
                        playbackBody(
                            action = "Stop",
                            fileName = fileName,
                            begin = begin,
                            end = end,
                        ),
                    )
                }
            }
        }
        withContext(Dispatchers.Default) { stopLocal() }
    }

    private fun stopLocal() {
        firstFrameWatchdog?.cancel()
        firstFrameWatchdog = null
        collectJob?.cancel()
        collectJob = null
        runCatching { decoder?.release() }
        decoder = null
        stopAudio()
        activeSurface = null
        parser.reset()
        activeFileName = null
        activeBegin = null
        activeEnd = null
        _state.value = SdPlaybackState.Idle
    }

    private fun handleMediaFrame(frame: DvripMediaFrame) {
        if (frame.data.isEmpty()) return
        if (frame.audio) {
            if (playbackSpeed == 1f) audioQueue?.trySend(frame.data)
            return
        }
        if (frame.codec == DetectedCodec.UNKNOWN) return

        if (waitingForKeyFrame && !frame.keyFrame) return

        if (frame.keyFrame) {
            if (decoder == null) {
                val surface = activeSurface ?: return
                decoder = HardwareVideoDecoder(
                    codec = frame.codec,
                    surface = surface,
                    width = frame.width.coerceAtLeast(16),
                    height = frame.height.coerceAtLeast(16),
                ).also {
                    it.start()
                    it.setPlaybackSpeed(playbackSpeed)
                }
            }
            frameDurationUs = if (frame.fps in 1..120) {
                (1_000_000L / frame.fps.toLong()).coerceAtLeast(1L)
            } else {
                50_000L
            }
        }

        val d = decoder ?: return
        val annexB = ensureAnnexB(frame.data)
        if (!d.submitFrame(annexB, ptsUs)) {
            // A missed predictive frame invalidates the dependency chain; recover
            // cleanly on the next I-frame instead of freezing MediaCodec.
            waitingForKeyFrame = true
            return
        }

        waitingForKeyFrame = false
        ptsUs += frameDurationUs
        rendered += d.drainOutput().toLong()
        if (rendered > 0L) {
            firstFrameWatchdog?.cancel()
            firstFrameWatchdog = null
            // Updating Compose for every frame is unnecessary; ~4 Hz is smooth
            // enough for the seek bar and keeps decoder work off the UI path.
            if (lastStateEmitPtsUs < 0L || ptsUs - lastStateEmitPtsUs >= 250_000L) {
                lastStateEmitPtsUs = ptsUs
                _state.value = SdPlaybackState.Playing(
                    framesRendered = rendered,
                    positionMs = ptsUs / 1_000L,
                    videoWidth = frame.width,
                    videoHeight = frame.height,
                )
            }
        }
    }

    private fun startAudio(scope: CoroutineScope) {
        stopAudio()
        val min = AudioTrack.getMinBufferSize(
            AUDIO_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(AUDIO_SAMPLE_RATE / 2)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(AUDIO_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(min * 4)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return
        audioTrack = track
        runCatching { track.setVolume(1f) }
        runCatching { track.play() }
        val queue = Channel<ByteArray>(capacity = 32)
        audioQueue = queue
        audioJob = scope.launch(Dispatchers.IO) {
            try {
                for (alaw in queue) {
                    if (playbackSpeed != 1f) continue
                    val pcm = ShortArray(alaw.size) { i -> decodeAlaw(alaw[i]) }
                    var off = 0
                    while (off < pcm.size && playbackSpeed == 1f) {
                        val wrote = track.write(
                            pcm,
                            off,
                            pcm.size - off,
                            AudioTrack.WRITE_BLOCKING,
                        )
                        if (wrote <= 0) break
                        off += wrote
                    }
                }
            } catch (_: Throwable) {
                // Video playback must continue even if the camera sends no/odd audio.
            }
        }
    }

    private fun stopAudio() {
        audioQueue?.close()
        audioQueue = null
        audioJob?.cancel()
        audioJob = null
        val track = audioTrack
        audioTrack = null
        runCatching { track?.pause() }
        runCatching { track?.flush() }
        runCatching { track?.stop() }
        runCatching { track?.release() }
    }

    private fun decodeAlaw(value: Byte): Short {
        val a = (value.toInt() and 0xFF) xor 0x55
        var sample = ((a and 0x0F) shl 4) + 8
        val segment = (a and 0x70) shr 4
        if (segment >= 1) sample += 0x100
        if (segment > 1) sample = sample shl (segment - 1)
        if ((a and 0x80) == 0) sample = -sample
        return sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }

    private fun ensureAnnexB(data: ByteArray): ByteArray {
        if (data.size >= 4 &&
            data[0] == 0.toByte() && data[1] == 0.toByte() &&
            ((data[2] == 1.toByte()) ||
                (data[2] == 0.toByte() && data[3] == 1.toByte()))) {
            return data
        }
        return START_CODE + data
    }

    private fun playbackBody(
        action: String,
        fileName: String,
        begin: String,
        end: String,
    ): String =
        Json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            buildJsonObject {
                put("Name", "OPPlayBack")
                put(
                    "OPPlayBack",
                    buildJsonObject {
                        put("Action", action)
                        put("StartTime", begin)
                        put("EndTime", end)
                        put(
                            "Parameter",
                            buildJsonObject {
                                put("PlayMode", "ByName")
                                put("FileName", fileName)
                                put("StreamType", activeStreamType)
                                put("Value", 0)
                                put("TransMode", "TCP")
                            },
                        )
                    },
                )
                put("SessionID", "0x%08x".format(sessionId.toLong()))
            },
        )

    private data class DvripMediaFrame(
        val codec: DetectedCodec,
        val keyFrame: Boolean,
        val fps: Int,
        val width: Int,
        val height: Int,
        val data: ByteArray,
        val audio: Boolean = false,
    )

    /** Reassembles the media sub-protocol carried inside DVRIP playback msg 1422. */
    private class DvripMediaParser {
        private var remaining = 0
        private var currentType = 0
        private var currentCodec = DetectedCodec.UNKNOWN
        private var fps = 20
        private var width = 1920
        private var height = 1080
        private var buffer = ByteArrayOutputStream()

        fun reset() {
            remaining = 0
            currentType = 0
            currentCodec = DetectedCodec.UNKNOWN
            fps = 20
            width = 1920
            height = 1080
            buffer = ByteArrayOutputStream()
        }

        fun offer(packet: ByteArray): List<DvripMediaFrame> {
            if (packet.isEmpty()) return emptyList()
            val out = ArrayList<DvripMediaFrame>(1)
            var offset = 0

            while (offset < packet.size) {
                if (remaining <= 0) {
                    if (packet.size - offset < 4) break
                    val type = be32(packet, offset)
                    val headerLen: Int
                    val payloadLen: Int

                    when (type) {
                        TYPE_I_FRAME -> {
                            if (packet.size - offset < 16) break
                            val media = packet[offset + 4].toInt() and 0xFF
                            currentCodec = when (media) {
                                2 -> DetectedCodec.H264
                                3 -> DetectedCodec.H265
                                else -> DetectedCodec.UNKNOWN
                            }
                            fps = (packet[offset + 5].toInt() and 0xFF).takeIf { it > 0 } ?: fps
                            width = ((packet[offset + 6].toInt() and 0xFF) * 8).coerceAtLeast(16)
                            height = ((packet[offset + 7].toInt() and 0xFF) * 8).coerceAtLeast(16)
                            payloadLen = le32(packet, offset + 12)
                            headerLen = 16
                        }

                        TYPE_P_FRAME -> {
                            if (packet.size - offset < 8) break
                            payloadLen = le32(packet, offset + 4)
                            headerLen = 8
                        }

                        TYPE_AUDIO, TYPE_INFO -> {
                            if (packet.size - offset < 8) break
                            payloadLen = le16(packet, offset + 6)
                            headerLen = 8
                        }

                        else -> {
                            // Some firmware can prepend padding before a media
                            // header. Scan forward instead of treating the bytes
                            // as raw H.264 and waiting for accidental NAL markers.
                            val next = findMediaHeader(packet, offset + 1)
                            if (next < 0) break
                            offset = next
                            continue
                        }
                    }

                    if (payloadLen <= 0 || payloadLen > MAX_MEDIA_FRAME_BYTES) {
                        remaining = 0
                        currentType = 0
                        buffer.reset()
                        break
                    }

                    currentType = type
                    remaining = payloadLen
                    buffer.reset()
                    offset += headerLen
                }

                if (remaining > 0 && offset < packet.size) {
                    val take = minOf(remaining, packet.size - offset)
                    buffer.write(packet, offset, take)
                    remaining -= take
                    offset += take
                }

                if (remaining == 0 && buffer.size() > 0) {
                    when {
                        (currentType == TYPE_I_FRAME || currentType == TYPE_P_FRAME) &&
                            currentCodec != DetectedCodec.UNKNOWN -> {
                            out += DvripMediaFrame(
                                codec = currentCodec,
                                keyFrame = currentType == TYPE_I_FRAME,
                                fps = fps,
                                width = width,
                                height = height,
                                data = buffer.toByteArray(),
                            )
                        }
                        currentType == TYPE_AUDIO -> {
                            out += DvripMediaFrame(
                                codec = DetectedCodec.UNKNOWN,
                                keyFrame = false,
                                fps = 0,
                                width = 0,
                                height = 0,
                                data = buffer.toByteArray(),
                                audio = true,
                            )
                        }
                    }
                    currentType = 0
                    buffer.reset()
                }
            }
            return out
        }

        private fun findMediaHeader(data: ByteArray, from: Int): Int {
            var i = from.coerceAtLeast(0)
            while (i + 4 <= data.size) {
                when (be32(data, i)) {
                    TYPE_I_FRAME, TYPE_P_FRAME, TYPE_AUDIO, TYPE_INFO -> return i
                }
                i++
            }
            return -1
        }

        private fun be32(data: ByteArray, off: Int): Int =
            ((data[off].toInt() and 0xFF) shl 24) or
                ((data[off + 1].toInt() and 0xFF) shl 16) or
                ((data[off + 2].toInt() and 0xFF) shl 8) or
                (data[off + 3].toInt() and 0xFF)

        private fun le32(data: ByteArray, off: Int): Int =
            (data[off].toInt() and 0xFF) or
                ((data[off + 1].toInt() and 0xFF) shl 8) or
                ((data[off + 2].toInt() and 0xFF) shl 16) or
                ((data[off + 3].toInt() and 0xFF) shl 24)

        private fun le16(data: ByteArray, off: Int): Int =
            (data[off].toInt() and 0xFF) or
                ((data[off + 1].toInt() and 0xFF) shl 8)
    }

    companion object {
        private const val PB_CONTROL = 1420
        private const val PB_STREAM = 1422
        private const val PB_EOF = 1423
        private const val PB_CLAIM = 1424

        private const val TYPE_I_FRAME = 0x000001FC
        private const val TYPE_P_FRAME = 0x000001FD
        private const val TYPE_AUDIO = 0x000001FA
        private const val TYPE_INFO = 0x000001F9
        private const val MAX_MEDIA_FRAME_BYTES = 16 * 1024 * 1024
        private const val FIRST_FRAME_TIMEOUT_MS = 8_000L
        private const val AUDIO_SAMPLE_RATE = 8_000

        private val START_CODE = byteArrayOf(0, 0, 0, 1)
    }
}
