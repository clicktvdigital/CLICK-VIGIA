package com.voidnullvalue.icseelocal.video

import com.voidnullvalue.icseelocal.BuildConfig

import android.content.Context
import android.net.Uri
import android.net.TrafficStats
import android.os.Process
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.min
import kotlin.random.Random

/**
 * Playback lifecycle for live RTSP, separate from DVRIP [com.voidnullvalue.icseelocal.model.ConnectionState].
 */
sealed interface RtspPlayerState {
    data object Idle : RtspPlayerState
    data object Connecting : RtspPlayerState
    data object Buffering : RtspPlayerState
    /** Actively receiving and rendering live media. */
    data object Live : RtspPlayerState
    data object Reconnecting : RtspPlayerState
    data class AuthenticationFailed(val message: String) : RtspPlayerState
    data class Offline(val message: String) : RtspPlayerState
    data class Error(val message: String) : RtspPlayerState

    /** Backward-compatible alias used by existing UI checks. */
    companion object {
        @Deprecated("Use Live", ReplaceWith("Live"))
        val Playing: RtspPlayerState get() = Live
    }
}

/** True when the stream is considered on-air for keep-awake / PiP. */
val RtspPlayerState.isOnAir: Boolean
    get() = this is RtspPlayerState.Live || this is RtspPlayerState.Buffering || this is RtspPlayerState.Reconnecting

/**
 * Media3 RTSP lifecycle manager: low-latency LoadControl, TCP-first cascade,
 * and RTSP-only exponential-backoff reconnect (never re-logins DVRIP).
 *
 * Owns one [ExoPlayer]; call [release] when permanently done.
 */
