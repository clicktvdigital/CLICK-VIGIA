package com.voidnullvalue.icseelocal.ui.live

import android.Manifest
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.East
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.North
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.South
import androidx.compose.material.icons.filled.SouthEast
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.West
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import com.voidnullvalue.icseelocal.ui.components.tvFocusRing
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.voidnullvalue.icseelocal.config.CameraLighting
import com.voidnullvalue.icseelocal.model.ConnectionState
import com.voidnullvalue.icseelocal.model.StreamType
import com.voidnullvalue.icseelocal.ptz.PtzCommand
import com.voidnullvalue.icseelocal.ui.MainActivity
import com.voidnullvalue.icseelocal.ui.components.CameraStreamPlayer
import com.voidnullvalue.icseelocal.ui.components.PlaybackStatusChip
import com.voidnullvalue.icseelocal.ui.devicemanagement.DeviceManagementViewModel
import com.voidnullvalue.icseelocal.ui.devicemanagement.EventPhotoPreviewDialog
import com.voidnullvalue.icseelocal.ui.devicemanagement.RecordedFile
import com.voidnullvalue.icseelocal.ui.devicemanagement.RecordingDayTimeline
import com.voidnullvalue.icseelocal.video.isOnAir
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val OverlayBg = Color(0x99000000)

private enum class LiveBottomTab { Controls, Recordings, Saved }

