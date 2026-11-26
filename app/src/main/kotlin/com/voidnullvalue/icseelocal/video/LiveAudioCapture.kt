package com.voidnullvalue.icseelocal.video

import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

class LiveAudioCapture : TeeAudioProcessor.AudioBufferSink {
    private val lock = Any()
    private var output = ByteArrayOutputStream()

    @Volatile
    var sampleRate: Int = 8000
        private set

    @Volatile
    var channelCount: Int = 1
        private set

    @Volatile
    var encoding: Int = 0
        private set

    @Volatile
    var capturing: Boolean = false
        private set

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        this.sampleRate = sampleRateHz
        this.channelCount = channelCount
        this.encoding = encoding
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!capturing || !buffer.hasRemaining()) return
        val copy = ByteArray(buffer.remaining())
        buffer.duplicate().get(copy)
        synchronized(lock) {
            if (capturing) output.write(copy)
        }
    }

    fun startCapture() {
        synchronized(lock) {
            output.reset()
            capturing = true
        }
    }

    fun stopCapture(): ByteArray {
        synchronized(lock) {
            capturing = false
            return output.toByteArray()
        }
    }

    fun cancelCapture() {
        synchronized(lock) {
            capturing = false
            output.reset()
        }
    }
}