@UnstableApi
class RtspStreamManager(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow<RtspPlayerState>(RtspPlayerState.Idle)
    val state: StateFlow<RtspPlayerState> = _state.asStateFlow()

    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    private val _bitrateBps = MutableStateFlow(0L)
    val bitrateBps: StateFlow<Long> = _bitrateBps.asStateFlow()

    /** Observed app-wide traffic per second (LAN + Internet, all sockets of this app).
     * These are NOT the exclusive camera stream speed or ISP connection bandwidth.
     * -1 means Android's UID counters are unsupported/unavailable.
     */
    private val _appReceiveBps = MutableStateFlow(-1L)
    val appReceiveBps: StateFlow<Long> = _appReceiveBps.asStateFlow()
    private val _appTransmitBps = MutableStateFlow(-1L)
    val appTransmitBps: StateFlow<Long> = _appTransmitBps.asStateFlow()
    private var lastAppRxBytes = TrafficStats.getUidRxBytes(Process.myUid())
    private var lastAppTxBytes = TrafficStats.getUidTxBytes(Process.myUid())
    private var lastAppTrafficAt = SystemClock.elapsedRealtime()
    private val appTrafficPoller = object : Runnable {
        override fun run() {
            if (released) return
            val now = SystemClock.elapsedRealtime()
            val rx = TrafficStats.getUidRxBytes(Process.myUid())
            val tx = TrafficStats.getUidTxBytes(Process.myUid())
            val elapsed = now - lastAppTrafficAt
            // Independently sample the app: recordings/downloads can still transfer data
            // when the live RTSP player is stopped or its UI is not rendering frames.
            _appReceiveBps.value = calculateObservedBps(lastAppRxBytes, rx, elapsed)
            _appTransmitBps.value = calculateObservedBps(lastAppTxBytes, tx, elapsed)
            lastAppRxBytes = rx
            lastAppTxBytes = tx
            lastAppTrafficAt = now
            mainHandler.postDelayed(this, 1_000L)
        }
    }

    private val _mainStream = MutableStateFlow(true)
    val mainStream: StateFlow<Boolean> = _mainStream.asStateFlow()

    val liveAudioCapture = LiveAudioCapture()

    private val renderersFactory = object : DefaultRenderersFactory(appContext) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioOutputPlaybackParameters: Boolean,
        ): AudioSink {
            val voiceClear = VoiceClearAudioProcessor()
            val tee = TeeAudioProcessor(liveAudioCapture)
            return DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf(voiceClear, tee))
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParameters)
                .build()
        }
    }
        .setEnableDecoderFallback(true)
        .setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            // Pixel 6's c2.exynos.hevc.decoder can advertise support for these
            // camera streams and then fail every graphic-block allocation with
            // codec error 0xe. Prefer Android's software HEVC implementation;
            // keep the platform's normal ordering for audio and other formats.
            // TV/TV Box profiles (MStar/Amlogic/Rockchip, often armv7 with little RAM) keep
            // the hardware HEVC decoder: software HEVC at FHD stutters there.
            val selector = if (mimeType.equals("video/hevc", ignoreCase = true) && !BuildConfig.PROFILE_TV) {
                MediaCodecSelector.PREFER_SOFTWARE
            } else {
                MediaCodecSelector.DEFAULT
            }
            selector.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
        }

    /** Low target buffers for live IP cams — reduces glass-to-glass latency.
     *  Constraints: minBufferMs >= bufferForPlaybackMs and
     *  minBufferMs >= bufferForPlaybackAfterRebufferMs (DefaultLoadControl asserts). */
    private val loadControl = DefaultLoadControl.Builder()
        .apply {
            if (BuildConfig.PROFILE_TV) {
                // TV: low-latency live buffer (screen is watched in real time, LAN is local).
                setBufferDurationsMs(
                    /* minBufferMs = */ 1_500,
                    /* maxBufferMs = */ 5_000,
                    /* bufferForPlaybackMs = */ 500,
                    /* bufferForPlaybackAfterRebufferMs = */ 1_000,
                )
            } else {
                setBufferDurationsMs(
                    /* minBufferMs = */ 4_000,
                    /* maxBufferMs = */ 12_000,
                    /* bufferForPlaybackMs = */ 1_000,
                    /* bufferForPlaybackAfterRebufferMs = */ 2_500,
                )
            }
        }
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()

    /** Rebuffer timestamps while live; on TV, 3 stalls in 60 s drop main -> sub stream. */
    private val rebufferTimes = ArrayDeque<Long>()

    private fun noteRebuffer() {
        if (!BuildConfig.PROFILE_TV || !_mainStream.value) return
        val now = android.os.SystemClock.elapsedRealtime()
        rebufferTimes.addLast(now)
        while (rebufferTimes.isNotEmpty() && now - rebufferTimes.first() > 60_000L) rebufferTimes.removeFirst()
        if (rebufferTimes.size >= 3) {
            rebufferTimes.clear()
            Log.i("CLICK_VIGIA_TV", "Rebuffering repeatedly on main stream; switching to sub-stream")
            mainHandler.post { setMainStream(false) }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> {
                    reconnectAttempt = 0
                    if (exoPlayer.playWhenReady) {
                        _state.value = RtspPlayerState.Live
                    }
                }
                Player.STATE_BUFFERING -> {
                    val current = _state.value
                    if (current is RtspPlayerState.Live) noteRebuffer()
                    if (current is RtspPlayerState.Live || current is RtspPlayerState.Buffering) {
                        _state.value = RtspPlayerState.Buffering
                    } else if (current !is RtspPlayerState.Reconnecting) {
                        _state.value = RtspPlayerState.Connecting
                    }
                }
                Player.STATE_ENDED, Player.STATE_IDLE -> {
                    // Handled by stop() / error path
                }
            }
        }

        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            Log.i("ICSEE_FORMAT", "VIDEO_REAL=${videoSize.width}x${videoSize.height}")
        }

        override fun onPlayerError(error: PlaybackException) {
            handlePlaybackError(error)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying && exoPlayer.playbackState == Player.STATE_READY) {
                reconnectAttempt = 0
                _state.value = RtspPlayerState.Live
            }
        }

        override fun onSurfaceSizeChanged(width: Int, height: Int) {
            if (width <= 0 || height <= 0) return
            val pending = pendingSurfaceAttempt ?: return
            pendingSurfaceAttempt = null
            playAttempt(pending)
        }
    }

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext, renderersFactory)
        .setLoadControl(loadControl)
        .build()
        .apply {
            volume = 1f
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            addListener(playerListener)
            addAnalyticsListener(object : AnalyticsListener {
                override fun onBandwidthEstimate(
                    eventTime: AnalyticsListener.EventTime,
                    totalLoadTimeMs: Int,
                    totalBytesLoaded: Long,
                    bitrateEstimate: Long,
                ) {
                    if (bitrateEstimate > 0) _bitrateBps.value = bitrateEstimate
                }
            })
        }

    private data class Attempt(
        val url: String,
        val forceTcp: Boolean,
        val mainStream: Boolean,
    )

    private data class SessionParams(
        val host: String,
        val port: Int,
        val username: String,
        val password: String,
        val channel: Int,
        val mainStream: Boolean,
        val preferFactoryRtspAccount: Boolean,
        val tryGenericPaths: Boolean = false,
    )

    private var attempts: List<Attempt> = emptyList()
    private var attemptIndex = 0
    private var session: SessionParams? = null
    private var reconnectAttempt = 0
    private var released = false
    private var reconnectRunnable: Runnable? = null
    private var pendingSurfaceAttempt: Attempt? = null

    /**
     * Frozen-picture watchdog. Some TV SoCs (MStar/Amlogic hardware decoders) keep the
     * RTSP socket busy — the app shows traffic and the player stays READY — while the
     * decoder stops delivering frames, so the image (and the camera's burned-in clock)
     * freezes. If no new frame is rendered for [FREEZE_TIMEOUT_MS] while live, restart
     * the session; on TV, a second freeze on the main stream within 2 min drops to the
     * low-latency sub-stream.
     */
    private var lastRenderedFrames = -1
    private var lastFrameProgressAt = 0L
    private val freezeTimes = ArrayDeque<Long>()
    private val frameWatchdog = object : Runnable {
        override fun run() {
            if (released) return
            val now = SystemClock.elapsedRealtime()
            val counters = exoPlayer.videoDecoderCounters
            val rendered = counters?.let { it.ensureUpdated(); it.renderedOutputBufferCount } ?: -1
            val live = _state.value is RtspPlayerState.Live && exoPlayer.isPlaying
            if (!live || rendered < 0 || rendered != lastRenderedFrames) {
                lastRenderedFrames = rendered
                lastFrameProgressAt = now
            } else if (now - lastFrameProgressAt >= FREEZE_TIMEOUT_MS) {
                lastFrameProgressAt = now
                onVideoFrozen(now)
            }
            mainHandler.postDelayed(this, 1_000L)
        }
    }

    private fun onVideoFrozen(now: Long) {
        freezeTimes.addLast(now)
        while (freezeTimes.isNotEmpty() && now - freezeTimes.first() > 120_000L) freezeTimes.removeFirst()
        if (BuildConfig.PROFILE_TV && _mainStream.value && freezeTimes.size >= 2) {
            freezeTimes.clear()
            Log.w("CLICK_VIGIA_TV", "Video frozen twice on main stream; switching to sub-stream")
            setMainStream(false)
        } else {
            Log.w("CLICK_VIGIA_TV", "No new video frame for ${FREEZE_TIMEOUT_MS} ms while live; restarting RTSP")
            reconnect()
        }
    }

    init {
        mainHandler.postDelayed(appTrafficPoller, 1_000L)
        mainHandler.postDelayed(frameWatchdog, 2_000L)
    }

    fun setMuted(mute: Boolean) {
        _muted.value = mute
        exoPlayer.volume = if (mute) 0f else 1f
    }

    fun setVolume(level: Float) {
        val v = level.coerceIn(0f, 1f)
        if (v > 0.01f) _muted.value = false
        exoPlayer.volume = if (_muted.value) 0f else v
    }

    fun toggleMute() = setMuted(!_muted.value)

    fun setPlayWhenReady(play: Boolean) {
        exoPlayer.playWhenReady = play
    }

    /**
     * Switch HD (main) / SD (sub) and restart the cascade with the same session.
     */
    fun setMainStream(main: Boolean) {
        val s = session ?: return
        if (_mainStream.value == main) return
        _mainStream.value = main
        cancelReconnect()
        start(
            host = s.host,
            port = s.port,
            username = s.username,
            password = s.password,
            channel = s.channel,
            mainStream = main,
            preferFactoryRtspAccount = s.preferFactoryRtspAccount,
            tryGenericPaths = s.tryGenericPaths,
        )
    }

    fun toggleStreamQuality() = setMainStream(!_mainStream.value)

    fun start(
        host: String,
        port: Int,
        username: String,
        password: String,
        channel: Int,
        mainStream: Boolean = true,
        preferFactoryRtspAccount: Boolean = false,
        tryGenericPaths: Boolean = false,
    ) {
        if (released) return
        cancelReconnect()
        reconnectAttempt = 0
        val params = SessionParams(host, port, username, password, channel, mainStream, preferFactoryRtspAccount, tryGenericPaths)
        session = params
        _mainStream.value = mainStream
        attempts = buildAttempts(params)
        attemptIndex = 0
        playAttempt(attempts.firstOrNull() ?: return)
    }

    /** Manual reconnect from UI — resets backoff and restarts cascade. */
    fun reconnect() {
        val s = session ?: return
        cancelReconnect()
        reconnectAttempt = 0
        start(
            host = s.host,
            port = s.port,
            username = s.username,
            password = s.password,
            channel = s.channel,
            mainStream = s.mainStream,
            preferFactoryRtspAccount = s.preferFactoryRtspAccount,
            tryGenericPaths = s.tryGenericPaths,
        )
    }

    /**
     * Vendor (Xiongmai/NETIP) URLs first, exactly as before. Cameras found by the
     * LAN scan WITHOUT NETIP also get the common generic RTSP paths (standard
     * `user:pass@` form), TCP only, so a non-Xiongmai camera can still play
     * without lengthening the cascade for the existing NETIP cameras.
     */
    private fun buildAttempts(s: SessionParams): List<Attempt> {
        val creds = credentialOrder(s.username, s.password, s.preferFactoryRtspAccount)
        val streamOrder = if (s.mainStream) listOf(true, false) else listOf(false)
        return buildList {
            for (forceTcp in listOf(true, false)) {
                for (useMain in streamOrder) {
                    for ((user, pass) in creds) {
                        add(
                            Attempt(
                                url = RtspUrlBuilder.build(s.host, s.port, user, pass, s.channel, useMain),
                                forceTcp = forceTcp,
                                mainStream = useMain,
                            ),
                        )
                    }
                }
            }
            if (s.tryGenericPaths) {
                val (user, pass) = creds.first()
                for (useMain in streamOrder) {
                    RtspUrlBuilder.genericCandidates(s.host, s.port, user, pass, s.channel, useMain).forEach { url ->
                        add(Attempt(url = url, forceTcp = true, mainStream = useMain))
                    }
                }
            }
        }.distinctBy { it.url to it.forceTcp }
    }

    private fun credentialOrder(
        username: String,
        password: String,
        preferFactory: Boolean,
    ): List<Pair<String, String>> {
        val user = username to password
        val factory = RtspUrlBuilder.FALLBACK_USERNAME to RtspUrlBuilder.FALLBACK_PASSWORD
        return when {
            preferFactory || username.isBlank() -> listOf(factory, user).distinct()
            else -> listOf(user, factory).distinct()
        }
    }

    private fun playAttempt(attempt: Attempt) {
        if (released) return
        if (_state.value !is RtspPlayerState.Reconnecting) {
            _state.value = RtspPlayerState.Connecting
        }
        // The ViewModel can discover the RTSP endpoint before Compose has
        // created PlayerView's output surface. Starting Exynos HEVC against
        // that transient surface permanently disconnects its BufferQueue
        // (codec error 0xe), even after the view appears. Wait for Media3's
        // surface callback instead.
        if (exoPlayer.surfaceSize.width <= 0 || exoPlayer.surfaceSize.height <= 0) {
            pendingSurfaceAttempt = attempt
            return
        }
        pendingSurfaceAttempt = null
        // Report the stream ACTUALLY being tried: the cascade may fall back from HD to
        // SD, and the UI's resolution toggle must start from the real state.
        _mainStream.value = attempt.mainStream
        val mediaSource = RtspMediaSource.Factory()
            .setForceUseRtpTcp(attempt.forceTcp)
            .setTimeoutMs(TCP_FALLBACK_TIMEOUT_MS)
            .createMediaSource(MediaItem.fromUri(Uri.parse(attempt.url)))
        // Fully tear down the failed renderer before another URL/transport is
        // prepared. Replacing a source directly after a codec error can retain a
        // dying output surface and rapidly exhaust Exynos graphic buffers.
        if (exoPlayer.mediaItemCount > 0) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        if (!_muted.value) exoPlayer.volume = 1f
    }

    private fun handlePlaybackError(error: PlaybackException) {
        if (released) return

        if (isDecoderCapabilityError(error)) {
            val subIdx = attempts.indexOfFirst { !it.mainStream }
            if (subIdx >= 0 && attemptIndex < subIdx) {
                attemptIndex = subIdx
                _mainStream.value = false
                playAttempt(attempts[subIdx])
                return
            }
            // A decoder/surface failure is local to the phone. Trying every
            // credential and UDP/TCP combination cannot repair it and can create
            // overlapping codec teardown/allocation on affected Pixels.
            _state.value = RtspPlayerState.Error(friendlyError(error))
            return
        }

        val next = attempts.getOrNull(attemptIndex + 1)
        if (next != null) {
            attemptIndex++
            playAttempt(next)
            return
        }

        if (isAuthError(error)) {
            _state.value = RtspPlayerState.AuthenticationFailed(friendlyError(error))
            return
        }

        scheduleReconnect(friendlyError(error))
    }

    private fun scheduleReconnect(lastError: String) {
        if (session == null || released) {
            _state.value = RtspPlayerState.Offline(lastError)
            return
        }
        if (reconnectAttempt >= MAX_RECONNECT_ATTEMPTS) {
            _state.value = RtspPlayerState.Offline(lastError)
            return
        }
        _state.value = RtspPlayerState.Reconnecting
        val delayMs = reconnectDelayMs(reconnectAttempt)
        val nextAttempt = reconnectAttempt + 1
        cancelReconnect()
        val runnable = Runnable {
            reconnectRunnable = null
            val s = session ?: return@Runnable
            if (released) return@Runnable
            reconnectAttempt = nextAttempt
            _state.value = RtspPlayerState.Reconnecting
            attempts = buildAttempts(s)
            attemptIndex = 0
            playAttempt(attempts.firstOrNull() ?: return@Runnable)
        }
        reconnectRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun reconnectDelayMs(attempt: Int): Long {
        val exp = min(MAX_BACKOFF_MS, BASE_BACKOFF_MS * (1L shl attempt.coerceAtMost(6)))
        val jitter = Random.nextLong(0, JITTER_MS)
        return exp + jitter
    }

    private fun cancelReconnect() {
        reconnectRunnable?.let { mainHandler.removeCallbacks(it) }
        reconnectRunnable = null
    }

    fun stop() {
        cancelReconnect()
        pendingSurfaceAttempt = null
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        attempts = emptyList()
        attemptIndex = 0
        reconnectAttempt = 0
        _state.value = RtspPlayerState.Idle
        _bitrateBps.value = 0L
        // Keep the traffic poller active: DVR playback and downloads may continue.
    }

    fun release() {
        released = true
        mainHandler.removeCallbacks(appTrafficPoller)
        mainHandler.removeCallbacks(frameWatchdog)
        cancelReconnect()
        pendingSurfaceAttempt = null
        session = null
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
        _state.value = RtspPlayerState.Idle
    }

    private fun isAuthError(error: PlaybackException): Boolean {
        var t: Throwable? = error
        var depth = 0
        while (t != null && depth < 6) {
            val m = t.message.orEmpty()
            if (m.contains("401", ignoreCase = true) ||
                m.contains("403", ignoreCase = true) ||
                m.contains("Unauthorized", ignoreCase = true) ||
                m.contains("authentication", ignoreCase = true)
            ) {
                return true
            }
            t = t.cause
            depth++
        }
        return error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
    }

    private fun isDecoderCapabilityError(error: PlaybackException): Boolean {
        if (error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
        ) {
            return true
        }
        var t: Throwable? = error
        var depth = 0
        while (t != null && depth < 6) {
            val m = t.message.orEmpty()
            if (m.contains("NO_EXCEEDS_CAPABILITIES", ignoreCase = true) ||
                m.contains("Decoder init failed", ignoreCase = true) ||
                m.contains("MediaCodecVideoDecoderException", ignoreCase = true) ||
                m.contains("Decoder failed", ignoreCase = true) ||
                m.contains("Error 0xe", ignoreCase = true) ||
                m.contains("EXCEEDS_CAPABILITIES", ignoreCase = true)
            ) {
                return true
            }
            t = t.cause
            depth++
        }
        return false
    }

    private fun friendlyError(error: PlaybackException): String {
        // Keep the technical exception in Logcat for diagnostics, but never force
        // raw English Media3 messages into the normal Spanish UI.
        Log.w("ICSEE_RTSP", "Error de reproducción RTSP", error)
        return when {
            isDecoderCapabilityError(error) ->
                "No se pudo decodificar el video de la cámara en este dispositivo. " +
                    "Se intentó automáticamente el flujo de menor carga."
            isAuthError(error) ->
                "La cámara rechazó las credenciales de video RTSP."
            else ->
                "Se interrumpió el video de la cámara. La aplicación intentará reconectarlo automáticamente."
        }
    }

    companion object {
        private const val TCP_FALLBACK_TIMEOUT_MS = 8_000L
        private const val BASE_BACKOFF_MS = 1_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private const val JITTER_MS = 750L
        private const val MAX_RECONNECT_ATTEMPTS = 12
        private const val FREEZE_TIMEOUT_MS = 6_000L
    }
}

/**
 * Backward-compatible name used throughout the live ViewModel.
 * Prefer [RtspStreamManager] for new call sites.
 */
@Deprecated("Use RtspStreamManager", ReplaceWith("RtspStreamManager"))
typealias RtspVideoPlayer = RtspStreamManager
