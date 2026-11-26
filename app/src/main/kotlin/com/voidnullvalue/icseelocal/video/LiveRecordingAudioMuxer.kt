package com.voidnullvalue.icseelocal.video

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

internal object LiveRecordingAudioMuxer {

    fun mux(videoFile: File, pcmBytes: ByteArray): Boolean {
        if (!videoFile.exists() || pcmBytes.size < 2) return false

        val sampleCount = pcmBytes.size / 2
        if (sampleCount == 0) return false

        val pcm = ShortArray(sampleCount)
        var j = 0
        var i = 0
        while (i + 1 < pcmBytes.size && j < pcm.size) {
            pcm[j++] = ((pcmBytes[i].toInt() and 0xFF) or
                (pcmBytes[i + 1].toInt() shl 8)).toShort()
            i += 2
        }

        val aac = XmClipAudio.encodePcm16(pcm) ?: return false
        val temp = File(videoFile.parentFile, videoFile.nameWithoutExtension + "_av.mp4")
        if (temp.exists()) temp.delete()

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        return try {
            extractor.setDataSource(videoFile.absolutePath)

            var videoTrack = -1
            for (t in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(t)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videoTrack = t
                    break
                }
            }
            if (videoTrack < 0) return false

            extractor.selectTrack(videoTrack)
            val videoFormat = extractor.getTrackFormat(videoTrack)

            muxer = MediaMuxer(
                temp.absolutePath,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            )

            val videoOut = muxer.addTrack(videoFormat)
            val audioOut = XmClipAudio.addToMuxer(muxer, aac)
            muxer.start()

            val buffer = ByteBuffer.allocate(2 * 1024 * 1024)
            val info = MediaCodec.BufferInfo()

            var videoDone = false
            var ai = 0

            while (!videoDone || ai < aac.samples.size) {
                val vPts = if (!videoDone) extractor.sampleTime else Long.MAX_VALUE
                val aPts = if (ai < aac.samples.size) ai * aac.sampleDurUs else Long.MAX_VALUE

                if (!videoDone && vPts >= 0 && vPts <= aPts) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)

                    if (size < 0) {
                        videoDone = true
                    } else {
                        val flags =
                            if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0)
                                MediaCodec.BUFFER_FLAG_KEY_FRAME
                            else 0

                        info.set(0, size, vPts, flags)
                        muxer.writeSampleData(videoOut, buffer, info)

                        if (!extractor.advance()) videoDone = true
                    }
                } else if (ai < aac.samples.size) {
                    val sample = aac.samples[ai]
                    info.set(0, sample.size, aPts, 0)
                    muxer.writeSampleData(audioOut, ByteBuffer.wrap(sample), info)
                    ai++
                } else {
                    videoDone = true
                }
            }

            muxer.stop()
            muxer.release()
            muxer = null
            extractor.release()

            if (!temp.exists() || temp.length() < 1000) return false

            if (!videoFile.delete()) return false
            if (!temp.renameTo(videoFile)) return false

            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { extractor.release() }
            runCatching { muxer?.release() }
            if (temp.exists()) temp.delete()
        }
    }
}
