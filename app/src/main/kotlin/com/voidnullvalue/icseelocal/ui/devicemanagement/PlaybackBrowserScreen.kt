package com.voidnullvalue.icseelocal.ui.devicemanagement

import androidx.compose.material3.TextButton

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.PaddingValues
import com.voidnullvalue.icseelocal.ui.components.tvFocusRing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.East
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.West
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
private val ActivityGreen = Color(0xFF22C55E)

/**
 * Calendar + day timeline for SD-card recordings.
 * Tap plays in-app (stream/cache); download button saves to the gallery.
 */
@OptIn(ExperimentalMaterial3Api::class)
@UnstableApi
@Composable
fun PlaybackBrowserScreen(
    onBack: () -> Unit,
    viewModel: DeviceManagementViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshTime()
        viewModel.loadAllRecordings()
    }

    val all = state.recordings.orEmpty()
    val dayKeys = remember(all) { all.map { it.dayKey }.distinct().sortedDescending() }
    val today = remember { LocalDate.now() }
    val selectedDay = state.selectedRecordingDay ?: dayKeys.firstOrNull() ?: today.toString()
    var showEventPhotos by remember { mutableStateOf(false) }
    val videosTabFocus = remember { FocusRequester() }
    val photosTabFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // 1 = focus the Videos tab, 2 = the Fotos tab (after ◀/▶ switched it from inside the list).
    var tabSwitchFocus by remember { mutableIntStateOf(0) }
    LaunchedEffect(tabSwitchFocus) {
        val target = tabSwitchFocus
        if (target == 0) return@LaunchedEffect
        kotlinx.coroutines.delay(60)
        runCatching { (if (target == 2) photosTabFocus else videosTabFocus).requestFocus() }
        tabSwitchFocus = 0
    }
    val canGoNext = remember(selectedDay, today) {
        runCatching { LocalDate.parse(selectedDay).isBefore(today) }.getOrDefault(false)
    }
    val dayClips = remember(all, selectedDay) {
        all.filter { it.dayKey == selectedDay }.sortedByDescending { it.endTime.ifBlank { it.beginTime } }
    }

    // Box: the DVR player below overlays this screen in the same window (see DirectDvrPlaybackDialog).
    Box(Modifier.fillMaxSize()) {
    com.voidnullvalue.icseelocal.ui.components.AppScaffold(title = "Grabaciones", onBack = onBack) { padding ->
        // One scrolling list for the whole screen: the header (day picker, chips,
        // timeline) scrolls away with the clips, so on short screens (TV landscape,
        // small phones) every recording stays reachable by touch or D-pad.
        val visibleClips = if (showEventPhotos) dayClips.filter { it.hasActivity } else dayClips
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "header") {
                Column(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Button(onClick = { viewModel.loadAllRecordings() }, enabled = !state.recordingsQuerying) {
                            Text(if (state.recordingsQuerying) "Cargando…" else "Actualizar")
                        }
                        OutlinedButton(onClick = { viewModel.setCameraClock() }, enabled = !state.busy) {
                            Text("Ajustar hora")
                        }
                    }
                    state.deviceTime?.let {
                        Text(
                            "Hora de la cámara: $it",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    state.statusMessage?.let {
                        Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                    }
                    state.errorMessage?.let {
                        Text("Error: $it", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
                    }

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(onClick = viewModel::previousRecordingDay, modifier = Modifier.tvFocusRing(CircleShape)) {
                            Icon(Icons.Default.West, "Día anterior")
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(recordingDayLabelLong(selectedDay), fontWeight = FontWeight.SemiBold)
                            Text(selectedDay, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = viewModel::nextRecordingDay, enabled = canGoNext, modifier = Modifier.tvFocusRing(CircleShape)) {
                            Icon(Icons.Default.East, "Día siguiente")
                        }
                        OutlinedButton(onClick = viewModel::todayRecordingDay) { Text("Hoy") }
                    }

                    if (state.recordingsQuerying) {
                        Row(
                            Modifier.padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Consultando $selectedDay…", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    if (!state.recordingsQuerying && dayClips.isEmpty()) {
                        Text(
                            "No hay grabaciones para este día. Usa ← o → para consultar otro día.",
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Text(
                        "Días con grabaciones cargadas",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        dayKeys.forEach { day ->
                            val count = all.count { it.dayKey == day }
                            DayChip(
                                day = day,
                                count = count,
                                selected = day == selectedDay,
                                onClick = { viewModel.selectRecordingDay(day) },
                            )
                        }
                    }

                    Text(
                        "Línea de tiempo · $selectedDay · ${dayClips.size} grabación(es)",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
                    )

                    if (dayClips.isNotEmpty()) {
                        RecordingDayTimeline(
                            day = selectedDay,
                            clips = dayClips,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            onClipClick = viewModel::playClip,
                            onTimeSelected = viewModel::selectPlaybackTime,
                        )

                        state.dvrSelectedTime?.let { selected ->
                            val resolved = state.dvrSelectedClip
                            Text(
                                if (resolved != null)
                                    "DVR: $selected · ${timeOnly(resolved.beginTime)} → ${timeOnly(resolved.endTime)}"
                                else
                                    "DVR: $selected · sin grabación",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // TV: ▶ on Videos opens Fotos de eventos and ◀ on Fotos returns to Videos,
                        // without pressing OK (▲/▼ never change the tab).
                        val videosTab = Modifier
                            .focusRequester(videosTabFocus)
                            .tvFocusRing(RoundedCornerShape(50))
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionRight) {
                                    showEventPhotos = true
                                    tabSwitchFocus = 2
                                    true
                                } else false
                            }
                        val photosTab = Modifier
                            .focusRequester(photosTabFocus)
                            .tvFocusRing(RoundedCornerShape(50))
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) {
                                    showEventPhotos = false
                                    tabSwitchFocus = 1
                                    true
                                } else false
                            }
                        if (showEventPhotos) OutlinedButton(onClick = { showEventPhotos = false }, modifier = videosTab) { Text("Videos") }
                        else Button(onClick = { showEventPhotos = false }, modifier = videosTab) { Text("Videos") }
                        if (showEventPhotos) Button(onClick = { showEventPhotos = true }, modifier = photosTab) { Text("Fotos de eventos") }
                        else OutlinedButton(onClick = { showEventPhotos = true }, modifier = photosTab) { Text("Fotos de eventos") }
                    }
                    if (showEventPhotos) {
                        Text(
                            "Toca un evento para ver su imagen y comprobar la calidad antes de guardar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 7.dp),
                        )
                    }
                }
            }
                items(visibleClips, key = { it.fileName + it.beginTime }) { clip ->
                  // Remote ▶ / ◀ inside the list: move to the row's buttons first; at the edge,
                  // ▶ goes to Fotos de eventos and ◀ back to Videos (focus lands on that tab).
                  Box(
                    Modifier.onKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                        val dir = when (ev.key) {
                            Key.DirectionRight -> FocusDirection.Right
                            Key.DirectionLeft -> FocusDirection.Left
                            else -> return@onKeyEvent false
                        }
                        if (focusManager.moveFocus(dir)) return@onKeyEvent true
                        val toPhotos = dir == FocusDirection.Right
                        if (toPhotos == showEventPhotos) return@onKeyEvent false
                        showEventPhotos = toPhotos
                        tabSwitchFocus = if (toPhotos) 2 else 1
                        true
                    },
                  ) {
                    ClipRow(
                        clip = clip,
                        downloading = state.downloadingClip == clip.fileName,
                        progressBytes = if (state.downloadingClip == clip.fileName) state.downloadProgressBytes else 0,
                        busy = state.downloadingClip != null || state.playBuffering,
                        onPlay = { if (showEventPhotos) viewModel.openEventPhoto(clip) else viewModel.playClip(clip) },
                        onDownload = { viewModel.downloadClip(clip) },
                        photoMode = showEventPhotos,
                        onPhoto = { viewModel.openEventPhoto(clip) },
                    )
                  }
                }
        }
    }

    if (state.photoEventClip != null) {
        EventPhotoPreviewDialog(
            title = state.photoEventClip?.beginTime.orEmpty(),
            previewPath = state.photoPreviewPath,
            fullPath = state.photoFullPath,
            savedUri = state.photoSavedUri,
            resolution = state.photoResolution,
            busy = state.photoBusy,
            error = state.photoError,
            onPrepare = viewModel::prepareEventPhoto,
            onSave = viewModel::savePreparedEventPhoto,
            onDismiss = viewModel::closeEventPhoto,
        )
    }

    if (state.playBuffering || state.playUri != null || state.playError != null) {
        ClipPlayerDialog(
            uri = state.playUri,
            buffering = state.playBuffering,
            progressBytes = state.playProgressBytes,
            title = state.playTitle,
            error = state.playError,
            onDismiss = viewModel::clearPlayUri,
        )
    }

    if (state.dvrPlaybackOpen && state.dvrSelectedClip != null) {
        DirectDvrPlaybackDialog(
            title = state.dvrSelectedTime.orEmpty(),
            status = state.dvrPlaybackStatus,
            videoAspectRatio = state.dvrPlaybackAspectRatio,
            onSurfaceReady = viewModel::startDirectDvrPlayback,
            onSurfaceDestroyed = {
                viewModel.stopDirectDvrPlayback(close = false)
            },
            onDismiss = {
                viewModel.stopDirectDvrPlayback(close = true)
            },
            speed = state.dvrPlaybackSpeed,
            onSpeed = viewModel::setDvrPlaybackSpeed,
            streamType = state.dvrPlaybackStreamType,
            onStreamType = viewModel::setDvrPlaybackStreamType,
            onRetry = viewModel::retryDirectDvrPlayback,
        )
    }
    }
}

