package com.voidnullvalue.icseelocal.video

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.voidnullvalue.icseelocal.audio.GAlaw
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pulls G.711 A-law audio out of XM private-framed clips (FA marker units,
 * same shape as talk-channel frames) and AAC-encodes it for MediaMuxer.
 *
 * Confirmed wire shape (PROTOCOL_NOTES / talk channel):
 * `00 00 01 FA 0E 02 40 01` + exactly 320 A-law bytes.
 */
internal object XmClipAudio {
    private const val SAMPLE_RATE = 8_000
    private const val CHANNELS = 1
    private const val AAC_BITRATE = 32_000
    const val ALAW_CHUNK = 320 // 40 ms at 8 kHz

    /** Sub-header after the Annex-B start code: FA 0E 02 40 01 */
    private val FA_SUBHEADER = byteArrayOf(0xFA.toByte(), 0x0E, 0x02, 0x40, 0x01)

    /** Concatenated G.711 A-law bytes from XM FA audio units. */
    fun extractAlaw(raw: ByteArray): ByteArray {
        val scanned = scanConfirmedFaUnits(raw)
        if (scanned.isNotEmpty()) return scanned

        // Legacy fallback for unusual firmware framing.
        val out = ByteArrayOutputStream()
        for (nal in XmClipParser.splitAnnexB(raw)) {
            if (nal.size < 5) continue
            if ((nal[0].toInt() and 0xFF) != 0xFA) continue
            if (nal[1] != 0x0E.toByte() || nal[2] != 0x02.toByte()) continue

            val declared =
                (nal[3].toInt() and 0xFF) or
                ((nal[4].toInt() and 0xFF) shl 8)

            if ((declared == 160 || declared == 320) && nal.size >= 5 + declared) {
                out.write(nal, 5, declared)
            }
        }
        return out.toByteArray()
    }

    /**
     * XM recordings seen in the field use at least two FA audio sizes:
     *   FA 0E 02 A0 00 + 160 A-law bytes = 20 ms @ 8 kHz
     *   FA 0E 02 40 01 + 320 A-law bytes = 40 ms @ 8 kHz
     */
    private fun scanConfirmedFaUnits(raw: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var i = 0

        while (i + 8 <= raw.size) {
            val marker = when {
                i + 3 < raw.size &&
                    raw[i] == 0.toByte() &&
                    raw[i + 1] == 0.toByte() &&
                    raw[i + 2] == 1.toByte() -> i + 3

                i + 4 < raw.size &&
                    raw[i] == 0.toByte() &&
                    raw[i + 1] == 0.toByte() &&
                    raw[i + 2] == 0.toByte() &&
                    raw[i + 3] == 1.toByte() -> i + 4

                else -> {
                    i++
                    continue
                }
            }

            if (marker + 5 <= raw.size &&
                (raw[marker].toInt() and 0xFF) == 0xFA &&
                raw[marker + 1] == 0x0E.toByte() &&
                raw[marker + 2] == 0x02.toByte()
            ) {
                val declared =
                    (raw[marker + 3].toInt() and 0xFF) or
                    ((raw[marker + 4].toInt() and 0xFF) shl 8)

                if ((declared == 160 || declared == 320) &&
                    marker + 5 + declared <= raw.size
                ) {
                    out.write(raw, marker + 5, declared)
                    i = marker + 5 + declared
                    continue
                }
            }

            i++
        }

        return out.toByteArray()
    }

    private fun matchesAt(data: ByteArray, offset: Int, pattern: ByteArray): Boolean {
        if (offset + pattern.size > data.size) return false
        for (j in pattern.indices) {
            if (data[offset + j] != pattern[j]) return false
        }
        return true
    }

    data class AacTrack(
        val csd: ByteArray,
        val samples: List<ByteArray>,
        val sampleDurUs: Long,
    )

    /** Returns null when no usable audio is present or AAC encode fails. */
    fun encodeAac(alaw: ByteArray): AacTrack? {
        if (alaw.size < 160) return null
        val pcm = GAlaw.decodeBuffer(alaw)
        val voiceClear = processVoiceClear(pcm)
        return runCatching { encodePcmToAac(voiceClear) }.getOrNull()
    }