@UnstableApi
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LiveControlScreen(
    cameraId: String,
    onOpenDiagnostics: () -> Unit,
    onOpenDeviceManagement: () -> Unit,
    onOpenImageSettings: () -> Unit,
    onOpenMotionDetect: () -> Unit,
    onOpenFullRecordings: () -> Unit,
    onOpenAvTalk: (() -> Unit)?,
    onBack: () -> Unit,
    viewModel: LiveControlViewModel = viewModel(),
    deviceManagementViewModel: DeviceManagementViewModel = viewModel(),
) {
    val camera by viewModel.camera.collectAsState()
    val state by viewModel.connectionState.collectAsState()
    val speed by viewModel.speedStep.collectAsState()
    val talking by viewModel.talking.collectAsState()
    val talkError by viewModel.talkError.collectAsState()
    val rtspState by viewModel.rtspState.collectAsState()
    val danceModeTriggered by viewModel.danceModeTriggered.collectAsState()
    val muted by viewModel.muted.collectAsState()
    val appReceiveBps by viewModel.appReceiveBps.collectAsState()
    val appTransmitBps by viewModel.appTransmitBps.collectAsState()
    val mainStream by viewModel.mainStream.collectAsState()
    val cruiseActive by viewModel.cruiseActive.collectAsState()
    val cruiseIntervalSeconds by viewModel.cruiseIntervalSeconds.collectAsState()
    val lightingCaps by viewModel.lightingCaps.collectAsState()
    var showSensitivityDialog by remember { mutableStateOf(false) }
    var showDurationDialog by remember { mutableStateOf(false) }
    var showLightingDialog by remember { mutableStateOf(false) }
    var sensitivityDraft by remember { mutableFloatStateOf(1f) }
    var durationDraft by remember { mutableFloatStateOf(60f) }
    val statusToast by viewModel.statusToast.collectAsState()
    val recording by viewModel.recording.collectAsState()
    val recordElapsedMs by viewModel.recordElapsedMs.collectAsState()
    val presetThumbs by viewModel.presetThumbPaths.collectAsState()
    val presetThumbEpoch by viewModel.presetThumbEpoch.collectAsState()
    val dmState by deviceManagementViewModel.state.collectAsState()
    val context = LocalContext.current
    var showTrafficDetails by remember { mutableStateOf(false) }
    val currentNetwork by produceState(initialValue = inspectActiveNetwork(context), key1 = context) {
        while (true) {
            value = inspectActiveNetwork(context)
            kotlinx.coroutines.delay(3_000L) // Passive OS status. No ping or DVRIP login.
        }
    }
    if (showTrafficDetails) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showTrafficDetails = false },
            title = { Text("Conexión en tiempo real") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("↓ Descarga de la app: ${formatObservedRate(appReceiveBps)}")
                    Text("↑ Subida de la app: ${formatObservedRate(appTransmitBps)}")
                    Text("Red activa: ${currentNetwork.transport}")
                    Text("Internet: ${currentNetwork.internetLabel}")
                    Text(
                        "Video: " + when {
                            dmState.dvrPlaybackOpen -> "Reproducción de grabación"
                            rtspState is com.voidnullvalue.icseelocal.video.RtspPlayerState.Live -> "En vivo"
                            rtspState is com.voidnullvalue.icseelocal.video.RtspPlayerState.Buffering -> "Cargando"
                            rtspState is com.voidnullvalue.icseelocal.video.RtspPlayerState.Reconnecting -> "Reconectando"
                            else -> "No está reproduciendo"
                        },
                    )
                    Text(
                        "Las velocidades miden tráfico total de Camera Control (incluye LAN, " +
                        "video, controles y descargas), no solo la cámara ni la velocidad de tu proveedor. " +
                        "La conexión local puede funcionar aunque Internet no esté validado.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showTrafficDetails = false }) { Text("Cerrar") } },
        )
    }

    if (showLightingDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showLightingDialog = false },
            title = { Text("Funciones de iluminación") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Selecciona el modo para esta cámara. Se verificará el ajuste tras enviarlo.")
                    Text("Detectado: ${lightingCaps.summary}", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        showLightingDialog = false
                        viewModel.setLightingMode(CameraLighting.Mode.INTELLIGENT)
                    }) { Text("Automático · IR y color por movimiento") }
                    TextButton(onClick = {
                        showLightingDialog = false
                        viewModel.setLightingMode(CameraLighting.Mode.WHITE)
                    }) { Text("Color · luz blanca") }
                    TextButton(onClick = {
                        showLightingDialog = false
                        viewModel.setLightingMode(CameraLighting.Mode.INFRARED)
                    }) { Text("Infrarrojo · blanco y negro") }
                    Text(
                        "Los modos requieren el firmware compatible detectado por Camera Control; el video puede continuar aunque el control DVRIP esté temporalmente limitado.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLightingDialog = false }) { Text("Cerrar") }
            },
        )
    }

    if (showSensitivityDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showSensitivityDialog = false },
            title = { Text("Sensibilidad de la doble luz") },
            text = {
                Column {
                    val levels = listOf(1, 3, 6)
                    val labels = listOf("Baja", "Media", "Alta")
                    val index = sensitivityDraft.toInt().coerceIn(0, 2)
                    Text("${labels[index]} · nivel ${levels[index]}")
                    Slider(
                        value = sensitivityDraft,
                        onValueChange = { sensitivityDraft = it },
                        valueRange = 0f..2f,
                        steps = 1,
                    )
                    Text(
                        "Se conservan los demás parámetros de Camera.WhiteLight.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val level = listOf(1, 3, 6)[sensitivityDraft.toInt().coerceIn(0, 2)]
                    showSensitivityDialog = false
                    viewModel.setMotionLightSensitivity(level)
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showSensitivityDialog = false }) { Text("Cancelar") }
            },
        )
    }

    if (showDurationDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDurationDialog = false },
            title = { Text("Duración de la luz") },
            text = {
                Column {
                    Text("${durationDraft.toInt()} segundos")
                    Slider(
                        value = durationDraft,
                        onValueChange = { durationDraft = it },
                        valueRange = 10f..120f,
                        steps = 10,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showDurationDialog = false
                    viewModel.setMotionLightDuration(durationDraft.toInt())
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showDurationDialog = false }) { Text("Cancelar") }
            },
        )
    }

    val activity = context as? Activity
    var hasMicPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted
    }
    LaunchedEffect(Unit) {
        // TV: no dialog on entering the live view (it steals the remote); the permission
        // is still requested when "hablar" is actually used.
        if (!hasMicPermission && !com.voidnullvalue.icseelocal.ui.components.isTelevision(context)) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // On a TV the live view opens full screen; BACK shows the controls (D-pad navigable),
    // BACK again returns to the camera list.
    val tvDevice = remember { com.voidnullvalue.icseelocal.ui.components.isTelevision(context) }
    var fullscreen by remember { mutableStateOf(tvDevice) }
    var fsChromeVisible by remember { mutableStateOf(true) }
    // DVR playback bar (drawn over the recording): hides 3.5 s after the clip starts playing;
    // a tap, a press on any of its controls or the remote's OK brings it back. Paused, stopped
    // or still opening keeps it visible.
    var dvrChromeVisible by remember { mutableStateOf(true) }
    var dvrActivity by remember { mutableIntStateOf(0) }
    var dvrFocusRequest by remember { mutableIntStateOf(0) }
    val dvrFirstFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val dvrShown = dmState.dvrPlaybackOpen && dmState.dvrSelectedClip != null
    val dvrPlaying = dvrShown && dmState.dvrPlaybackPlaying
    // TV windowed (panoramic) has no full-screen key path: keep the bar up there.
    val dvrBarShown = dvrChromeVisible || !dvrPlaying || (tvDevice && !fullscreen)
    val tvVideoFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var tvMode by remember { mutableStateOf(TvRemoteMode.PTZ) }
    var tvHintVisible by remember { mutableStateOf(true) }
    // OK on the last remote mode opens the player's bottom bar (focus on its first button).
    var tvShowControls by remember { mutableStateOf(0) }
    // Short on-screen confirmation for the colour keys R/G/Y/B.
    var tvKeyFeedback by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tvKeyFeedback) {
        if (tvKeyFeedback != null) {
            kotlinx.coroutines.delay(2200)
            tvKeyFeedback = null
        }
    }
    LaunchedEffect(tvMode, fullscreen) {
        tvHintVisible = true
        kotlinx.coroutines.delay(5000)
        tvHintVisible = false
    }
    LaunchedEffect(fullscreen, tvDevice) {
        if (fullscreen && tvDevice) runCatching { tvVideoFocus.requestFocus() }
    }
    var menuOpen by remember { mutableStateOf(false) }
    var sendToScreenOpen by remember { mutableStateOf(false) }
    var bottomTab by remember { mutableStateOf(LiveBottomTab.Controls) }
    // Digital zoom (view transform — not PTZ optical zoom).
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampPan(raw: Offset, s: Float): Offset {
        if (s <= 1.01f || viewportSize.width == 0) return Offset.Zero
        val maxX = viewportSize.width * (s - 1f) / 2f
        val maxY = viewportSize.height * (s - 1f) / 2f
        return Offset(
            raw.x.coerceIn(-maxX, maxX),
            raw.y.coerceIn(-maxY, maxY),
        )
    }
    fun resetZoom() { scale = 1f; offset = Offset.Zero }
    fun toggleFullscreenFromDvr() {
        if (fullscreen) { resetZoom(); fullscreen = false } else fullscreen = true
    }
    fun bumpZoom(factor: Float) {
        val next = (scale * factor).coerceIn(1f, 5f)
        scale = next
        offset = clampPan(offset, next)
    }
    // TV: zoom requested from the phone remote ("Enviar a pantalla").
    LaunchedEffect(tvDevice) {
        if (tvDevice) {
            com.voidnullvalue.icseelocal.screenlink.ScreenLinkBus.zoom.collect { z ->
                when (z) {
                    "in" -> bumpZoom(1.25f)
                    "out" -> bumpZoom(0.8f)
                    else -> resetZoom()
                }
            }
        }
    }

    var localMedia by remember { mutableStateOf<List<com.voidnullvalue.icseelocal.storage.LocalMediaItem>>(emptyList()) }
    var localMediaPlayUri by remember { mutableStateOf<String?>(null) }
    var localMediaImageUri by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(statusToast) {
        if (statusToast != null) {
            kotlinx.coroutines.delay(2500)
            viewModel.clearStatusToast()
        }
    }
    // V16: start a lightweight TODAY recording query as soon as the camera is
    // authenticated. This makes the Grabaciones tab feel immediate without
    // querying/downloading the whole SD card or generating every thumbnail at once.
    LaunchedEffect(state) {
        if (state is ConnectionState.Authenticated) {
            deviceManagementViewModel.preloadTodayRecordings()
        }
    }
    LaunchedEffect(bottomTab) {
        if (bottomTab == LiveBottomTab.Saved) {
            localMedia = withContext(Dispatchers.IO) {
                com.voidnullvalue.icseelocal.storage.LocalMediaLibrary.listAll(context)
            }
        }
    }
    // TV windowed (panoramic panel after BACK): the remote starts on the action row,
    // never on nothing.
    val tvPanelFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(fullscreen, tvDevice) {
        if (tvDevice && !fullscreen) {
            kotlinx.coroutines.delay(250)
            runCatching { tvPanelFocus.requestFocus() }
        }
    }
    // TV: when the bar closes, give the remote back to the video (PTZ/Zoom/Encuadre).
    LaunchedEffect(fullscreen, fsChromeVisible, tvDevice) {
        if (fullscreen && tvDevice && !fsChromeVisible) runCatching { tvVideoFocus.requestFocus() }
    }
    LaunchedEffect(fullscreen, fsChromeVisible) {
        // On TV the player times its own bar (longer, reset by the remote).
        if (fullscreen && fsChromeVisible && !tvDevice) {
            kotlinx.coroutines.delay(3500)
            fsChromeVisible = false
        }
    }

    // DVR auto-hide: restarts when playback starts/stops or the user touches the bar.
    LaunchedEffect(dvrPlaying, dvrActivity) {
        if (dvrPlaying) {
            kotlinx.coroutines.delay(3500)
            dvrChromeVisible = false
        } else {
            dvrChromeVisible = true
        }
    }
    LaunchedEffect(dvrFocusRequest) {
        if (dvrFocusRequest == 0) return@LaunchedEffect
        kotlinx.coroutines.delay(60)
        runCatching { dvrFirstFocus.requestFocus() }
    }
    // TV: when the DVR bar hides, the remote goes back to the video (PTZ/Zoom/Encuadre).
    LaunchedEffect(dvrBarShown) {
        if (tvDevice && fullscreen && dvrShown && !dvrBarShown) runCatching { tvVideoFocus.requestFocus() }
    }

    val exclusiveSdMedia = dmState.dvrPlaybackOpen ||
        dmState.downloadingClip != null ||
        dmState.playBuffering
    DisposableEffect(exclusiveSdMedia) {
        if (exclusiveSdMedia) viewModel.pauseLiveForDvr()
        onDispose {
            if (exclusiveSdMedia) viewModel.resumeLiveAfterDvr()
        }
    }

    val keepAwake = fullscreen ||
        rtspState.isOnAir ||
        dmState.dvrPlaybackOpen ||
        dmState.playUri != null ||
        dmState.playBuffering ||
        localMediaPlayUri != null ||
        localMediaImageUri != null
    DisposableEffect(keepAwake) {
        val window = activity?.window
        if (keepAwake && window != null) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val mainActivity = activity as? MainActivity
    DisposableEffect(rtspState.isOnAir) {
        mainActivity?.setPipEligible(rtspState.isOnAir)
        onDispose { mainActivity?.setPipEligible(false) }
    }

    // Immersive chrome + force landscape in fullscreen. configChanges on the
    // Activity keeps the nav stack alive across the orientation change.
    // Phone DVR fullscreen: landscape from the sensor so the clip fills the screen when the
    // phone is turned. Live fullscreen keeps FULL_USER.
    val dvrLandscapeLock = fullscreen && dvrShown && !tvDevice
    DisposableEffect(fullscreen, dvrLandscapeLock) {
        val window = activity?.window
        if (fullscreen) {
            activity?.requestedOrientation = if (dvrLandscapeLock) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_FULL_USER
            }
            fsChromeVisible = !tvDevice
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                WindowInsetsControllerCompat(window, window.decorView).let { c ->
                    c.hide(WindowInsetsCompat.Type.systemBars())
                    c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, true)
                WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, true)
                WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Phone DVR: turning the phone to landscape fills the screen; turning back leaves it.
    val landscapeNow = LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val dvrShownNow by rememberUpdatedState(dvrShown)
    LaunchedEffect(landscapeNow) {
        if (!tvDevice && dvrShownNow) fullscreen = landscapeNow
    }

    BackHandler(enabled = fullscreen) {
        resetZoom()
        fullscreen = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AnimatedVisibility(visible = !fullscreen) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0B0F14))
                        .statusBarsPadding()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(camera?.displayName ?: "En vivo", color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, fontSize = 15.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (dmState.dvrPlaybackOpen) {
                                Text(
                                    "● REPRODUCCIÓN DVR",
                                    color = Color(0xFF5EEAD4),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            } else {
                                PlaybackStatusChip(rtspState)
                            }
                            if (recording) {
                                Text("GRAB ${formatDuration(recordElapsedMs)}", color = Color(0xFFFF6B6B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(
                            text = "↓ ${formatObservedRate(appReceiveBps)}   ↑ ${formatObservedRate(appTransmitBps)}  ·  Detalles",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 11.sp,
                            maxLines = 2,
                            modifier = Modifier.clickable { showTrafficDetails = true },
                        )
                    }
                    // Phone: «Enviar a pantalla» lives in the controls panel (labelled, next to
                    // «Hablar»); the dialog is hosted here so it survives tab changes.
                    if (!tvDevice) {
                        val cam = camera
                        if (sendToScreenOpen && cam != null) {
                            SendToScreenDialog(
                                cameraHost = cam.host,
                                cameraChannel = cam.channel,
                                cameraName = cam.displayName,
                                onDismiss = { sendToScreenOpen = false },
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, "Más opciones", tint = Color.White)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Administrar cámara") }, onClick = { menuOpen = false; onOpenDeviceManagement() }, leadingIcon = { Icon(Icons.Default.Settings, null) })
                            DropdownMenuItem(text = { Text("Ajustes de imagen") }, onClick = { menuOpen = false; onOpenImageSettings() }, leadingIcon = { Icon(Icons.Default.LightMode, null) })
                            DropdownMenuItem(text = { Text("Detección de movimiento") }, onClick = { menuOpen = false; onOpenMotionDetect() }, leadingIcon = { Icon(Icons.Default.Sensors, null) })
                            DropdownMenuItem(text = { Text("Ocultar recuadro de detección") }, onClick = { menuOpen = false; viewModel.hideDetectionFrame() }, leadingIcon = { Icon(Icons.Default.Sensors, null) })
                            DropdownMenuItem(text = { Text("Diagnóstico") }, onClick = { menuOpen = false; onOpenDiagnostics() }, leadingIcon = { Icon(Icons.Default.Refresh, null) })
                            DropdownMenuItem(text = { Text("Autosoporte · analizar y recuperar") }, onClick = { menuOpen = false; viewModel.runAutoSupport(); onOpenDiagnostics() }, leadingIcon = { Icon(Icons.Default.RestartAlt, null) })
                            DropdownMenuItem(text = { Text("Funciones de iluminación…") }, onClick = { menuOpen = false; showLightingDialog = true }, leadingIcon = { Icon(Icons.Default.LightMode, null) })
                        }
                    }
                }
                statusToast?.let { msg ->
                    Text(
                        msg,
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1A2330))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // TV windowed (after BACK from full screen): panoramic split — video left,
        // controls/tabs right — instead of the phone column that stretched every
        // panel across the whole TV width. Phones keep the original column.
        val videoArea: @Composable (Modifier) -> Unit = { areaModifier ->
        Box(
            areaModifier
                .clip(if (fullscreen) RoundedCornerShape(0.dp) else RoundedCornerShape(0.dp))
                .then(
                    if (fullscreen && tvDevice) {
                        Modifier
                            .focusRequester(tvVideoFocus)
                            .focusable()
                            .onPreviewKeyEvent { ev ->
                                val native = ev.nativeKeyEvent
                                val down = ev.type == KeyEventType.KeyDown
                                val up = ev.type == KeyEventType.KeyUp
                                // Colour keys are shortcuts on top of the D-pad + OK path (never replace it),
                                // bar open or not: R foto · G vídeo · Y audio · B resolución.
                                when (native.keyCode) {
                                    android.view.KeyEvent.KEYCODE_PROG_RED -> {
                                        if (up) {
                                            viewModel.takeSnapshot()
                                            tvKeyFeedback = "Rojo · Foto"
                                        }
                                        return@onPreviewKeyEvent true
                                    }
                                    android.view.KeyEvent.KEYCODE_PROG_GREEN -> {
                                        if (up) {
                                            viewModel.toggleRecording()
                                            tvKeyFeedback = if (recording) "Verde · Vídeo detenido" else "Verde · Grabando vídeo"
                                        }
                                        return@onPreviewKeyEvent true
                                    }
                                    android.view.KeyEvent.KEYCODE_PROG_YELLOW -> {
                                        if (up) {
                                            viewModel.toggleMute()
                                            tvKeyFeedback = if (muted) "Amarillo · Audio activado" else "Amarillo · Audio silenciado"
                                        }
                                        return@onPreviewKeyEvent true
                                    }
                                    android.view.KeyEvent.KEYCODE_PROG_BLUE -> {
                                        if (up) {
                                            viewModel.setStreamType(if (mainStream) StreamType.SUB else StreamType.MAIN)
                                            tvKeyFeedback = if (mainStream) "Azul · Modo ligero (vuelve solo a Full HD en 3 min)" else "Azul · Full HD"
                                        }
                                        return@onPreviewKeyEvent true
                                    }
                                }
                                if (dvrShown) {
                                    val dvrNavKey = when (native.keyCode) {
                                        android.view.KeyEvent.KEYCODE_DPAD_UP,
                                        android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                                        android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                                        android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                                        android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                                        android.view.KeyEvent.KEYCODE_ENTER,
                                        android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> true
                                        else -> false
                                    }
                                    if (dvrBarShown) {
                                        // Bar on screen: keys go to focus so the D-pad can move across its controls.
                                        if (down) dvrActivity++
                                        return@onPreviewKeyEvent false
                                    }
                                    if (dvrNavKey) {
                                        // Bar hidden: arrows / OK bring it back and focus FHD (no PTZ while playing back).
                                        if (down) {
                                            dvrChromeVisible = true
                                            dvrActivity++
                                            dvrFocusRequest++
                                        }
                                        return@onPreviewKeyEvent true
                                    }
                                }
                                if (fsChromeVisible) return@onPreviewKeyEvent false
                                val step = viewportSize.width.coerceAtLeast(1) * 0.08f
                                when (native.keyCode) {
                                    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                                    android.view.KeyEvent.KEYCODE_ENTER,
                                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                        if (up) {
                                            val next = TvRemoteMode.entries.getOrNull(tvMode.ordinal + 1)
                                            if (next == null) {
                                                tvMode = TvRemoteMode.PTZ
                                                fsChromeVisible = true
                                                tvShowControls++
                                            } else {
                                                tvMode = next
                                            }
                                        }
                                        true
                                    }
                                    android.view.KeyEvent.KEYCODE_CHANNEL_UP,
                                    android.view.KeyEvent.KEYCODE_ZOOM_IN -> { if (down) bumpZoom(1.25f); true }
                                    android.view.KeyEvent.KEYCODE_CHANNEL_DOWN,
                                    android.view.KeyEvent.KEYCODE_ZOOM_OUT -> { if (down) bumpZoom(0.8f); true }
                                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY -> { if (up) viewModel.reconnectRtsp(); true }
                                    android.view.KeyEvent.KEYCODE_DPAD_UP,
                                    android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                                    android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                        val k = native.keyCode
                                        when (tvMode) {
                                            TvRemoteMode.PTZ -> {
                                                val cmd = when (k) {
                                                    android.view.KeyEvent.KEYCODE_DPAD_UP -> PtzCommand.DIRECTION_UP
                                                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> PtzCommand.DIRECTION_DOWN
                                                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> PtzCommand.DIRECTION_LEFT
                                                    else -> PtzCommand.DIRECTION_RIGHT
                                                }
                                                if (down && native.repeatCount == 0) viewModel.onPtzDown(cmd)
                                                if (up) viewModel.onPtzUp()
                                            }
                                            TvRemoteMode.ZOOM -> if (down) {
                                                val zoomIn = k == android.view.KeyEvent.KEYCODE_DPAD_UP || k == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
                                                bumpZoom(if (zoomIn) 1.15f else 1f / 1.15f)
                                            }
                                            TvRemoteMode.FRAME -> if (down) {
                                                // Arrow = look further that way, so the image moves the opposite way.
                                                val delta = when (k) {
                                                    android.view.KeyEvent.KEYCODE_DPAD_UP -> Offset(0f, step)
                                                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> Offset(0f, -step)
                                                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> Offset(step, 0f)
                                                    else -> Offset(-step, 0f)
                                                }
                                                offset = clampPan(offset + delta, scale)
                                            }
                                        }
                                        true
                                    }
                                    else -> false
                                }
                            }
                    } else {
                        Modifier
                    },
                ),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .onSizeChanged { viewportSize = it }
                    .pointerInput(fullscreen) {
                        detectTransformGestures(panZoomLock = true) { centroid, pan, zoom, _ ->
                            val oldScale = scale
                            val newScale = (oldScale * zoom).coerceIn(1f, 5f)
                            if (newScale <= 1.01f) {
                                scale = 1f
                                offset = Offset.Zero
                                return@detectTransformGestures
                            }
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val focus = Offset(centroid.x - cx, centroid.y - cy)
                            val ratio = newScale / oldScale
                            val zoomed = Offset(
                                offset.x * ratio + focus.x * (1f - ratio),
                                offset.y * ratio + focus.y * (1f - ratio),
                            )
                            scale = newScale
                            offset = clampPan(zoomed + pan, newScale)
                            if (fullscreen) fsChromeVisible = true
                        }
                    }
                    .pointerInput(fullscreen, dvrShown, dvrBarShown) {
                        if (fullscreen || dvrShown) {
                            detectTapGestures {
                                if (dvrShown) {
                                    if (dvrBarShown) dvrChromeVisible = false
                                    else {
                                        dvrChromeVisible = true
                                        dvrActivity++
                                    }
                                } else {
                                    fsChromeVisible = !fsChromeVisible
                                }
                            }
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            ) {
                if (dvrShown) {
                    // Keep ONE SurfaceView for the whole DVR session. Seek operations
                    // stop the current OPPlayBack and restart at the selected clock time,
                    // while reusing this Surface so decoder/surface allocations stay bounded.
                    // The picture keeps the clip's real aspect ratio (letterboxed, never stretched).
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val dvrAspect = dmState.dvrPlaybackAspectRatio.takeIf { it in 0.5f..3f } ?: 16f / 9f
                        val dvrFitsWidth = maxWidth.value / maxHeight.value.coerceAtLeast(1f) <= dvrAspect
                        androidx.compose.ui.viewinterop.AndroidView(
                            factory = { context ->
                                android.view.SurfaceView(context).apply {
                                    holder.addCallback(
                                        object : android.view.SurfaceHolder.Callback {
                                            override fun surfaceCreated(
                                                holder: android.view.SurfaceHolder,
                                            ) {
                                                deviceManagementViewModel.startDirectDvrPlayback(
                                                    holder.surface
                                                )
                                            }

                                            override fun surfaceChanged(
                                                holder: android.view.SurfaceHolder,
                                                format: Int,
                                                width: Int,
                                                height: Int,
                                            ) = Unit

                                            override fun surfaceDestroyed(
                                                holder: android.view.SurfaceHolder,
                                            ) {
                                                deviceManagementViewModel.stopDirectDvrPlayback(
                                                    close = false
                                                )
                                            }
                                        },
                                    )
                                }
                            },
                            modifier = (if (dvrFitsWidth) Modifier.fillMaxWidth() else Modifier.fillMaxHeight())
                                .aspectRatio(dvrAspect)
                                .align(Alignment.Center),
                        )
                    }

                    Column(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                    ) {
                        Text(
                            dmState.dvrSelectedTime ?: "Reproducción DVR",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                        )
                        dmState.dvrPlaybackStatus?.let {
                            Text(
                                it,
                                color = Color.White.copy(alpha = 0.84f),
                                fontSize = 11.sp,
                            )
                        }
                    }

                    var dvrScrubMs by remember(
                        dmState.dvrSelectedClip?.fileName,
                        dmState.dvrPlaybackOpen,
                    ) { mutableFloatStateOf(dmState.dvrPlaybackPositionMs.toFloat()) }
                    var dvrScrubbing by remember { mutableStateOf(false) }
                    LaunchedEffect(dmState.dvrPlaybackPositionMs, dvrScrubbing) {
                        if (!dvrScrubbing) dvrScrubMs = dmState.dvrPlaybackPositionMs.toFloat()
                    }
                    val dvrMaxMs = dmState.dvrPlaybackDurationMs.coerceAtLeast(1L)

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = dvrBarShown,
                            enter = fadeIn(tween(200)),
                            exit = fadeOut(tween(350)),
                        ) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                // Any touch on the bar (chips, slider, empty space) restarts the countdown.
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent(PointerEventPass.Initial)
                                            dvrActivity++
                                        }
                                    }
                                }
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() },
                                ) { dvrActivity++ }
                                .background(Color(0x99000000))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${formatDuration(dvrScrubMs.toLong())} / ${formatDuration(dmState.dvrPlaybackDurationMs)}",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { toggleFullscreenFromDvr() },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                        contentDescription = if (fullscreen) "Salir de pantalla completa" else "Pantalla completa",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                IconButton(
                                    onClick = deviceManagementViewModel::retryDirectDvrPlayback,
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = "Recargar reproducción",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { deviceManagementViewModel.stopDirectDvrPlayback(close = true) },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Cerrar reproducción y volver al en vivo",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Slider(
                                value = dvrScrubMs.coerceIn(0f, dvrMaxMs.toFloat()),
                                onValueChange = {
                                    dvrScrubbing = true
                                    dvrScrubMs = it
                                },
                                onValueChangeFinished = {
                                    dvrScrubbing = false
                                    deviceManagementViewModel.seekDvrPlayback(dvrScrubMs.toLong())
                                },
                                valueRange = 0f..dvrMaxMs.toFloat(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp),
                            )
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                // Quality: Full HD / Ligero. FHD takes focus when the bar is summoned by the remote.
                                DvrQualityChip(
                                    label = "FHD",
                                    selected = dmState.dvrPlaybackStreamType == 0,
                                    modifier = Modifier.focusRequester(dvrFirstFocus),
                                    onClick = { deviceManagementViewModel.setDvrPlaybackStreamType(0) },
                                )
                                DvrQualityChip(
                                    label = "Ligero",
                                    selected = dmState.dvrPlaybackStreamType == 1,
                                    onClick = { deviceManagementViewModel.setDvrPlaybackStreamType(1) },
                                )
                                listOf(0.5f, 1f, 2f, 4f).forEach { speed ->
                                    DvrQualityChip(
                                        label = com.voidnullvalue.icseelocal.ui.devicemanagement.dvrSpeedLabel(speed),
                                        selected = dmState.dvrPlaybackSpeed == speed,
                                        onClick = { deviceManagementViewModel.setDvrPlaybackSpeed(speed) },
                                    )
                                }
                            }
                        }
                    }
                    }
                } else {
                    CameraStreamPlayer(
                        exoPlayer = viewModel.rtspPlayer.exoPlayer,
                        playbackState = rtspState,
                        modifier = Modifier.fillMaxSize(),
                        title = if (fullscreen) camera?.displayName else null,
                        mainStream = mainStream,
                        muted = muted,
                        recording = recording,
                        recordElapsedLabel = if (recording) formatDuration(recordElapsedMs) else null,
                        bitrateLabel = "↓ ${formatObservedRate(appReceiveBps)}   ↑ ${formatObservedRate(appTransmitBps)} (app)",
                        showOverlay = true,
                        // TV: start with the bar closed so the remote lands on the video (PTZ);
                        // OK through the modes (or a tap) opens it.
                        overlayInitiallyVisible = fullscreen && !tvDevice,
                        fullscreen = fullscreen,
                        onBindPlayerView = viewModel::bindPlayerView,
                        onToggleMute = viewModel::toggleMute,
                        onToggleQuality = {
                            viewModel.setStreamType(
                                if (mainStream) StreamType.SUB else StreamType.MAIN,
                            )
                        },
                        onSnapshot = viewModel::takeSnapshot,
                        onToggleRecording = viewModel::toggleRecording,
                        onReconnect = viewModel::reconnectRtsp,
                        onFullscreen = { fullscreen = true },
                        onExitFullscreen = { resetZoom(); fullscreen = false },
                        // TV: no floating window (it traps the remote); phones keep PiP.
                        onEnterPip = if (tvDevice) null else ({ mainActivity?.enterPipIfEligible() }),
                        onOverlayVisibilityChanged = { visible ->
                            if (fullscreen) fsChromeVisible = visible
                        },
                        tvControls = tvDevice && fullscreen,
                        showControlsRequest = tvShowControls,
                    )
                }
            }

            // Legacy fullscreen top chrome removed — CameraStreamPlayer owns overlay.
            if (fullscreen) {
                statusToast?.let { msg ->
                    Text(
                        msg,
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 72.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(OverlayBg)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            if (fullscreen && tvDevice) {
                tvKeyFeedback?.let { msg ->
                    Text(
                        msg,
                        color = Color.White,
                        fontSize = 15.sp,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xCC000000))
                            .border(2.dp, com.voidnullvalue.icseelocal.ui.components.NeonFocus, RoundedCornerShape(12.dp))
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }
            // TV: always-visible mode badge, so the user knows what the arrows and OK do now.
            if (fullscreen && tvDevice && !fsChromeVisible && !tvHintVisible) {
                Text(
                    "Mando: ${tvMode.label} · OK: ${tvMode.next}",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 20.dp, top = 20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x99000000))
                        .border(1.dp, com.voidnullvalue.icseelocal.ui.components.NeonFocus, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            if (fullscreen && tvDevice && !fsChromeVisible && tvHintVisible) {
                Text(
                    "Mando: ${tvMode.label} · ${tvMode.hint}" +
                        (if (scale > 1.01f) " · Zoom ${"%.1f".format(scale)}×" else "") +
                        "\nOK hasta «Controles» y ◀▶ + OK en la barra · Atajos: Rojo foto · Verde vídeo · Amarillo audio · Azul resolución",
                    color = Color.White,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xCC000000))
                        .border(2.dp, com.voidnullvalue.icseelocal.ui.components.NeonFocus, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        }
        val lowerPanel: @Composable ColumnScope.() -> Unit = {
        if (!fullscreen) {
            // —— Action row directly under stream ——
            StreamActionRow(
                modifier = Modifier.focusRequester(tvPanelFocus),
                mainStream = mainStream,
                muted = muted,
                recording = recording,
                canResetZoom = scale > 1.01f,
                dvrPlayback = dmState.dvrPlaybackOpen,
                dmDvrStreamType = dmState.dvrPlaybackStreamType,
                onToggleQuality = {
                    if (dmState.dvrPlaybackOpen) {
                        deviceManagementViewModel.setDvrPlaybackStreamType(
                            if (dmState.dvrPlaybackStreamType == 0) 1 else 0,
                        )
                    } else {
                        viewModel.setStreamType(
                            if (mainStream) StreamType.SUB else StreamType.MAIN,
                        )
                    }
                },
                onReloadDvr = deviceManagementViewModel::retryDirectDvrPlayback,
                onToggleMute = viewModel::toggleMute,
                onSnapshot = viewModel::takeSnapshot,
                onToggleRecording = viewModel::toggleRecording,
                onZoomIn = { bumpZoom(1.25f) },
                onZoomOut = { bumpZoom(0.8f) },
                onResetZoom = { resetZoom() },
                onFullscreen = { fullscreen = true },
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                TabChip("Controles", bottomTab == LiveBottomTab.Controls, Modifier.weight(1f)) { bottomTab = LiveBottomTab.Controls }
                TabChip("Grabaciones", bottomTab == LiveBottomTab.Recordings, Modifier.weight(1f)) { bottomTab = LiveBottomTab.Recordings }
                TabChip("Guardados", bottomTab == LiveBottomTab.Saved, Modifier.weight(1f)) { bottomTab = LiveBottomTab.Saved }
                TabChip("Calendario", false, Modifier.weight(1f)) { onOpenFullRecordings() }

                if (bottomTab == LiveBottomTab.Saved) {
                    TextButton(onClick = {
                        localMedia = com.voidnullvalue.icseelocal.storage.LocalMediaLibrary.listAll(context)
                    }) { Text("Actualizar", fontSize = 12.sp, maxLines = 1) }
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(0.58f)
                    .background(MaterialTheme.colorScheme.surface),
            ) {
                when (bottomTab) {
                    LiveBottomTab.Controls -> ControlsPanel(
                        state = state,
                        talkError = talkError,
                        talking = talking,
                        hasMicPermission = hasMicPermission,
                        speed = speed,
                        cruiseActive = cruiseActive,
                        cruiseIntervalSeconds = cruiseIntervalSeconds,
                        lightingSummary = lightingCaps.summary,
                        doubleLightActive = lightingCaps.intelligentDoubleLight,
                        motionLightLevel = lightingCaps.motionLightLevel,
                        motionLightDurationSeconds = lightingCaps.motionLightDurationSeconds,
                        presetThumbs = presetThumbs,
                        presetThumbEpoch = presetThumbEpoch,
                        onReconnect = viewModel::reconnect,
                        onPtzDown = viewModel::onPtzDown,
                        onPtzUp = viewModel::onPtzUp,
                        onPtzCancel = viewModel::onPtzCancel,
                        onGotoPreset = viewModel::gotoPreset,
                        onSavePreset = viewModel::setPreset,
                        onOpenAvTalk = onOpenAvTalk,
                        onSendToScreen = if (!tvDevice && camera != null) ({ sendToScreenOpen = true }) else null,
                        onTalkPress = {
                            if (!hasMicPermission) micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            else viewModel.startTalk()
                        },
                        onTalkRelease = viewModel::stopTalk,
                        onSpeed = viewModel::setSpeedStep,
                        onToggleCruise = viewModel::toggleCruise,
                        onCycleCruiseInterval = viewModel::cycleCruiseInterval,
                        onSetLightAutomatic = { viewModel.setLightingMode(CameraLighting.Mode.INTELLIGENT) },
                        onSetLightColor = { viewModel.setLightingMode(CameraLighting.Mode.WHITE) },
                        onSetLightInfrared = { viewModel.setLightingMode(CameraLighting.Mode.INFRARED) },
                        onOpenLightSensitivity = {
                            sensitivityDraft = when (lightingCaps.motionLightLevel ?: 3) {
                                in Int.MIN_VALUE..1 -> 0f
                                in 2..3 -> 1f
                                else -> 2f
                            }
                            showSensitivityDialog = true
                        },
                        onOpenLightDuration = {
                            durationDraft = (lightingCaps.motionLightDurationSeconds ?: 60).toFloat()
                            showDurationDialog = true
                        },
                        onOpenMotionDetect = onOpenMotionDetect,
                    )
                    LiveBottomTab.Recordings -> LiveRecordingsPanel(
                        querying = dmState.recordingsQuerying,
                        clips = dmState.recordings,
                        selectedDay = dmState.selectedRecordingDay,
                        downloading = dmState.downloadingClip,
                        progress = dmState.downloadProgressBytes,
                        playBuffering = dmState.playBuffering,
                        error = dmState.errorMessage,
                        dvrOpen = dmState.dvrPlaybackOpen,
                        dvrTime = dmState.dvrSelectedTime,
                        dvrStatus = dmState.dvrPlaybackStatus,
                        onSelectDay = deviceManagementViewModel::selectRecordingDay,
                        onPreviousDay = deviceManagementViewModel::previousRecordingDay,
                        onNextDay = deviceManagementViewModel::nextRecordingDay,
                        onToday = deviceManagementViewModel::todayRecordingDay,
                        onRefresh = deviceManagementViewModel::refreshSelectedRecordingDay,
                        onSelectTime = deviceManagementViewModel::selectPlaybackTime,
                        onPlay = deviceManagementViewModel::playClip,
                        onDownload = deviceManagementViewModel::downloadClip,
                        onPhoto = deviceManagementViewModel::openEventPhoto,
                        onDvrSurfaceReady = deviceManagementViewModel::startDirectDvrPlayback,
                        onDvrSurfaceDestroyed = {
                            deviceManagementViewModel.stopDirectDvrPlayback(close = false)
                        },
                        onCloseDvr = {
                            deviceManagementViewModel.stopDirectDvrPlayback(close = true)
                        },
                        onPlayRange = deviceManagementViewModel::playTimeRange,
                        onDownloadRange = deviceManagementViewModel::downloadTimeRange,
                    )
                    LiveBottomTab.Saved -> SavedMediaPanel(
                        items = localMedia,
                        onOpen = { item ->
                            if (item.isVideo) {
                                localMediaImageUri = null
                                localMediaPlayUri = item.uri
                            } else {
                                localMediaPlayUri = null
                                localMediaImageUri = item.uri
                            }
                        },
                    )
                }
            }
        }
        }
        if (tvDevice && !fullscreen) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                videoArea(Modifier.weight(0.6f).fillMaxHeight())
                Column(Modifier.weight(0.4f).fillMaxHeight()) { lowerPanel() }
            }
        } else {
            videoArea(Modifier.fillMaxWidth().weight(if (fullscreen) 1f else 0.42f))
            lowerPanel()
        }
    }

    // Same viewer/state as Calendario: preview thumbnails before preparing/saving a JPEG.
    // No extra DVRIP session is created when the user switches to Fotos/Alarmas.
    if (dmState.photoEventClip != null) {
        EventPhotoPreviewDialog(
            title = dmState.photoEventClip?.beginTime.orEmpty(),
            previewPath = dmState.photoPreviewPath,
            fullPath = dmState.photoFullPath,
            savedUri = dmState.photoSavedUri,
            resolution = dmState.photoResolution,
            busy = dmState.photoBusy,
            error = dmState.photoError,
            onPrepare = deviceManagementViewModel::prepareEventPhoto,
            onSave = deviceManagementViewModel::savePreparedEventPhoto,
            onDismiss = deviceManagementViewModel::closeEventPhoto,
        )
    }

    if (dmState.playBuffering || dmState.playUri != null || dmState.playError != null) {
        com.voidnullvalue.icseelocal.ui.devicemanagement.ClipPlayerDialog(
            uri = dmState.playUri,
            buffering = dmState.playBuffering,
            progressBytes = dmState.playProgressBytes,
            title = dmState.playTitle,
            error = dmState.playError,
            onDismiss = deviceManagementViewModel::clearPlayUri,
        )
    }
    localMediaPlayUri?.let { uri ->
        com.voidnullvalue.icseelocal.ui.devicemanagement.ClipPlayerDialog(
            uri = uri,
            buffering = false,
            progressBytes = 0,
            title = "Video guardado",
            error = null,
            onDismiss = { localMediaPlayUri = null },
        )
    }
    localMediaImageUri?.let { uri ->
        SavedImageDialog(uri = uri, onDismiss = { localMediaImageUri = null })
    }

    if (danceModeTriggered) {
        FunkytownDanceDialog(
            onDismiss = { viewModel.stopDance(); viewModel.dismissDanceTrigger() },
            onStart = viewModel::startDance,
        )
    }
}

@Composable
private fun DvrQualityChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        label,
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        modifier = modifier
            .tvFocusRing(RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) Color(0xCC00695C)
                else Color(0x88000000),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    )
}