/**
 * Respect the phone's current orientation by default. The viewer's rotate
 * button explicitly switches portrait/landscape even with auto-rotate off.
 * Restore the caller's orientation request when the viewer closes.
 */
private data class PlaybackOrientationControl(
    val isLandscape: Boolean,
    val toggle: () -> Unit,
)

@Composable
private fun rememberPlaybackOrientationControl(): PlaybackOrientationControl {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val activity = remember(context) { context.findHostActivity() }
    DisposableEffect(activity) {
        val original = activity?.requestedOrientation
        onDispose {
            if (activity != null && original != null) {
                activity.requestedOrientation = original
            }
        }
    }
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    return PlaybackOrientationControl(isLandscape = isLandscape) {
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    }
}

@Composable
private fun PlaybackRotationButton(
    orientation: PlaybackOrientationControl,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = orientation.toggle,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0x66000000)),
    ) {
        Icon(
            Icons.Default.ScreenRotation,
            contentDescription = if (orientation.isLandscape) "Ver en vertical" else "Ver en horizontal",
            tint = Color.White,
        )
    }
}

private fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

private fun recordingDayLabelLong(day: String): String {
    val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return day
    val today = LocalDate.now()
    return when (date) {
        today -> "Hoy"
        today.minusDays(1) -> "Ayer"
        else -> date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
    }
}