    fun encodePcm16(pcm: ShortArray): AacTrack? {
        if (pcm.isEmpty()) return null
        return runCatching { encodePcmToAac(pcm) }.getOrNull()
    }

    /**
     * Limpieza para grabaciones de la microSD:
     * - corta graves por debajo de ~80 Hz
     * - atenúa el zumbido 60/120/180/300 Hz
     * - realza inteligibilidad alrededor de 1.8 kHz
     * - puerta de ruido adaptativa, conservadora para no cortar voces lejanas
     * - compresión de voz + ganancia fija equivalente a la prueba voz_clara
     * - limitador para evitar saturación
     */
    private fun processVoiceClear(pcm: ShortArray): ShortArray {
        if (pcm.isEmpty()) return pcm

        val x = FloatArray(pcm.size) { pcm[it].toFloat() / 32768f }

        highPassInPlace(x, 80.0, 0.707)
        peakingEqInPlace(x, 60.0, 10.0, -24.0)
        peakingEqInPlace(x, 120.0, 10.0, -12.0)
        peakingEqInPlace(x, 180.0, 10.0, -18.0)
        peakingEqInPlace(x, 300.0, 10.0, -12.0)

        // Aproxima afftdn=nr=14:nf=-42 de nuestro perfil limpio3.
        broadbandNoiseReduceInPlace(x)

        peakingEqInPlace(x, 1800.0, 1.0, 3.0)
        adaptiveNoiseGateInPlace(x)

        val threshold = 0.012f
        val ratio = 3.0f
        val makeup = 4.0f
        val voiceGain = 1.0f
        val limit = 0.95f

        return ShortArray(x.size) { i ->
            var v = x[i]
            val a = abs(v)

            if (a > threshold) {
                val compressed = threshold + (a - threshold) / ratio
                v = if (v < 0f) -compressed else compressed
            }

            v *= makeup * voiceGain
            v = v.coerceIn(-limit, limit)

            (v * 32767f)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    /**
     * Reduccion adaptativa de ruido de banda ancha equivalente al efecto
     * principal de afftdn nr=14:nf=-42, sin depender de FFmpeg.
     *
     * El fondo cercano a -42 dBFS se reduce ~14 dB; voces y eventos
     * claramente por encima del piso de ruido pasan progresivamente completos.
     */
    private fun broadbandNoiseReduceInPlace(samples: FloatArray) {
        if (samples.isEmpty()) return

        val noiseLevel = 0.0080f
        val openLevel = 0.0240f
        val minimumGain = 0.20f

        val envAttack =
            exp(-1.0 / (0.010 * SAMPLE_RATE)).toFloat()
        val envRelease =
            exp(-1.0 / (0.220 * SAMPLE_RATE)).toFloat()
        val gainAttack =
            exp(-1.0 / (0.015 * SAMPLE_RATE)).toFloat()
        val gainRelease =
            exp(-1.0 / (0.300 * SAMPLE_RATE)).toFloat()

        var envelope = 0f
        var gain = minimumGain

        for (i in samples.indices) {
            val a = abs(samples[i])

            val envCoeff =
                if (a > envelope) envAttack else envRelease

            envelope =
                envCoeff * envelope +
                    (1f - envCoeff) * a

            val target = when {
                envelope <= noiseLevel -> minimumGain
                envelope >= openLevel -> 1f
                else -> {
                    val t =
                        ((envelope - noiseLevel) /
                            (openLevel - noiseLevel))
                            .coerceIn(0f, 1f)

                    minimumGain +
                        (1f - minimumGain) * t * t
                }
            }

            val coeff =
                if (target > gain) gainAttack else gainRelease

            gain =
                coeff * gain +
                    (1f - coeff) * target

            samples[i] *= gain
        }
    }

    private fun adaptiveNoiseGateInPlace(samples: FloatArray) {
        if (samples.isEmpty()) return

        val frameSize = 160
        val frameCount = (samples.size + frameSize - 1) / frameSize
        val levels = FloatArray(frameCount)

        for (frame in 0 until frameCount) {
            val start = frame * frameSize
            val end = minOf(start + frameSize, samples.size)
            var sum = 0.0

            for (i in start until end) {
                val v = samples[i].toDouble()
                sum += v * v
            }

            levels[frame] =
                sqrt(sum / (end - start).coerceAtLeast(1).toDouble()).toFloat()
        }

        val sorted = levels.copyOf()
        sorted.sort()

        val noiseIndex =
            ((sorted.size - 1) * 0.30).toInt().coerceIn(0, sorted.lastIndex)

        val noiseFloor = sorted[noiseIndex]
        val closeThreshold = maxOf(noiseFloor * 1.35f, 0.0012f)
        val openThreshold = maxOf(noiseFloor * 2.60f, 0.0045f)

        val attackCoeff =
            exp(-1.0 / (0.020 * SAMPLE_RATE)).toFloat()
        val releaseCoeff =
            exp(-1.0 / (0.350 * SAMPLE_RATE)).toFloat()

        var gain = 0.03f

        for (frame in 0 until frameCount) {
            val rms = levels[frame]

            val target = when {
                rms <= closeThreshold -> 0.03f
                rms >= openThreshold -> 1.0f
                else -> {
                    val t =
                        (rms - closeThreshold) /
                            (openThreshold - closeThreshold)
                    0.03f + t * 0.97f
                }
            }

            val start = frame * frameSize
            val end = minOf(start + frameSize, samples.size)

            for (i in start until end) {
                val coeff =
                    if (target > gain) attackCoeff else releaseCoeff

                gain = coeff * gain + (1f - coeff) * target
                samples[i] *= gain
            }
        }
    }

    private fun highPassInPlace(
        samples: FloatArray,
        frequency: Double,
        q: Double,
    ) {
        val w0 = 2.0 * PI * frequency / SAMPLE_RATE.toDouble()
        val c = cos(w0)
        val alpha = sin(w0) / (2.0 * q)

        applyBiquadInPlace(
            samples,
            (1.0 + c) / 2.0,
            -(1.0 + c),
            (1.0 + c) / 2.0,
            1.0 + alpha,
            -2.0 * c,
            1.0 - alpha,
        )
    }

    private fun peakingEqInPlace(
        samples: FloatArray,
        frequency: Double,
        q: Double,
        gainDb: Double,
    ) {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * frequency / SAMPLE_RATE.toDouble()
        val alpha = sin(w0) / (2.0 * q)
        val c = cos(w0)

        applyBiquadInPlace(
            samples,
            1.0 + alpha * a,
            -2.0 * c,
            1.0 - alpha * a,
            1.0 + alpha / a,
            -2.0 * c,
            1.0 - alpha / a,
        )
    }

    private fun applyBiquadInPlace(
        samples: FloatArray,
        b0: Double,
        b1: Double,
        b2: Double,
        a0: Double,
        a1: Double,
        a2: Double,
    ) {
        val nb0 = (b0 / a0).toFloat()
        val nb1 = (b1 / a0).toFloat()
        val nb2 = (b2 / a0).toFloat()
        val na1 = (a1 / a0).toFloat()
        val na2 = (a2 / a0).toFloat()

        var x1 = 0f
        var x2 = 0f
        var y1 = 0f
        var y2 = 0f

        for (i in samples.indices) {
            val x0 = samples[i]
            val y0 =
                nb0 * x0 +
                    nb1 * x1 +
                    nb2 * x2 -
                    na1 * y1 -
                    na2 * y2

            samples[i] = y0
            x2 = x1
            x1 = x0
            y2 = y1
            y1 = y0
        }
    }

    private fun encodePcmToAac(pcm: ShortArray): AacTrack? {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, CHANNELS).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, AAC_BITRATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 8192)
            setInteger(MediaFormat.KEY_CHANNEL_COUNT, CHANNELS)
            setInteger(MediaFormat.KEY_SAMPLE_RATE, SAMPLE_RATE)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        try {
            val samples = ArrayList<ByteArray>()
            var csd: ByteArray? = null
            val info = MediaCodec.BufferInfo()
            var pcmIdx = 0
            var inputDone = false
            var outputDone = false
            val frameSamples = 160 // ~20 ms
            while (!outputDone) {
                if (!inputDone) {
                    val inIx = codec.dequeueInputBuffer(10_000)
                    if (inIx >= 0) {
                        val buf = codec.getInputBuffer(inIx)!!
                        buf.clear()
                        if (pcmIdx >= pcm.size) {
                            codec.queueInputBuffer(inIx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val n = minOf(frameSamples, pcm.size - pcmIdx)
                            val bytes = ByteArray(n * 2)
                            for (i in 0 until n) {
                                val s = pcm[pcmIdx + i].toInt()
                                bytes[i * 2] = (s and 0xFF).toByte()
                                bytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                            }
                            buf.put(bytes)
                            val pts = pcmIdx * 1_000_000L / SAMPLE_RATE
                            codec.queueInputBuffer(inIx, 0, bytes.size, pts, 0)
                            pcmIdx += n
                        }
                    }
                }
                when (val outIx = codec.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (inputDone) {
                            // Keep draining briefly after EOS input.
                            val retry = codec.dequeueOutputBuffer(info, 50_000)
                            if (retry == MediaCodec.INFO_TRY_AGAIN_LATER) break
                            if (retry >= 0) {
                                handleAacOutput(codec, retry, info, samples) { csd = it }
                                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                    outputDone = true
                                }
                            } else if (retry == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                                csd = readCsd(codec) ?: csd
                            }
                        }
                    }
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        csd = readCsd(codec) ?: csd
                    }
                    else -> if (outIx >= 0) {
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            handleAacOutput(codec, outIx, info, samples) { csd = it }
                            outputDone = true
                        } else {
                            handleAacOutput(codec, outIx, info, samples) { csd = it }
                        }
                    }
                }
            }
            val config = csd ?: return null
            if (samples.isEmpty()) return null
            val sampleDurUs = 1_000_000L * 1024L / SAMPLE_RATE // AAC-LC frame = 1024 samples = 128 ms @ 8 kHz
            return AacTrack(config, samples, sampleDurUs)
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
    }

    private fun readCsd(codec: MediaCodec): ByteArray? {
        val outFmt = codec.outputFormat
        return outFmt.getByteBuffer("csd-0")?.let { b ->
            val a = ByteArray(b.remaining())
            b.get(a)
            a
        }
    }

    private fun handleAacOutput(
        codec: MediaCodec,
        outIx: Int,
        info: MediaCodec.BufferInfo,
        samples: MutableList<ByteArray>,
        onCsd: (ByteArray) -> Unit,
    ) {
        if (info.size > 0) {
            val out = codec.getOutputBuffer(outIx)!!
            val chunk = ByteArray(info.size)
            out.position(info.offset)
            out.get(chunk)
            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                onCsd(chunk)
            } else {
                samples += chunk
            }
        }
        codec.releaseOutputBuffer(outIx, false)
    }

    fun addToMuxer(muxer: MediaMuxer, aac: AacTrack): Int {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, CHANNELS).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, AAC_BITRATE)
            setInteger(MediaFormat.KEY_CHANNEL_COUNT, CHANNELS)
            setInteger(MediaFormat.KEY_SAMPLE_RATE, SAMPLE_RATE)
            setByteBuffer("csd-0", ByteBuffer.wrap(aac.csd))
        }
        return muxer.addTrack(format)
    }

    fun writeSamples(muxer: MediaMuxer, trackIdx: Int, aac: AacTrack) {
        val info = MediaCodec.BufferInfo()
        aac.samples.forEachIndexed { i, sample ->
            info.set(0, sample.size, i * aac.sampleDurUs, MediaCodec.BUFFER_FLAG_KEY_FRAME)
            muxer.writeSampleData(trackIdx, ByteBuffer.wrap(sample), info)
        }
    }
}