@Composable
private fun StreamActionRow(
    mainStream: Boolean,
    muted: Boolean,
    recording: Boolean,
    canResetZoom: Boolean,
    dvrPlayback: Boolean,
    dmDvrStreamType: Int,
    onToggleQuality: () -> Unit,
    onReloadDvr: () -> Unit,
    onToggleMute: () -> Unit,
    onSnapshot: () -> Unit,
    onToggleRecording: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionChip(
            label = if (dvrPlayback) {
                if (dmDvrStreamType == 0) "DVR FHD" else "DVR Ligero"
            } else if (mainStream) "FHD" else "Volver a FHD",
            icon = if ((dvrPlayback && dmDvrStreamType == 0) || (!dvrPlayback && mainStream)) Icons.Default.HighQuality else Icons.Default.Hd,
            enabled = true,
            onClick = onToggleQuality,
        )
        if (dvrPlayback) {
            ActionIcon(Icons.Default.Refresh, onReloadDvr)
        }
        ActionIcon(if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, onToggleMute)
        ActionIcon(Icons.Default.CameraAlt, onSnapshot)
        ActionIcon(
            Icons.Default.Videocam,
            onToggleRecording,
            tint = if (recording) Color(0xFFFF6B6B) else MaterialTheme.colorScheme.onSurface,
        )
        ActionIcon(Icons.Default.ZoomIn, onZoomIn)
        ActionIcon(Icons.Default.ZoomOut, onZoomOut)
        if (canResetZoom) {
            ActionIcon(Icons.Default.RestartAlt, onResetZoom)
        }
        ActionIcon(Icons.Default.Fullscreen, onFullscreen)
    }
}

