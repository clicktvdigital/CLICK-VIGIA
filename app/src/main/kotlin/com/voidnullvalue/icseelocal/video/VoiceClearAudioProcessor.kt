package com.voidnullvalue.icseelocal.video

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Voz Clara para el audio RTSP en vivo.
 *
 * Se coloca ANTES de TeeAudioProcessor para que tanto el parlante
 * como LiveAudioCapture reciban PCM ya limpiado.
 */
internal class VoiceClearAudioProcessor : BaseAudioProcessor() {

    private var sampleRateHz = 8_000

    private lateinit var highPass: Biquad
    private lateinit var notch60: Biquad
    private lateinit var notch120: Biquad
    private lateinit var notch180: Biquad
    private lateinit var notch300: Biquad
    private lateinit var voiceEq: Biquad

    private var envelope = 0f
    private var gateGain = 0.03f

    private var denoiseEnvelope = 0f
    private var denoiseGain = 0.20f

    private var envelopeRelease = 0f
    private var gateAttack = 0f
    private var gateRelease = 0f

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat,
    ): AudioProcessor.AudioFormat {
        // La cámara entrega G.711 mono que Media3 decodifica a PCM16.
        // Si aparece otro formato, dejamos que Media3 omita este procesador.
        if (
            inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.channelCount != 1
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }

        return inputAudioFormat
    }

    override fun onFlush() {
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8_000)

        highPass = Biquad.highPass(sampleRateHz, 80.0, 0.707)

        notch60 = Biquad.peaking(sampleRateHz, 60.0, 10.0, -24.0)
        notch120 = Biquad.peaking(sampleRateHz, 120.0, 10.0, -12.0)
        notch180 = Biquad.peaking(sampleRateHz, 180.0, 10.0, -18.0)
        notch300 = Biquad.peaking(sampleRateHz, 300.0, 10.0, -12.0)

        voiceEq = Biquad.peaking(sampleRateHz, 1800.0, 1.0, 3.0)

        envelope = 0f
        gateGain = 0.03f
        denoiseEnvelope = 0f
        denoiseGain = 0.20f

        envelopeRelease =
            exp(-1.0 / (0.120 * sampleRateHz)).toFloat()

        gateAttack =
            exp(-1.0 / (0.020 * sampleRateHz)).toFloat()

        gateRelease =
            exp(-1.0 / (0.350 * sampleRateHz)).toFloat()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return

        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val sampleCount = inputBuffer.remaining() / 2
        val output = replaceOutputBuffer(sampleCount * 2)
            .order(ByteOrder.LITTLE_ENDIAN)

        repeat(sampleCount) {
            var x = inputBuffer.short.toFloat() / 32768f

            // Limpieza espectral.
            x = highPass.process(x)
            x = notch60.process(x)
            x = notch120.process(x)
            x = notch180.process(x)
            x = notch300.process(x)

            // Equivalente ligero a afftdn nr=14:nf=-42.
            val denoiseAbs = abs(x)
            val denoiseEnvAttack =
                exp(-1.0 / (0.010 * sampleRateHz)).toFloat()
            val denoiseEnvRelease =
                exp(-1.0 / (0.220 * sampleRateHz)).toFloat()

            val denoiseEnvCoeff =
                if (denoiseAbs > denoiseEnvelope) denoiseEnvAttack
                else denoiseEnvRelease

            denoiseEnvelope =
                denoiseEnvCoeff * denoiseEnvelope +
                    (1f - denoiseEnvCoeff) * denoiseAbs

            val noiseLevel = 0.0080f
            val denoiseOpenLevel = 0.0240f

            val denoiseTarget = when {
                denoiseEnvelope <= noiseLevel -> 0.20f
                denoiseEnvelope >= denoiseOpenLevel -> 1.0f
                else -> {
                    val t =
                        ((denoiseEnvelope - noiseLevel) /
                            (denoiseOpenLevel - noiseLevel))
                            .coerceIn(0f, 1f)
                    0.20f + 0.80f * t * t
                }
            }

            val denoiseCoeff =
                if (denoiseTarget > denoiseGain) {
                    exp(-1.0 / (0.015 * sampleRateHz)).toFloat()
                } else {
                    exp(-1.0 / (0.300 * sampleRateHz)).toFloat()
                }

            denoiseGain =
                denoiseCoeff * denoiseGain +
                    (1f - denoiseCoeff) * denoiseTarget

            x *= denoiseGain
            x = voiceEq.process(x)

            // Detector continuo de nivel.
            val a = abs(x)
            envelope =
                if (a > envelope) {
                    a
                } else {
                    envelopeRelease * envelope +
                        (1f - envelopeRelease) * a
                }

            // Puerta suave: mantiene silencioso el ruido propio,
            // pero abre gradualmente para voces/sonidos débiles.
            val closeThreshold = 0.0012f
            val openThreshold = 0.0045f

            val targetGain = when {
                envelope <= closeThreshold -> 0.03f
                envelope >= openThreshold -> 1.0f
                else -> {
                    val t =
                        (envelope - closeThreshold) /
                            (openThreshold - closeThreshold)

                    0.03f + t * 0.97f
                }
            }

            val coeff =
                if (targetGain > gateGain) gateAttack else gateRelease

            gateGain =
                coeff * gateGain +
                    (1f - coeff) * targetGain

            x *= gateGain

            // Compresión + ganancia final tipo "Voz Clara".
            val threshold = 0.012f
            val ratio = 3f

            val ax = abs(x)
            if (ax > threshold) {
                val compressed =
                    threshold + (ax - threshold) / ratio

                x = if (x < 0f) -compressed else compressed
            }

            x *= 4.0f

            // Limitador anti-clipping.
            x = x.coerceIn(-0.95f, 0.95f)

            output.putShort(
                (x * 32767f)
                    .toInt()
                    .coerceIn(
                        Short.MIN_VALUE.toInt(),
                        Short.MAX_VALUE.toInt(),
                    )
                    .toShort()
            )
        }

        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }

    override fun onReset() {
        envelope = 0f
        gateGain = 0.03f
    }

    private class Biquad(
        private val b0: Float,
        private val b1: Float,
        private val b2: Float,
        private val a1: Float,
        private val a2: Float,
    ) {
        private var x1 = 0f
        private var x2 = 0f
        private var y1 = 0f
        private var y2 = 0f

        fun process(x0: Float): Float {
            val y0 =
                b0 * x0 +
                    b1 * x1 +
                    b2 * x2 -
                    a1 * y1 -
                    a2 * y2

            x2 = x1
            x1 = x0
            y2 = y1
            y1 = y0

            return y0
        }

        companion object {
            fun highPass(
                sampleRate: Int,
                frequency: Double,
                q: Double,
            ): Biquad {
                val w0 =
                    2.0 * PI * frequency / sampleRate.toDouble()

                val c = cos(w0)
                val alpha = sin(w0) / (2.0 * q)

                return normalized(
                    (1.0 + c) / 2.0,
                    -(1.0 + c),
                    (1.0 + c) / 2.0,
                    1.0 + alpha,
                    -2.0 * c,
                    1.0 - alpha,
                )
            }

            fun peaking(
                sampleRate: Int,
                frequency: Double,
                q: Double,
                gainDb: Double,
            ): Biquad {
                val a = 10.0.pow(gainDb / 40.0)

                val w0 =
                    2.0 * PI * frequency / sampleRate.toDouble()

                val alpha = sin(w0) / (2.0 * q)
                val c = cos(w0)

                return normalized(
                    1.0 + alpha * a,
                    -2.0 * c,
                    1.0 - alpha * a,
                    1.0 + alpha / a,
                    -2.0 * c,
                    1.0 - alpha / a,
                )
            }

            private fun normalized(
                b0: Double,
                b1: Double,
                b2: Double,
                a0: Double,
                a1: Double,
                a2: Double,
            ): Biquad =
                Biquad(
                    (b0 / a0).toFloat(),
                    (b1 / a0).toFloat(),
                    (b2 / a0).toFloat(),
                    (a1 / a0).toFloat(),
                    (a2 / a0).toFloat(),
                )
        }
    }
}
