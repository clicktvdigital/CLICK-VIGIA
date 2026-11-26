package com.voidnullvalue.icseelocal.ui.components

import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sd
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.voidnullvalue.icseelocal.ui.theme.IcseeMotion
import com.voidnullvalue.icseelocal.ui.theme.statusColors
import com.voidnullvalue.icseelocal.video.RtspPlayerState
import com.voidnullvalue.icseelocal.video.isOnAir
import kotlinx.coroutines.delay

/**
 * Modern Media3 RTSP surface with a translucent, auto-hiding control overlay.
 *
 * The [ExoPlayer] is owned by the caller (typically [com.voidnullvalue.icseelocal.video.RtspStreamManager]);
 * this composable only binds a [PlayerView] and draws chrome.
 */
@UnstableApi
@Composable
fun CameraStreamPlayer(
    exoPlayer: ExoPlayer,
    playbackState: RtspPlayerState,
    modifier: Modifier = Modifier,
    title: String? = null,
    mainStream: Boolean = true,
    muted: Boolean = false,
    recording: Boolean = false,
    recordElapsedLabel: String? = null,
    bitrateLabel: String? = null,
    showOverlay: Boolean = true,
    overlayInitiallyVisible: Boolean = true,
    fullscreen: Boolean = false,
    onBindPlayerView: ((PlayerView?) -> Unit)? = null,
    onToggleMute: (() -> Unit)? = null,
    onToggleQuality: (() -> Unit)? = null,
    onSnapshot: (() -> Unit)? = null,
    onToggleRecording: (() -> Unit)? = null,
    onReconnect: (() -> Unit)? = null,
    onFullscreen: (() -> Unit)? = null,
    onExitFullscreen: (() -> Unit)? = null,
    onEnterPip: (() -> Unit)? = null,
    onOverlayVisibilityChanged: ((Boolean) -> Unit)? = null,
    /**
     * Android TV / TV Box remote: overlay buttons get the neon focus ring and a label
     * with their colour-key shortcut, the first button takes focus when the bar opens,
     * the bar stays up while the remote is used, and the video surface does not steal
     * focus (touch/mouse taps still toggle the bar).
     */
    tvControls: Boolean = false,
    /** Bump to open the overlay from outside (e.g. OK on the remote → "Controles"). */
    showControlsRequest: Int = 0,
) {
    var chromeVisible by remember { mutableStateOf(overlayInitiallyVisible) }
    val statusColors = MaterialTheme.statusColors
    // Any key press inside the overlay restarts the auto-hide timer on TV.
    var interaction by remember { mutableStateOf(0) }
    val firstButtonFocus = remember { FocusRequester() }

    LaunchedEffect(showControlsRequest) {
        if (showControlsRequest > 0 && showOverlay) chromeVisible = true
    }

    LaunchedEffect(chromeVisible, showOverlay, fullscreen, playbackState, interaction) {
        onOverlayVisibilityChanged?.invoke(chromeVisible)
        if (showOverlay && chromeVisible) {
            delay(if (tvControls) TV_CONTROLS_AUTO_HIDE_MS else IcseeMotion.CONTROLS_AUTO_HIDE_MS)
            chromeVisible = false
        }
    }

    // TV: put the remote's focus on the first bottom button as soon as the bar opens.
    LaunchedEffect(chromeVisible, tvControls) {
        if (tvControls && chromeVisible) {
            delay(80)
            runCatching { firstButtonFocus.requestFocus() }
        }
    }

    // Keep chrome up while reconnecting / errors so the user can act.
    LaunchedEffect(playbackState) {
        when (playbackState) {
            is RtspPlayerState.Reconnecting,
            is RtspPlayerState.Offline,
            is RtspPlayerState.AuthenticationFailed,
            is RtspPlayerState.Error,
            // TV: the status scrim already shows the state; opening the bar here would
            // pull the remote's focus away from the video (PTZ/Zoom) behind the user's back.
            -> if (!tvControls) chromeVisible = true
            else -> Unit
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .then(
                if (tvControls) {
                    Modifier
                        .pointerInput(showOverlay) {
                            detectTapGestures { if (showOverlay) chromeVisible = !chromeVisible }
                        }
                        .onPreviewKeyEvent { ev ->
                            interaction++
                            // BACK with the bar open closes only the bar (the arrows return to
                            // the video); a second BACK leaves full screen as before.
                            if (chromeVisible && ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK) {
                                if (ev.nativeKeyEvent.action == android.view.KeyEvent.ACTION_UP) chromeVisible = false
                                true
                            } else {
                                false
                            }
                        }
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (showOverlay) chromeVisible = !chromeVisible
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        PlayerSurface(
            exoPlayer = exoPlayer,
            onBindPlayerView = onBindPlayerView,
            modifier = Modifier.fillMaxSize(),
        )

        StatusScrim(playbackState)

        if (showOverlay) {
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(IcseeMotion.overlayEnter),
                exit = fadeOut(IcseeMotion.overlayExit),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(Modifier.fillMaxSize()) {
                    // Top gradient + status
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                                ),
                            )
                            .then(if (fullscreen) Modifier.statusBarsPadding() else Modifier)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (fullscreen && onExitFullscreen != null) {
                                OverlayIconButton(Icons.Default.Close, "Salir de pantalla completa", onExitFullscreen, tv = tvControls, tvLabel = "Salir")
                            }
                            Column(Modifier.weight(1f)) {
                                if (title != null) {
                                    Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PlaybackStatusChip(playbackState)
                                    if (bitrateLabel != null) {
                                        Text(bitrateLabel, color = Color.White.copy(0.7f), fontSize = 11.sp)
                                    }
                                    if (recording) {
                                        Text(
                                            recordElapsedLabel?.let { "REC $it" } ?: "REC",
                                            color = statusColors.recording,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            if (onEnterPip != null) {
                                OverlayIconButton(Icons.Default.PictureInPictureAlt, "Ventana flotante", onEnterPip, tv = tvControls)
                            }
                        }
                    }

                    if (tvControls) {
                        Text(
                            "Barra de controles · ◀ ▶ elegir · OK activar · Atrás: volver al vídeo",
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 104.dp)
                                .background(Color.Black.copy(alpha = 0.6f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    // Bottom controls
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)),
                                ),
                            )
                            .padding(horizontal = 10.dp, vertical = 12.dp)
                            // ◀ ▶ walk the bottom buttons in order before leaving the bar.
                            .focusGroup(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onToggleQuality != null) {
                            OverlayIconButton(
                                if (mainStream) Icons.Default.Hd else Icons.Default.Sd,
                                if (mainStream) "Cambiar a calidad SD" else "Cambiar a calidad HD",
                                onToggleQuality,
                                tv = tvControls,
                                tvLabel = if (mainStream) "Resolución HD" else "Resolución SD",
                                keyColor = TvKeyBlue,
                                focusRequester = firstButtonFocus,
                            )
                        }
                        if (onToggleMute != null) {
                            OverlayIconButton(
                                if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                if (muted) "Activar sonido" else "Silenciar",
                                onToggleMute,
                                tv = tvControls,
                                tvLabel = if (muted) "Audio: no" else "Audio: sí",
                                keyColor = TvKeyYellow,
                                focusRequester = if (onToggleQuality == null) firstButtonFocus else null,
                            )
                        }
                        if (onSnapshot != null) {
                            OverlayIconButton(
                                Icons.Default.CameraAlt, "Captura", onSnapshot,
                                tv = tvControls, tvLabel = "Foto", keyColor = TvKeyRed,
                            )
                        }
                        if (onToggleRecording != null) {
                            OverlayIconButton(
                                if (recording) Icons.Default.Stop else Icons.Default.Videocam,
                                if (recording) "Detener grabación" else "Grabar vídeo",
                                onToggleRecording,
                                tint = if (recording) statusColors.recording else Color.White,
                                tv = tvControls,
                                tvLabel = if (recording) "Detener vídeo" else "Vídeo",
                                keyColor = TvKeyGreen,
                            )
                        }
                        if (onReconnect != null && !playbackState.isOnAir) {
                            OverlayIconButton(Icons.Default.Refresh, "Reconectar video", onReconnect, tv = tvControls, tvLabel = "Reconectar")
                        }
                        if (!fullscreen && onFullscreen != null) {
                            OverlayIconButton(Icons.Default.Fullscreen, "Pantalla completa", onFullscreen)
                        }
                    }
                }
            }
        }
    }
}

