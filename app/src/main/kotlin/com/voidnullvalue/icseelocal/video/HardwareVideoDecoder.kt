package com.voidnullvalue.icseelocal.video

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.view.Surface
import java.nio.ByteBuffer

/**
 * Thin wrapper around [MediaCodec] for rendering an Annex-B elementary
 * stream directly to a [Surface]. Only instantiated once [CodecProbe] (or a
 * future confirmed source) has actually identified a codec -- see
 * PROTOCOL_NOTES.md: this app has not yet observed real H.264/H.265 start
 * codes in the target camera's stream, so this class exists and is
 * structurally correct but is not wired to fabricated codec parameters.
 */
class HardwareVideoDecoder(
    private val codec: DetectedCodec,
    private val surface: Surface,
    private val width: Int = 1920,
    private val height: Int = 1080,
) {
    private var mediaCodec: MediaCodec? = null
    private var renderAnchorNs: Long? = null
    private var renderAnchorPtsUs: Long = 0L
    @Volatile private var playbackSpeed: Float = 1f

    fun start() {
        require(codec != DetectedCodec.UNKNOWN) { "cannot start a decoder for an unknown codec" }
        val mime = when (codec) {
            DetectedCodec.H264 -> MediaFormat.MIMETYPE_VIDEO_AVC
            DetectedCodec.H265 -> MediaFormat.MIMETYPE_VIDEO_HEVC
            DetectedCodec.UNKNOWN -> error("unreachable")
        }
        val format = MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            // DVR playback I-frames can be substantially larger than live frames.
            // Give MediaCodec enough input room so a complete key frame is not
            // rejected just because the codec chose a small default buffer.
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 4 * 1024 * 1024)
        }
        val mc = MediaCodec.createDecoderByType(mime)
        mc.configure(format, surface, null, 0)
        mc.start()
        mediaCodec = mc
        renderAnchorNs = null
        renderAnchorPtsUs = 0L
    }

    /**
     * Feeds one Annex-B access unit to MediaCodec.
     *
     * Important: always drain decoder output while waiting for an input buffer.
     * The previous implementation returned immediately when dequeueInputBuffer()
     * briefly had no slot available. Once that happened, output was no longer
     * drained and playback could freeze permanently after a few seconds.
     */
    fun submitFrame(data: ByteArray, presentationTimeUs: Long): Boolean {
        val mc = mediaCodec ?: return false
        val deadline = System.nanoTime() + INPUT_WAIT_NS

        while (System.nanoTime() < deadline) {
            // Releasing output buffers gives MediaCodec room to accept more input.
            drainOutput()

            val index = mc.dequeueInputBuffer(INPUT_TIMEOUT_US)
            if (index < 0) continue

            val buffer: ByteBuffer = mc.getInputBuffer(index) ?: continue
            if (data.size > buffer.capacity()) return false

            buffer.clear()
            buffer.put(data)
            mc.queueInputBuffer(index, 0, data.size, presentationTimeUs, 0)

            // Render anything that became available immediately.
            drainOutput()
            return true
        }

        // One final drain prevents a transient full queue from becoming a
        // permanent stall; the caller can recover on the next frame/IDR.
        drainOutput()
        return false
    }

    fun setPlaybackSpeed(speed: Float) {
        playbackSpeed = speed.coerceIn(0.5f, 4f)
        // Re-anchor so changing 1x/2x/4x does not cause a large timing jump.
        renderAnchorNs = null
        renderAnchorPtsUs = 0L
    }

    /**
     * Drains decoded output using each frame presentation timestamp.
     * DVRIP can deliver an archived clip much faster than real time; timed
     * release prevents 60-90 seconds of video from flashing by in a few seconds.
     */
    fun drainOutput(): Int {
        val mc = mediaCodec ?: return 0
        val info = MediaCodec.BufferInfo()
        var released = 0
        while (true) {
            when (val index = mc.dequeueOutputBuffer(info, OUTPUT_TIMEOUT_US)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> break
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED, MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> continue
                else -> {
                    if (index < 0) break
                    val now = System.nanoTime()
                    var anchor = renderAnchorNs
                    if (anchor == null) {
                        // Jitter cushion: show the first frame ~1 s after it arrives, so Wi-Fi
                        // bursts with pauses of up to ~1 s never leave the screen without a frame.
                        anchor = now + JITTER_BUFFER_NS
                        renderAnchorNs = anchor
                        renderAnchorPtsUs = info.presentationTimeUs
                    }
                    val mediaDeltaNs =
                        (info.presentationTimeUs - renderAnchorPtsUs).coerceAtLeast(0L) * 1_000L
                    var targetNs = anchor + (mediaDeltaNs / playbackSpeed).toLong()
                    if (targetNs < now - MAX_LATE_NS) {
                        // Longer stall than the cushion: restart the clock with the cushion
                        // rebuilt, instead of reanchoring with no margin and stuttering again.
                        anchor = now + REANCHOR_CUSHION_NS
                        renderAnchorNs = anchor
                        renderAnchorPtsUs = info.presentationTimeUs
                        targetNs = anchor
                    }
                    // Pace here instead of queueing frames seconds ahead. DVR clips arrive
                    // in bursts faster than real time; with no cap every output buffer ended
                    // up parked on the Surface, input starved for >1.5 s, frames were dropped
                    // until the next I-frame and FHD/SD playback stuttered. Blocking this
                    // (non-UI) feeder thread back-pressures the socket, so nothing is lost.
                    val leadNs = targetNs - System.nanoTime()
                    if (leadNs > MAX_LEAD_NS) {
                        val sleepMs = ((leadNs - MAX_LEAD_NS) / 1_000_000L).coerceAtMost(MAX_PACE_SLEEP_MS)
                        if (sleepMs > 0) {
                            try {
                                Thread.sleep(sleepMs)
                            } catch (_: InterruptedException) {
                                Thread.currentThread().interrupt()
                            }
                        }
                    }
                    mc.releaseOutputBuffer(index, targetNs)
                    released++
                }
            }
        }
        return released
    }

    fun release() {
        runCatching { mediaCodec?.stop() }
        runCatching { mediaCodec?.release() }
        mediaCodec = null
        renderAnchorNs = null
        renderAnchorPtsUs = 0L
    }

    companion object {
        private const val INPUT_TIMEOUT_US = 10_000L
        private const val OUTPUT_TIMEOUT_US = 2_000L
        private const val INPUT_WAIT_NS = 1_500_000_000L
        /** Absorbs DVR bursts with Wi-Fi pauses up to ~1 s (measured jitter 400-900 ms). */
        private const val JITTER_BUFFER_NS = 1_000_000_000L
        private const val REANCHOR_CUSHION_NS = 700_000_000L
        private const val MAX_LATE_NS = 600_000_000L
        /** Frames are handed to the Surface at most this far ahead of their display time. */
        private const val MAX_LEAD_NS = 120_000_000L
        private const val MAX_PACE_SLEEP_MS = 1_000L
    }
}