@Composable
private fun DirectDvrPlaybackDialog(
    title: String,
    status: String?,
    videoAspectRatio: Float,
    onSurfaceReady: (android.view.Surface) -> Unit,
    onSurfaceDestroyed: () -> Unit,
    onDismiss: () -> Unit,
    speed: Float,
    onSpeed: (Float) -> Unit,
    streamType: Int,
    onStreamType: (Int) -> Unit,
    onRetry: () -> Unit,
) {
    val playbackOrientation = rememberPlaybackOrientationControl()
    // Full-screen layer in the SAME window as the screen, like Grabaciones. A SurfaceView
    // inside a Dialog window rendered behind that window: the clip played but the
    // screen stayed black (phone and TV). BACK closes it.
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    val firstSpeedFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(200)
        runCatching { firstSpeedFocus.requestFocus() }
    }
    run {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                // Swallow touches so they never reach the list underneath.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                },
        ) {
            // DVR uses a SurfaceView (not PlayerView), so fit to the REAL frame
            // aspect ratio without stretching 4:3/16:9 footage on wide phones.
            val aspect = videoAspectRatio.takeIf { it in 0.5f..3f } ?: 16f / 9f
            val availableAspect = maxWidth.value / maxHeight.value.coerceAtLeast(1f)
            val videoModifier = if (availableAspect > aspect) {
                Modifier.fillMaxHeight().aspectRatio(aspect)
            } else {
                Modifier.fillMaxWidth().aspectRatio(aspect)
            }
            AndroidView(
                factory = { context ->
                    SurfaceView(context).apply {
                        holder.addCallback(
                            object : SurfaceHolder.Callback {
                                override fun surfaceCreated(
                                    holder: SurfaceHolder,
                                ) {
                                    onSurfaceReady(holder.surface)
                                }

                                override fun surfaceChanged(
                                    holder: SurfaceHolder,
                                    format: Int,
                                    width: Int,
                                    height: Int,
                                ) = Unit

                                override fun surfaceDestroyed(
                                    holder: SurfaceHolder,
                                ) {
                                    onSurfaceDestroyed()
                                }
                            },
                        )
                    }
                },
                modifier = videoModifier.align(Alignment.Center),
            )

            Column(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp),
            ) {
                Text(
                    title,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )

                status?.let {
                    Text(
                        it,
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                    )
                }
            }

            PlaybackRotationButton(
                orientation = playbackOrientation,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 68.dp),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0x66000000)),
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Cerrar DVR",
                    tint = Color.White,
                )
            }

            // Playback speed, same steps as Grabaciones: 0,5x slow motion · 1x · 2x · 4x.
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0x99000000))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Quality: Full HD (0) / Ligero (1), same as Grabaciones.
                listOf(0 to "Full HD", 1 to "Ligero").forEach { (type, label) ->
                    val selected = streamType == type
                    Box(
                        Modifier
                            .tvFocusRing(RoundedCornerShape(18.dp))
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) Color(0xFF2EE6C5) else Color(0x33FFFFFF))
                            .clickable { onStreamType(type) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            label,
                            color = if (selected) Color(0xFF04231C) else Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                // Reload, same as ↻ in Live/Grabaciones: the quick way out of a stalled stream.
                Box(
                    Modifier
                        .tvFocusRing(RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0x33FFFFFF))
                        .clickable { onRetry() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text("↻ Recargar", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(6.dp))
                listOf(0.5f, 1f, 2f, 4f).forEachIndexed { i, step ->
                    val selected = speed == step
                    Box(
                        Modifier
                            .then(if (i == 0) Modifier.focusRequester(firstSpeedFocus) else Modifier)
                            .tvFocusRing(RoundedCornerShape(18.dp))
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) Color(0xFF2EE6C5) else Color(0x33FFFFFF))
                            .clickable { onSpeed(step) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            dvrSpeedLabel(step),
                            color = if (selected) Color(0xFF04231C) else Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayChip(day: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val label = runCatching {
        val parsed = LocalDate.parse(day)
        val today = LocalDate.now()
        when (parsed) {
            today -> "Hoy"
            today.minusDays(1) -> "Ayer"
            else -> parsed.format(DateTimeFormatter.ofPattern("EEE MMM d"))
        }
    }.getOrDefault(day)
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier
            .tvFocusRing(RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .then(
                if (selected) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp))
                else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Text("$count", color = fg.copy(alpha = 0.7f), fontSize = 11.sp)
    }
}

@Composable
private fun ClipRow(
    clip: RecordedFile,
    downloading: Boolean,
    progressBytes: Long,
    busy: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    photoMode: Boolean = false,
    onPhoto: () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvFocusRing(RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(enabled = !busy || downloading, onClick = onPlay),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Activity / continuous vertical rail
        Box(
            Modifier
                .width(4.dp)
                .height(64.dp)
                .background(if (clip.hasActivity) ActivityGreen else Color(0xFF38BDF8).copy(alpha = 0.45f)),
        )
        Row(
            Modifier
                .weight(1f)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ThumbBox(clip)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${timeOnly(clip.beginTime)} → ${timeOnly(clip.endTime)}",
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        clip.activityLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (clip.hasActivity) ActivityGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (clip.sizeText.isNotBlank()) {
                        Text(clip.sizeText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (downloading) {
                    Text(
                        "Descargando… ${"%.1f".format(progressBytes / 1_000_000.0)} MB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            if (photoMode) {
                IconButton(onClick = onPhoto) {
                    Icon(Icons.Default.CameraAlt, "Ver foto previa del evento", tint = MaterialTheme.colorScheme.primary)
                }
            } else {
                Icon(Icons.Default.PlayArrow, "Reproducir", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            }
            if (!photoMode && !clip.isDownloaded) {
                IconButton(
                    onClick = onDownload,
                    enabled = !busy || downloading,
                ) {
                    if (downloading) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.CloudDownload, "Guardar evidencia FHD original", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else if (!photoMode) {
                Icon(
                    Icons.Default.CheckCircle,
                    "Guardado",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(12.dp)
                        .size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun ThumbBox(clip: RecordedFile) {
    val bitmap = remember(clip.thumbPath) {
        clip.thumbPath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() else null
        }
    }
    Box(
        Modifier
            .size(64.dp, 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            clip.hasActivity -> Icon(Icons.Default.Sensors, null, tint = ActivityGreen, modifier = Modifier.size(22.dp))
            else -> Icon(Icons.Default.Videocam, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        }
    }
}

/** Quick cached preview first; full-res JPEG is decoded only when requested. */
@Composable
internal fun EventPhotoPreviewDialog(
    title: String,
    previewPath: String?,
    fullPath: String?,
    savedUri: String?,
    resolution: String?,
    busy: Boolean,
    error: String?,
    onPrepare: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val photoOrientation = rememberPlaybackOrientationControl()
    var showOriginInfo by remember { mutableStateOf(false) }
    val bmp = remember(previewPath, fullPath) {
        (fullPath ?: previewPath)?.let { path ->
            if (File(path).isFile) {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, options)
                options.inJustDecodeBounds = false
                options.inSampleSize = maxOf(1, (maxOf(options.outWidth, options.outHeight) + 1439) / 1440)
                BitmapFactory.decodeFile(path, options)?.asImageBitmap()
            } else null
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Foto de evento · $title", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                PlaybackRotationButton(photoOrientation)
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Cerrar foto") }
            }
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (bmp != null) Image(bmp, "Fotograma de evento", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else if (busy) CircularProgressIndicator()
                else Text("Sin vista previa", color = Color.White)
            }
            Text(
                resolution ?: (if (busy) "Preparando la foto en Full HD…" else "Vista previa del evento"),
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = { showOriginInfo = !showOriginInfo }) {
                Text(if (showOriginInfo) "Ocultar información de la imagen" else "Origen y calidad de la imagen")
            }
            if (showOriginInfo) {
                Text(
                    "La foto es un fotograma del video principal (Full HD) de la grabación, extraído al abrirla; " +
                        "se mide su resolución y no se amplía artificialmente. " +
                        "La descarga de fotografías de alarma independientes de esta cámara aún no está confirmada.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            if (savedUri != null) Text("Fotografía guardada en Galería / Guardados.", color = MaterialTheme.colorScheme.primary)
            if (busy) CircularProgressIndicator(Modifier.size(22.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (fullPath == null) {
                    Button(onClick = onPrepare, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Text("Reintentar foto Full HD")
                    }
                } else {
                    Button(onClick = onSave, enabled = !busy && savedUri == null, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (savedUri == null) "Guardar JPEG" else "Guardado")
                    }
                }
            }
        }
    }
}

@UnstableApi
@Composable
fun ClipPlayerDialog(
    uri: String?,
    buffering: Boolean,
    progressBytes: Long,
    title: String?,
    error: String?,
    onDismiss: () -> Unit,
) {
    val playbackOrientation = rememberPlaybackOrientationControl()
    val context = LocalContext.current
    var playerError by remember { mutableStateOf<String?>(null) }
    var speedIndex by remember {
        mutableIntStateOf(com.voidnullvalue.icseelocal.video.RobustClipPlayer.DEFAULT_SPEED_INDEX)
    }
    var volume by remember { mutableFloatStateOf(1f) }
    var muted by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    val pendingStart = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val speeds = com.voidnullvalue.icseelocal.video.RobustClipPlayer.SPEED_STEPS
    val speed = speeds[speedIndex.coerceIn(0, speeds.lastIndex)]

    val player = remember(context.applicationContext) {
        com.voidnullvalue.icseelocal.video.RobustClipPlayer.create(
            context = context,
            pendingStart = pendingStart,
        ) { msg -> playerError = msg }
    }
    LaunchedEffect(uri) {
        playerError = null
        speedIndex = com.voidnullvalue.icseelocal.video.RobustClipPlayer.DEFAULT_SPEED_INDEX
        volume = 1f
        muted = false
        player.volume = 1f
        if (uri.isNullOrBlank()) {
            pendingStart.set(false)
            player.stop()
            player.clearMediaItems()
            return@LaunchedEffect
        }
        com.voidnullvalue.icseelocal.video.RobustClipPlayer.play(player, uri, pendingStart)
    }
    LaunchedEffect(volume, muted) {
        player.volume = if (muted) 0f else volume.coerceIn(0f, 1f)
    }
    // Forward: ExoPlayer rate. Reverse: scrub seek loop (−1×…−4×).
    LaunchedEffect(speed, uri) {
        if (uri.isNullOrBlank()) return@LaunchedEffect
        if (speed > 0f) {
            com.voidnullvalue.icseelocal.video.RobustClipPlayer.applyForwardSpeed(player, speed)
            return@LaunchedEffect
        }
        // Reverse scrub — pause normal play and step backward by |speed|.
        player.setPlaybackSpeed(1f)
        player.playWhenReady = false
        val tickMs = 200L
        val absSpeed = abs(speed).coerceAtLeast(0.25f)
        while (isActive) {
            val pos = player.currentPosition
            if (pos <= 0L) break
            val step = (tickMs * absSpeed).toLong().coerceAtLeast(1L)
            player.seekTo((pos - step).coerceAtLeast(0L))
            delay(tickMs)
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            if (uri != null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            useController = true
                            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                        }
                    },
                    update = { it.player = player },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (buffering && uri == null) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = Color.White)
                    Text("Cargando grabación…", color = Color.White, fontWeight = FontWeight.Medium)
                    Text(
                        "Preparando el video para reproducir",
                        color = Color.White.copy(0.65f),
                        fontSize = 12.sp,
                    )
                    if (progressBytes > 0) {
                        Text(
                            "%.1f MB recibidos".format(progressBytes / 1e6),
                            color = Color.White.copy(0.7f),
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            val shownError = error ?: playerError
            shownError?.let {
                Text(
                    it,
                    color = Color(0xFFFF8A80),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                )
            }
            title?.let {
                Text(
                    it,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 16.dp, top = 20.dp),
                )
            }
            PlaybackRotationButton(
                orientation = playbackOrientation,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 120.dp),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0x66000000)),
            ) {
                Icon(Icons.Default.Close, "Cerrar", tint = Color.White)
            }

            if (uri != null && !buffering) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 64.dp),
                ) {
                    IconButton(
                        onClick = { settingsOpen = true },
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0x66000000)),
                    ) {
                        Icon(Icons.Default.Settings, "Ajustes de reproducción", tint = Color.White)
                    }
                    DropdownMenu(
                        expanded = settingsOpen,
                        onDismissRequest = { settingsOpen = false },
                        modifier = Modifier
                            .width(280.dp)
                            .background(Color(0xFF1F2937)),
                    ) {
                        Text(
                            "Volumen",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { muted = !muted }) {
                                Icon(
                                    if (muted || volume <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff
                                    else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (muted) "Activar sonido" else "Silenciar",
                                    tint = Color.White,
                                )
                            }
                            Slider(
                                value = if (muted) 0f else volume,
                                onValueChange = {
                                    volume = it
                                    if (it > 0.01f) muted = false
                                },
                                valueRange = 0f..1f,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text(
                            "Velocidad",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            IconButton(
                                onClick = { if (speedIndex > 0) speedIndex-- },
                                enabled = speedIndex > 0,
                            ) {
                                Text("−", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                com.voidnullvalue.icseelocal.video.RobustClipPlayer.formatSpeed(speed),
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            IconButton(
                                onClick = { if (speedIndex < speeds.lastIndex) speedIndex++ },
                                enabled = speedIndex < speeds.lastIndex,
                            ) {
                                Text("+", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(
                            "Intervalo −4× a 4× · normal: 1×",
                            color = Color.White.copy(0.55f),
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun timeOnly(t: String): String = t.substringAfter(' ', t).ifBlank { t }