@UnstableApi
@Composable
private fun PlayerSurface(
    exoPlayer: ExoPlayer,
    onBindPlayerView: ((PlayerView?) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                playerView?.let { it.player = null; it.player = exoPlayer }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            // Capture list thumb while the player is still attached — clearing
            // player first leaves TextureView/SurfaceView with nothing to copy.
            onBindPlayerView?.invoke(null)
            playerView?.player = null
        }
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            (android.view.LayoutInflater.from(ctx)
                .inflate(com.voidnullvalue.icseelocal.R.layout.player_view_texture, null, false) as PlayerView)
                .apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    player = exoPlayer
                    useController = false
                    // The video is a classic View inside Compose: keep it out of D-pad focus
                    // so the remote never gets "lost" inside it on TV.
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    playerView = this
                    onBindPlayerView?.invoke(this)
                }
        },
        update = { v ->
            if (v.player !== exoPlayer) v.player = exoPlayer
            playerView = v
            onBindPlayerView?.invoke(v)
        },
    )
}

@Composable
private fun StatusScrim(state: RtspPlayerState) {
    val statusColors = MaterialTheme.statusColors
    when (state) {
        is RtspPlayerState.Live -> Unit
        is RtspPlayerState.Idle -> {
            Text("En espera", color = Color.White.copy(0.6f))
        }
        is RtspPlayerState.Connecting -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = statusColors.buffering, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                Spacer(Modifier.size(8.dp))
                Text("Conectando…", color = Color.White.copy(0.8f), fontSize = 13.sp)
            }
        }
        is RtspPlayerState.Buffering -> {
            CircularProgressIndicator(color = statusColors.buffering, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        }
        is RtspPlayerState.Reconnecting -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = statusColors.reconnecting, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                Spacer(Modifier.size(8.dp))
                Text("Reconectando…", color = statusColors.reconnecting, fontSize = 13.sp)
            }
        }
        is RtspPlayerState.AuthenticationFailed -> {
            Text("Falló el acceso: ${state.message}", color = statusColors.authFailed, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
        }
        is RtspPlayerState.Offline -> {
            Text("Sin conexión: ${state.message}", color = statusColors.offline, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
        }
        is RtspPlayerState.Error -> {
            Text("Error de video: ${state.message}", color = statusColors.authFailed, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
        }
    }
}

@Composable
fun PlaybackStatusChip(state: RtspPlayerState) {
    val statusColors = MaterialTheme.statusColors
    val (dot, label) = when (state) {
        is RtspPlayerState.Live -> statusColors.live to "EN VIVO"
        is RtspPlayerState.Buffering -> statusColors.buffering to "CARGANDO"
        is RtspPlayerState.Connecting -> statusColors.buffering to "CONECTANDO"
        is RtspPlayerState.Reconnecting -> statusColors.reconnecting to "RECONECTANDO"
        is RtspPlayerState.AuthenticationFailed -> statusColors.authFailed to "ACCESO FALLIDO"
        is RtspPlayerState.Offline -> statusColors.offline to "SIN CONEXIÓN"
        is RtspPlayerState.Error -> statusColors.authFailed to "ERROR"
        is RtspPlayerState.Idle -> statusColors.offline to "EN ESPERA"
    }
    Row(
        Modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
        Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

/** Overlay auto-hide on TV: long enough to read the labels and move with the D-pad. */
private const val TV_CONTROLS_AUTO_HIDE_MS = 8_000L

/** Colour keys of the remote (KEYCODE_PROG_RED/GREEN/YELLOW/BLUE) shown next to each label. */
val TvKeyRed = Color(0xFFFF3B30)
val TvKeyGreen = Color(0xFF34C759)
val TvKeyYellow = Color(0xFFFFCC00)
val TvKeyBlue = Color(0xFF0A84FF)

@Composable
private fun OverlayIconButton(
    icon: ImageVector,
    desc: String,
    onClick: () -> Unit,
    tint: Color = Color.White,
    tv: Boolean = false,
    tvLabel: String? = null,
    keyColor: Color? = null,
    focusRequester: FocusRequester? = null,
) {
    val button: @Composable () -> Unit = {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(if (tv) Modifier.tvFocusRing(CircleShape) else Modifier)
                .size(if (tv) 52.dp else 44.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)),
        ) {
            Icon(icon, desc, tint = tint, modifier = Modifier.size(if (tv) 26.dp else 22.dp))
        }
    }
    if (!tv || tvLabel == null) {
        button()
        return
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        button()
        Row(
            Modifier.padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (keyColor != null) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(keyColor))
            }
            Text(tvLabel, color = Color.White, fontSize = 12.sp, maxLines = 1)
        }
    }
}