@Composable
private fun HoldToTalkButton(
    talking: Boolean,
    hasMicPermission: Boolean,
    onTalkPress: () -> Unit,
    onTalkRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val talkBg by animateColorAsState(
        if (talking) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        label = "Hablar",
    )
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .tvFocusRing(RoundedCornerShape(22.dp))
            // Remote: focus with the D-pad, hold OK = talk, release OK = stop.
            .onPreviewKeyEvent { ev ->
                val code = ev.nativeKeyEvent.keyCode
                val isOk = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                    code == android.view.KeyEvent.KEYCODE_ENTER ||
                    code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                if (!isOk) return@onPreviewKeyEvent false
                when (ev.type) {
                    KeyEventType.KeyDown -> if (ev.nativeKeyEvent.repeatCount == 0) onTalkPress()
                    KeyEventType.KeyUp -> onTalkRelease()
                }
                true
            }
            .focusable()
            .graphicsLayer {
                val s = if (talking) 0.97f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(22.dp))
            .background(talkBg)
            .pointerInput(hasMicPermission) {
                awaitEachGesture {
                    awaitFirstDown()
                    onTalkPress()
                    waitForUpOrCancellation()
                    onTalkRelease()
                }
            }
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Mic, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            if (talking) "Hablando…" else "Hablar",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ControlsPanel(
    state: ConnectionState,
    talkError: String?,
    talking: Boolean,
    hasMicPermission: Boolean,
    speed: Int,
    cruiseActive: Boolean,
    cruiseIntervalSeconds: Int,
    lightingSummary: String,
    doubleLightActive: Boolean,
    motionLightLevel: Int?,
    motionLightDurationSeconds: Int?,
    presetThumbs: Map<Int, String>,
    presetThumbEpoch: Long,
    onReconnect: () -> Unit,
    onPtzDown: (PtzCommand) -> Unit,
    onPtzUp: () -> Unit,
    onPtzCancel: () -> Unit,
    onGotoPreset: (Int) -> Unit,
    onSavePreset: (Int) -> Unit,
    onOpenAvTalk: (() -> Unit)?,
    onSendToScreen: (() -> Unit)?,
    onTalkPress: () -> Unit,
    onTalkRelease: () -> Unit,
    onSpeed: (Int) -> Unit,
    onToggleCruise: () -> Unit,
    onCycleCruiseInterval: () -> Unit,
    onSetLightAutomatic: () -> Unit,
    onSetLightColor: () -> Unit,
    onSetLightInfrared: () -> Unit,
    onOpenLightSensitivity: () -> Unit,
    onOpenLightDuration: () -> Unit,
    onOpenMotionDetect: () -> Unit,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        // The controls area is always scrollable: short screens and large text
        // must not clip the PTZ speed labels or lighting functions.
        val scrollState = rememberScrollState()
        var speedExpanded by remember { mutableStateOf(false) }
        Column(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state is ConnectionState.Failed || state is ConnectionState.Disconnected) {
                val failureReason = (state as? ConnectionState.Failed)?.reason
                val safetyPause = failureReason?.contains("Pausa de seguridad", ignoreCase = true) == true
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        failureReason ?: state.label,
                        Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 12.sp,
                    )
                    Button(
                        onClick = onReconnect,
                        enabled = !safetyPause,
                    ) {
                        Text(if (safetyPause) "Esperando…" else "Reconectar", fontSize = 12.sp)
                    }
                }
            }
            talkError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }

            Row(
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Giro, inclinación y zoom",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        CompactPtzPad(
                            onPtzDown,
                            onPtzUp,
                            onPtzCancel,
                            // Cap the pad: on wide screens (TV windowed, large phones)
                            // the weight-based circles otherwise grow huge.
                            Modifier.widthIn(max = 220.dp).fillMaxWidth(),
                        )
                    }
                }
                CompactPresets(
                    thumbs = presetThumbs,
                    thumbEpoch = presetThumbEpoch,
                    onGoto = onGotoPreset,
                    onSave = onSavePreset,
                    onOpenAvTalk = onOpenAvTalk,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }

            // Talk + send-to-screen share one balanced row under the pad (full width,
            // half each), so neither label gets cut on narrow phones.
            val ctx = androidx.compose.ui.platform.LocalContext.current
            // Only where there is a microphone (most TVs/TV Boxes have none).
            val hasMic = remember {
                ctx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_MICROPHONE)
            }
            if (hasMic || onSendToScreen != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasMic) {
                        HoldToTalkButton(
                            talking = talking,
                            hasMicPermission = hasMicPermission,
                            onTalkPress = onTalkPress,
                            onTalkRelease = onTalkRelease,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (onSendToScreen != null) {
                        FilledTonalButton(
                            onClick = onSendToScreen,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .tvFocusRing(RoundedCornerShape(22.dp)),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            Icon(Icons.Default.Cast, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Enviar a pantalla",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Keep the slider away from the gesture bar and out of the way of
            // the feature descriptions unless the user explicitly expands it.
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                TextButton(onClick = { speedExpanded = !speedExpanded }, modifier = Modifier.fillMaxWidth()) {
                    Text("Velocidad PTZ · $speed/10", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Icon(
                        if (speedExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (speedExpanded) "Ocultar velocidad" else "Ajustar velocidad",
                    )
                }
                if (speedExpanded) {
                    Slider(
                        value = speed.toFloat(),
                        onValueChange = { onSpeed(it.toInt()) },
                        valueRange = 0f..10f,
                        steps = 9,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Lento", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Rápido", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // Two visible rows, not a hidden horizontal carousel. The entire
                // controls panel scrolls vertically and respects navigation gestures.
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Top,
                ) {
                    LabeledMiniAction(
                        icon = Icons.Default.Repeat,
                        active = cruiseActive,
                        label = "Recorrido",
                        value = if (cruiseActive) "Activo" else "Detenido",
                        onClick = onToggleCruise,
                    )
                    LabeledMiniAction(
                        icon = Icons.Default.Repeat,
                        active = false,
                        label = "Intervalo",
                        value = "${cruiseIntervalSeconds}s",
                        onClick = onCycleCruiseInterval,
                    )
                    LabeledMiniAction(
                        icon = Icons.Default.BrightnessAuto,
                        active = doubleLightActive,
                        label = "Luz",
                        value = "Automático",
                        onClick = onSetLightAutomatic,
                    )
                    LabeledMiniAction(
                        icon = Icons.Default.LightMode,
                        active = false,
                        label = "Luz",
                        value = "Color",
                        onClick = onSetLightColor,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Top,
                ) {
                    LabeledMiniAction(
                        icon = Icons.Default.Settings,
                        active = false,
                        label = "Luz",
                        value = "Infrarrojo",
                        onClick = onSetLightInfrared,
                    )
                    LabeledMiniAction(
                        icon = Icons.Default.Settings,
                        active = false,
                        label = "Sensibilidad",
                        value = when (motionLightLevel) {
                            1 -> "Baja · 1"
                            3 -> "Media · 3"
                            5 -> "Alta · 5"
                            6 -> "Muy alta · 6"
                            null -> "Configurar"
                            else -> "Nivel $motionLightLevel"
                        },
                        onClick = onOpenLightSensitivity,
                    )
                    LabeledMiniAction(
                        icon = Icons.Default.LightMode,
                        active = false,
                        label = "Duración",
                        value = motionLightDurationSeconds?.let { "${it}s" } ?: "Configurar",
                        onClick = onOpenLightDuration,
                    )
                    LabeledMiniAction(
                        icon = Icons.Default.Sensors,
                        active = false,
                        label = "Alerta",
                        value = "Movimiento",
                        onClick = onOpenMotionDetect,
                    )
                }
                Text(
                    lightingSummary,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }


        }
    }
}

@Composable
private fun CompactPtzPad(
    onDown: (PtzCommand) -> Unit,
    onUp: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PtzPadButton(Icons.Default.NorthWest, "Arriba izquierda", { onDown(PtzCommand.DIRECTION_LEFT_UP) }, onUp, onCancel, sizeDp = 56, iconDp = 28)
            PtzPadButton(Icons.Default.North, "Arriba", { onDown(PtzCommand.DIRECTION_UP) }, onUp, onCancel, sizeDp = 56, iconDp = 28)
            PtzPadButton(Icons.Default.NorthEast, "Arriba derecha", { onDown(PtzCommand.DIRECTION_RIGHT_UP) }, onUp, onCancel, sizeDp = 56, iconDp = 28)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PtzPadButton(Icons.Default.West, "Izquierda", { onDown(PtzCommand.DIRECTION_LEFT) }, onUp, onCancel, sizeDp = 56, iconDp = 28)
            PtzPadButton(Icons.Default.Stop, "Detener", onUp, onUp, onUp, sizeDp = 56, iconDp = 28)
            PtzPadButton(Icons.Default.East, "Derecha", { onDown(PtzCommand.DIRECTION_RIGHT) }, onUp, onCancel, sizeDp = 56, iconDp = 28)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PtzPadButton(Icons.Default.SouthWest, "Abajo izquierda", { onDown(PtzCommand.DIRECTION_LEFT_DOWN) }, onUp, onCancel, sizeDp = 56, iconDp = 28)
            PtzPadButton(Icons.Default.South, "Abajo", { onDown(PtzCommand.DIRECTION_DOWN) }, onUp, onCancel, sizeDp = 56, iconDp = 28)
            PtzPadButton(Icons.Default.SouthEast, "Abajo derecha", { onDown(PtzCommand.DIRECTION_RIGHT_DOWN) }, onUp, onCancel, sizeDp = 56, iconDp = 28)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactPresets(
    thumbs: Map<Int, String>,
    thumbEpoch: Long,
    onGoto: (Int) -> Unit,
    onSave: (Int) -> Unit,
    onOpenAvTalk: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Toca: ir · Mantén: guardar",
                fontSize = 10.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            listOf(1 to 2, 3 to 4).forEach { (a, b) ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(a, b).forEach { n ->
                        val path = thumbs[n]
                        val bmp = remember(path, thumbEpoch) {
                            path?.let { p ->
                                val f = File(p)
                                if (f.exists()) BitmapFactory.decodeFile(
                        p,
                        BitmapFactory.Options().apply { inSampleSize = 4 },
                    )?.asImageBitmap() else null
                            }
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1A1F26))
                                .combinedClickable(
                                    onClick = { onGoto(n) },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSave(n)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (bmp != null) {
                                Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            } else {
                                Image(
                                    painter = androidx.compose.ui.res.painterResource(
                                        id = com.voidnullvalue.icseelocal.R.drawable.ic_preset_placeholder,
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                            Text(
                                "$n",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0x99000000))
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
        }
        // AVTalk = two-way video call: sends THIS device's camera + mic to the screen of
        // cameras that have one. It is not Chromecast/Cast. CLICK VIGÍA hides it: the
        // product targets IP network cameras (live, resolution, photo, video, audio, zoom)
        // and users confused it with casting or with an analogue door-phone screen.
        if (SHOW_AV_TALK) onOpenAvTalk?.let { openAvTalk ->
            OutlinedButton(
                onClick = openAvTalk,
                modifier = Modifier.fillMaxWidth().tvFocusRing(RoundedCornerShape(20.dp)),
            ) {
                Icon(Icons.Default.ScreenShare, contentDescription = "Videollamada con la pantalla de la cámara", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Videollamada", fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LiveRecordingsPanel(
    querying: Boolean,
    clips: List<RecordedFile>?,
    selectedDay: String?,
    downloading: String?,
    progress: Long,
    playBuffering: Boolean,
    error: String?,
    dvrOpen: Boolean,
    dvrTime: String?,
    dvrStatus: String?,
    onSelectDay: (String) -> Unit,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onToday: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTime: (String) -> Unit,
    onPlay: (RecordedFile) -> Unit,
    onDownload: (RecordedFile) -> Unit,
    onPhoto: (RecordedFile) -> Unit,
    onDvrSurfaceReady: (android.view.Surface) -> Unit,
    onDvrSurfaceDestroyed: () -> Unit,
    onCloseDvr: () -> Unit,
    onPlayRange: (date: String, startTime: String, endTime: String) -> Unit = { _, _, _ -> },
    onDownloadRange: (date: String, startTime: String, endTime: String) -> Unit = { _, _, _ -> },
) {
    val all = clips.orEmpty()
    val dayKeys = remember(all) { all.map { it.dayKey }.distinct().sortedDescending() }
    val today = remember { java.time.LocalDate.now() }
    val day = selectedDay ?: dayKeys.firstOrNull() ?: today.toString()
    val canGoNext = remember(day, today) {
        runCatching { java.time.LocalDate.parse(day).isBefore(today) }.getOrDefault(false)
    }
    val dayClips = remember(all, day) {
        all.filter { it.dayKey == day }.sortedByDescending { it.endTime.ifBlank { it.beginTime } }
    }
    var recordingsFilter by remember { mutableIntStateOf(0) } // 0 all, 1 events, 2 photos/alarms
    var showTimeline by remember { mutableStateOf(false) }
    val visibleDayClips = remember(dayClips, recordingsFilter) {
        if (recordingsFilter != 0) dayClips.filter { it.hasActivity } else dayClips
    }
    val busy = downloading != null || playBuffering

    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp)) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }



        var exportExpanded by remember { mutableStateOf(false) }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onPreviousDay, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.West, "Día anterior", modifier = Modifier.size(18.dp))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(recordingDayLabel(day), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(day, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onNextDay, enabled = canGoNext, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.East, "Día siguiente", modifier = Modifier.size(18.dp))
            }
            TextButton(onClick = onToday) { Text("Hoy", fontSize = 10.sp) }
            IconButton(onClick = onRefresh, enabled = !querying && !busy, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Refresh, "Actualizar grabaciones", modifier = Modifier.size(18.dp))
            }
            TimeRangeExportToggle(
                expanded = exportExpanded,
                onToggle = { exportExpanded = !exportExpanded },
            )
        }

        if (dayKeys.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dayKeys.forEach { key ->
                    val count = all.count { it.dayKey == key }
                    RecordingDayChip(
                        label = recordingDayLabel(key),
                        count = count,
                        selected = key == day,
                        onClick = { onSelectDay(key) },
                    )
                }
            }
        }

        if (exportExpanded) {
            TimeRangeExportPanel(
                selectedDay = day,
                busy = busy,
                onPlay = onPlayRange,
                onDownload = onDownloadRange,
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TextButton(onClick = { recordingsFilter = 0 }) {
                Text(if (recordingsFilter == 0) "✓ Todas" else "Todas", fontSize = 10.sp)
            }
            TextButton(onClick = { recordingsFilter = 1 }) {
                Text(if (recordingsFilter == 1) "✓ Eventos" else "Eventos", fontSize = 10.sp)
            }
            TextButton(onClick = { recordingsFilter = 2; showTimeline = false }) {
                Text(if (recordingsFilter == 2) "✓ Fotos/Alarmas" else "Fotos/Alarmas", fontSize = 10.sp)
            }
            Spacer(Modifier.weight(1f))
            if (recordingsFilter != 2) {
                TextButton(onClick = { showTimeline = !showTimeline }) {
                    Text(if (showTimeline) "Línea" else "Lista", fontSize = 10.sp)
                }
            }
        }

        if (recordingsFilter == 2) {
            Text(
                "Fotos de eventos: toca la imagen para verla y comprobar su calidad antes de guardar.",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (showTimeline && recordingsFilter != 2 && visibleDayClips.isNotEmpty()) {
            RecordingDayTimeline(
                day = day,
                clips = visibleDayClips,
                compact = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                onClipClick = onPlay,
                onTimeSelected = onSelectTime,
            )
        }

        when {
            querying && clips == null -> CircularProgressIndicator(
                Modifier
                    .padding(top = 12.dp)
                    .size(28.dp)
                    .align(Alignment.CenterHorizontally),
                strokeWidth = 2.dp,
            )
            visibleDayClips.isEmpty() -> Text(
                if (querying) "Cargando…" else if (recordingsFilter == 2)
                    "No hay grabaciones de movimiento/alarma este día."
                else if (recordingsFilter == 1)
                    "No hay eventos de movimiento/alarma para este día."
                else "No hay grabaciones para este día.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 4.dp),
            ) {
                items(visibleDayClips, key = { it.fileName + it.beginTime }) { clip ->
                    LiveClipRow(
                        clip = clip,
                        downloading = downloading == clip.fileName,
                        progress = if (downloading == clip.fileName) progress else 0,
                        busy = busy,
                        onPlay = { if (recordingsFilter == 2) onPhoto(clip) else onPlay(clip) },
                        onDownload = { onDownload(clip) },
                        photoMode = recordingsFilter == 2,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordingDayChip(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
    Row(
        Modifier
            .tvFocusRing(RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "· $count grab.",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LiveClipRow(
    clip: RecordedFile,
    downloading: Boolean,
    progress: Long,
    busy: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    photoMode: Boolean = false,
) {
    val activityGreen = Color(0xFF22C55E)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .combinedClickable(enabled = !busy || downloading, onClick = onPlay),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(40.dp)
                .background(if (clip.hasActivity) activityGreen else Color(0xFF38BDF8).copy(alpha = 0.45f)),
        )
        Row(
            Modifier
                .weight(1f)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val bmp = remember(clip.thumbPath) {
                clip.thumbPath?.let { p ->
                    val f = File(p)
                    if (f.exists()) BitmapFactory.decodeFile(p)?.asImageBitmap() else null
                }
            }
            Box(
                Modifier
                    .size(56.dp, 34.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (bmp != null) {
                    Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Icon(
                        if (clip.hasActivity) Icons.Default.Sensors else Icons.Default.Videocam,
                        null,
                        Modifier.size(16.dp),
                        tint = if (clip.hasActivity) activityGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${clip.beginTime.substringAfter(' ', clip.beginTime)} → ${clip.endTime.substringAfter(' ', clip.endTime)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        clip.activityLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (clip.hasActivity) activityGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (clip.durationLabel.isNotBlank()) {
                        Text("·", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(clip.durationLabel, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (clip.sizeText.isNotBlank()) {
                        Text("·", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(clip.sizeText, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("·", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        when {
                            downloading -> "%.1f MB…".format(progress / 1e6)
                            clip.isDownloaded -> "En el teléfono"
                            else -> "En la cámara"
                        },
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                if (photoMode) Icons.Default.CameraAlt else Icons.Default.PlayArrow,
                if (photoMode) "Ver foto del evento" else "Reproducir grabación",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            if (!photoMode && !clip.isDownloaded) {
                IconButton(onClick = onDownload, enabled = !busy || downloading, modifier = Modifier.size(32.dp)) {
                    if (downloading) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.CloudDownload, "Guardar evidencia FHD original", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

private fun recordingDayLabel(day: String): String {
    val parsed = runCatching { java.time.LocalDate.parse(day) }.getOrNull() ?: return day
    val today = java.time.LocalDate.now()
    return when (parsed) {
        today -> "Hoy"
        today.minusDays(1) -> "Ayer"
        else -> parsed.format(java.time.format.DateTimeFormatter.ofPattern("EEE MMM d"))
    }
}

@Composable
private fun SavedMediaPanel(
    items: List<com.voidnullvalue.icseelocal.storage.LocalMediaItem>,
    onOpen: (com.voidnullvalue.icseelocal.storage.LocalMediaItem) -> Unit,
) {
    var filter by remember { mutableStateOf(0) }
    val visibleItems = when (filter) {
        1 -> items.filter { !it.isVideo }
        2 -> items.filter { it.isVideo }
        else -> items
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text("Capturas y descargas", fontWeight = FontWeight.SemiBold)
        Text(
            "Carpetas Pictures/Movies → iCSeeLocalControl",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Todos", "Fotografías", "Videos").forEachIndexed { index, title ->
                TextButton(onClick = { filter = index }) {
                    Text(title, fontWeight = if (filter == index) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        if (visibleItems.isEmpty()) {
            Text(
                if (items.isEmpty()) "Aún no hay archivos guardados." else "No hay archivos de este tipo en Guardados.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                items(visibleItems, key = { it.uri }) { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { onOpen(item) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            SavedMediaThumbnail(item)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.displayName, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            Text(
                                if (item.isVideo) "Video" else "Captura",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            if (item.isVideo) Icons.Default.PlayArrow else Icons.Default.Fullscreen,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedMediaThumbnail(
    item: com.voidnullvalue.icseelocal.storage.LocalMediaItem,
) {
    val context = LocalContext.current
    val thumbPath by produceState<String?>(initialValue = null, item.uri) {
        value = withContext(Dispatchers.IO) {
            com.voidnullvalue.icseelocal.storage.LocalMediaLibrary
                .thumbnailFor(context, item)
                ?.absolutePath
        }
    }
    val bmp = remember(thumbPath) {
        thumbPath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
        }
    }
    if (bmp != null) {
        Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    } else {
        Icon(
            if (item.isVideo) Icons.Default.Videocam else Icons.Default.CameraAlt,
            null,
            Modifier.size(22.dp),
        )
    }
}

@Composable
private fun SavedImageDialog(uri: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val bitmap = remember(uri) {
        runCatching {
            val parsed = android.net.Uri.parse(uri)
            if (uri.startsWith("content:")) {
                context.contentResolver.openInputStream(parsed)?.use { android.graphics.BitmapFactory.decodeStream(it) }
            } else {
                val path = parsed.path ?: uri.removePrefix("file://")
                android.graphics.BitmapFactory.decodeFile(path)
            }?.asImageBitmap()
        }.getOrNull()
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss),
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Captura",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    contentScale = ContentScale.Fit,
                )
            } else {
                Text(
                    "No se pudo abrir la imagen",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(OverlayBg),
            ) {
                Icon(Icons.Default.Close, "Cerrar", tint = Color.White)
            }
        }
    }
}

@Composable
private fun TabChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    Box(
        modifier
            .tvFocusRing(RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun ActionChip(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .height(40.dp)
            .tvFocusRing(RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.72f },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, Modifier.size(16.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ActionIcon(icon: ImageVector, onClick: () -> Unit, tint: Color = MaterialTheme.colorScheme.onSurface) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(40.dp)
            .tvFocusRing(CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun LabeledMiniAction(
    icon: ImageVector,
    active: Boolean,
    label: String,
    value: String? = null,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(66.dp),
    ) {
        MiniToggle(icon = icon, active = active, label = label, onClick = onClick)
        Text(label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        value?.let {
            Text(
                it,
                fontSize = 8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MiniToggle(icon: ImageVector, active: Boolean, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(36.dp)
            .tvFocusRing(CircleShape)
            .clip(CircleShape)
            .background(if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Icon(icon, label, tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SmallOverlayBtn(icon: ImageVector, desc: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp).tvFocusRing(CircleShape).clip(CircleShape).background(OverlayBg),
    ) {
        Icon(icon, desc, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

private data class ActiveNetworkStatus(val transport: String, val internetLabel: String)

private fun inspectActiveNetwork(context: Context): ActiveNetworkStatus {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return ActiveNetworkStatus("No disponible", "Sin verificar")
    val network = manager.activeNetwork ?: return ActiveNetworkStatus("Sin red activa", "No validado")
    val caps = manager.getNetworkCapabilities(network)
        ?: return ActiveNetworkStatus("Red sin información", "Sin verificar")
    val transport = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Datos móviles"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Otra red"
    }
    val internetLabel = if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
        "Validado por Android"
    } else {
        "No validado por Android"
    }
    return ActiveNetworkStatus(transport, internetLabel)
}

private fun formatObservedRate(bps: Long): String =
    if (bps < 0L) "No disponible" else formatBitrate(bps)

private fun formatBitrate(bps: Long): String {
    val kbps = bps / 1000.0
    return if (kbps >= 1000) "%.1f Mbps".format(kbps / 1000) else "%.0f kbps".format(kbps)
}

private fun formatDuration(ms: Long): String {
    val s = (ms / 1000) % 60
    val m = (ms / 1000) / 60
    return "%d:%02d".format(m, s)
}

@UnstableApi
@Composable
private fun FunkytownDanceDialog(onDismiss: () -> Unit, onStart: () -> Unit) {
    LaunchedEffect(Unit) { onStart() }
    val context = LocalContext.current
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(LiveControlViewModel.DANCE_MEDIA_URL))
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ALL
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(Unit) { onDispose { exoPlayer.release() } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { ctx -> PlayerView(ctx).apply { player = exoPlayer; useController = false } },
                modifier = Modifier.fillMaxWidth().height(280.dp),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).clip(CircleShape).background(OverlayBg),
            ) {
                Icon(Icons.Default.Close, "Detener", tint = Color.White)
            }
        }
    }
}

@Composable
private fun TimeRangeExportToggle(
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (expanded) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("Exportar", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Icon(
            if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (expanded) "Ocultar selección por horario" else "Seleccionar por horario",
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun TimeRangeExportPanel(
    selectedDay: String,
    busy: Boolean,
    onPlay: (date: String, startTime: String, endTime: String) -> Unit,
    onDownload: (date: String, startTime: String, endTime: String) -> Unit,
) {
    var startHour by remember { mutableIntStateOf(0) }
    var startMinute by remember { mutableIntStateOf(0) }
    var endHour by remember { mutableIntStateOf(23) }
    var endMinute by remember { mutableIntStateOf(59) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            "Exportar por horario · $selectedDay",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Inicio", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TimeSpinner(hour = startHour, minute = startMinute, onHourChange = { startHour = it }, onMinuteChange = { startMinute = it })
            }
            Column(Modifier.weight(1f)) {
                Text("Fin", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TimeSpinner(hour = endHour, minute = endMinute, onHourChange = { endHour = it }, onMinuteChange = { endMinute = it })
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val startStr = "%02d:%02d".format(startHour, startMinute)
            val endStr = "%02d:%02d".format(endHour, endMinute)
            val valid = startHour < endHour || (startHour == endHour && startMinute < endMinute)
            OutlinedButton(
                onClick = { onPlay(selectedDay, startStr, endStr) },
                enabled = !busy && valid,
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reproducir", fontSize = 11.sp)
            }
            Button(
                onClick = { onDownload(selectedDay, startStr, endStr) },
                enabled = !busy && valid,
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(4.dp))
                Text("Guardar", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun TimeSpinner(hour: Int, minute: Int, onHourChange: (Int) -> Unit, onMinuteChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        NumberSpinnerField(value = hour, range = 0..23, onChange = onHourChange, modifier = Modifier.width(44.dp))
        Text(":", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 2.dp))
        NumberSpinnerField(value = minute, range = 0..59, onChange = onMinuteChange, modifier = Modifier.width(44.dp))
    }
}

@Composable
private fun NumberSpinnerField(value: Int, range: IntRange, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    var text by remember(value) { mutableStateOf("%02d".format(value)) }
    androidx.compose.material3.OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }.take(2)
            text = digits
            digits.toIntOrNull()?.coerceIn(range)?.let(onChange)
        },
        modifier = modifier.height(44.dp),
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
    )
}

/** What the remote's arrows do on the full-screen TV live view. OK cycles through them. */
private enum class TvRemoteMode(val label: String, val hint: String, val next: String) {
    PTZ("Mover cámara (PTZ)", "▲▼◀▶ giran la cámara · OK: Zoom · Atrás: panel", "Zoom"),
    ZOOM("Zoom", "▲▶ acercar · ▼◀ alejar · OK: Encuadre", "Encuadre"),
    FRAME("Encuadre", "▲▼◀▶ desplazan la imagen ampliada · OK: Controles", "barra de controles"),
}

/** AVTalk (phone camera -> camera screen) kept in code but not offered in the UI. */
private const val SHOW_AV_TALK = false
