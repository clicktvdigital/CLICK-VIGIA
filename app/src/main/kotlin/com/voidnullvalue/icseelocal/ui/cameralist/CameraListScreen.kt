package com.voidnullvalue.icseelocal.ui.cameralist

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voidnullvalue.icseelocal.discovery.DiscoveryBeacon
import com.voidnullvalue.icseelocal.model.CameraDescriptor
import com.voidnullvalue.icseelocal.ui.components.AppScaffold
import com.voidnullvalue.icseelocal.ui.components.BrandHeader
import com.voidnullvalue.icseelocal.ui.components.GradientButton
import com.voidnullvalue.icseelocal.ui.components.IconBadge
import com.voidnullvalue.icseelocal.ui.components.SectionCard
import com.voidnullvalue.icseelocal.ui.components.tvFocusRing
import androidx.compose.material3.LinearProgressIndicator
import com.voidnullvalue.icseelocal.ui.theme.statusColors
import java.io.File
import kotlinx.coroutines.delay

@Composable
fun CameraListScreen(
    onOpenCamera: (String) -> Unit,
    onOpenGrid: () -> Unit,
    onAddManual: () -> Unit,
    onAddDiscovered: (DiscoveryBeacon) -> Unit,
    onPairBluetooth: () -> Unit,
    onOpenSettings: (String) -> Unit,
    viewModel: CameraListViewModel = viewModel(),
) {
    val saved by viewModel.savedCameras.collectAsState()
    val discovered by viewModel.discovered.collectAsState()
    val discovering by viewModel.discovering.collectAsState()
    val onlineIds by viewModel.onlineCameras.collectAsState()
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    val tvUi = remember { com.voidnullvalue.icseelocal.ui.components.isTelevision(uiContext) }
    var editingSubnet by remember { mutableStateOf(false) }
    val subnetFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    // TV: the remote starts on the main action, not on whatever Compose picks first.
    val scanFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(tvUi) {
        if (tvUi) {
            kotlinx.coroutines.delay(150)
            runCatching { scanFocus.requestFocus() }
        }
    }
    val previewThumbs by viewModel.previewThumbs.collectAsState()
    val scanProgress by viewModel.scanProgress.collectAsState()
    val scanMessage by viewModel.scanMessage.collectAsState()
    var subnet by remember { mutableStateOf(viewModel.suggestedSubnet()) }
    val deviceSubnet = remember { viewModel.deviceSubnet() }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.refreshPreviews()
            while (true) {
                viewModel.checkOnlineStatus()
                delay(ONLINE_REFRESH_INTERVAL_MS)
            }
        }
    }

    AppScaffold(
        title = "Alerta Click Vigía",
        subtitle = "Control Local de Cámaras IP",
        actions = {
            IconButton(
                onClick = onOpenGrid,
                enabled = saved.isNotEmpty(),
                modifier = Modifier.tvFocusRing(CircleShape),
            ) {
                Icon(Icons.Default.GridView, contentDescription = "Cuadrícula de cámaras")
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddManual,
                modifier = Modifier.tvFocusRing(RoundedCornerShape(16.dp)),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Default.Add, contentDescription = "Añadir cámara manualmente")
            }
        },
    ) { padding ->
        // TV: the panoramic banner stays fixed above the list, so moving the focus
        // never scrolls it out of view or cuts it; phones scroll it with the list.
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            if (tvUi) BrandHeader()
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                // Room under the last card so the floating "+" never covers its "Añadir" button.
                contentPadding = PaddingValues(bottom = 104.dp),
            ) {
                if (!tvUi) item { BrandHeader() }
                item {
                    SectionCard(title = "Buscar cámaras", icon = Icons.Default.Search) {
                        Text(
                            "Busca cámaras NETIP, RTSP, ONVIF y V380 en tu red local o vincula una nueva por Bluetooth. Sin nube.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GradientButton(
                                text = if (discovering) "Escaneando…" else if (tvUi) "Escanear red local" else "Escanear red",
                                icon = Icons.Default.Search,
                                busy = discovering,
                                onClick = viewModel::refreshDiscovery,
                                modifier = Modifier.weight(1f).focusRequester(scanFocus),
                            )
                            Spacer(Modifier.width(10.dp))
                            // Phone: icon-only so the main action keeps one line even with a large system font.
                            FilledTonalButton(
                                onClick = onPairBluetooth,
                                modifier = Modifier.tvFocusRing(RoundedCornerShape(24.dp)),
                                contentPadding = if (tvUi) ButtonDefaults.ContentPadding else PaddingValues(horizontal = 14.dp),
                            ) {
                                Icon(Icons.Default.Bluetooth, contentDescription = "Vincular por Bluetooth", modifier = Modifier.size(20.dp))
                                if (tvUi) {
                                    Spacer(Modifier.width(6.dp))
                                    Text("Bluetooth")
                                }
                            }
                        }
                        FilledTonalButton(
                            onClick = viewModel::scanExtended,
                            enabled = !discovering,
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp).tvFocusRing(RoundedCornerShape(20.dp)),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Escaneo ampliado IPv4", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Cámaras con IP fija tras repetidor",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        scanProgress?.let { p ->
                            LinearProgressIndicator(
                                progress = { if (p.total == 0) 0f else p.done.toFloat() / p.total },
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            )
                            Text(
                                "Revisados ${p.done} de ${p.total} equipos…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        scanMessage?.let { msg ->
                            Text(
                                msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            // TV: TV keyboards open on mere focus and then swallow the arrows, so the
                            // field is a button until OK is pressed; leaving it ends editing.
                            if (tvUi && !editingSubnet) {
                                Surface(
                                    onClick = { editingSubnet = true },
                                    modifier = Modifier.weight(1f).tvFocusRing(RoundedCornerShape(12.dp)),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                        Text("IPv4 o subred · OK para editar", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(subnet.ifBlank { "192.168.1.10 / 192.168.1" }, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                    }
                                }
                            } else {
                                var hadFocus by remember { mutableStateOf(false) }
                                OutlinedTextField(
                                    value = subnet,
                                    onValueChange = { subnet = it },
                                    label = { Text("IPv4 o subred", maxLines = 1) },
                                    placeholder = { Text("192.168.1.10 / 192.168.1", maxLines = 1) },
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = {
                                        if (tvUi) editingSubnet = false
                                        if (subnet.isNotBlank()) viewModel.sweepSubnet(subnet)
                                    }),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(subnetFocus)
                                        .onFocusChanged {
                                            if (it.isFocused) hadFocus = true
                                            else if (tvUi && hadFocus) editingSubnet = false
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                )
                                LaunchedEffect(editingSubnet) {
                                    if (tvUi && editingSubnet) {
                                        kotlinx.coroutines.delay(60)
                                        runCatching { subnetFocus.requestFocus() }
                                    }
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            GradientButton(text = "Buscar", enabled = !discovering && subnet.isNotBlank(), onClick = { viewModel.sweepSubnet(subnet) })
                        }
                    }
                }

                if (tvUi) {
                    item {
                        // Code the phone needs for "Enviar a pantalla" (never a camera password).
                        val linkCode = remember { com.voidnullvalue.icseelocal.screenlink.ScreenLinkReceiver.codeFor(uiContext) }
                        Text(
                            "Recibir desde el celular: en la app del celular pulsa «Enviar a pantalla» y escribe el código $linkCode",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
                item {
                    Text(
                        "Cámaras guardadas",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
                    )
                }
                if (saved.isEmpty()) {
                    item {
                        Text(
                            "Todavía no hay cámaras guardadas. Busca en tu red o pulsa + para añadir una.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                }
                items(saved, key = { it.id }) { camera ->
                    SavedCameraCard(
                        camera = camera,
                        online = camera.id in onlineIds,
                        preview = previewThumbs[camera.id],
                        onClick = { onOpenCamera(camera.id) },
                        onSettings = { onOpenSettings(camera.id) },
                    )
                }

                if (discovered.isNotEmpty()) {
                    item {
                        Text(
                            "Encontradas en la red local",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
                        )
                    }
                    items(discovered, key = { it.identityKey }) { beacon ->
                        DiscoveredCameraCard(
                            beacon,
                            otherSubnet = deviceSubnet.isNotBlank() && !beacon.hostIp.startsWith("$deviceSubnet."),
                            onAdd = { onAddDiscovered(beacon) },
                        )
                    }
                }
                item { Spacer(Modifier.padding(bottom = 24.dp)) }
            }
        }
    }
}

@Composable
private fun SavedCameraCard(
    camera: CameraDescriptor,
    online: Boolean,
    preview: CameraListThumb?,
    onClick: () -> Unit,
    onSettings: () -> Unit,
) {
    val status = MaterialTheme.statusColors
    Surface(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).tvFocusRing(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(Modifier.clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            CameraPreviewThumb(preview = preview, online = online)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(camera.displayName, style = MaterialTheme.typography.titleMedium)
                    if (online) {
                        Text(
                            "En línea",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = status.ok,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(status.ok.copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text("${camera.host}:${camera.dvripPort}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                camera.firmwareVersion?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = onSettings, modifier = Modifier.tvFocusRing(CircleShape)) {
                Icon(Icons.Default.Settings, contentDescription = "Ajustes", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CameraPreviewThumb(preview: CameraListThumb?, online: Boolean) {
    val status = MaterialTheme.statusColors
    val bmp = remember(preview?.path, preview?.modifiedMs, preview?.generation) {
        preview?.let { thumb ->
            val f = File(thumb.path)
            if (f.exists()) BitmapFactory.decodeFile(thumb.path)?.asImageBitmap() else null
        }
    }
    Box(Modifier.size(56.dp)) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) {
                Image(bmp, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(
                    Icons.Default.Videocam,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(3.dp)
                .size(10.dp)
                .clip(CircleShape)
                .background(if (online) status.ok else status.offline)
                .border(1.5.dp, MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
        )
    }
}

@Composable
private fun DiscoveredCameraCard(beacon: DiscoveryBeacon, otherSubnet: Boolean, onAdd: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).tvFocusRing(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.clickable(enabled = !beacon.v380Only, onClick = onAdd).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Default.Videocam)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(beacon.hostName.ifBlank { beacon.hostIp }, style = MaterialTheme.typography.titleSmall)
                Text(
                    listOf(beacon.hostIp, beacon.serviceLabels.joinToString(" · "), beacon.mac)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (otherSubnet) {
                    Text(
                        "Otra subred IPv4. Se respeta la IP fija de la cámara: conecta este celular/TV a esa misma red (por ejemplo, al repetidor) o usa un router que la enrute.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.statusColors.reconnecting,
                    )
                }
                if (beacon.v380Only) {
                    Text(
                        "Cámara V380 detectada y accesible (puerto 8800). Su vídeo usa el protocolo cerrado de V380, que exige el ID del equipo y la contraseña de la app V380 con un saludo cifrado propio: todavía no está implementado en Click Vigía. Si el firmware lo permite, activa RTSP u ONVIF en la cámara para verla aquí.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (!beacon.netip) {
                    Text(
                        "Sin NETIP: se añadirá con RTSP; el control completo (PTZ, ajustes, grabaciones) requiere NETIP.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            GradientButton(text = "Añadir", enabled = !beacon.v380Only, onClick = onAdd)
        }
    }
}

private const val ONLINE_REFRESH_INTERVAL_MS = 20_000L
