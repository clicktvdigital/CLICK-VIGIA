package com.voidnullvalue.icseelocal.ui.live

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.East
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.North
import androidx.compose.material.icons.filled.South
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.West
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidnullvalue.icseelocal.screenlink.LinkCommand
import com.voidnullvalue.icseelocal.screenlink.LinkMessage
import com.voidnullvalue.icseelocal.screenlink.LinkTarget
import com.voidnullvalue.icseelocal.screenlink.ScreenLinkProtocol
import com.voidnullvalue.icseelocal.screenlink.ScreenLinkSender
import kotlinx.coroutines.launch

private enum class SendStep { PICK, CODE, REMOTE }

/**
 * "Enviar a pantalla" from the phone: pick a TV running CLICK VIGÍA on this network,
 * type its 4-digit code once, and the camera opens on the TV; the dialog then
 * becomes a compact remote. Screens without CLICK VIGÍA (plain Chromecast) get the
 * system screen-mirroring shortcut with a clear explanation.
 */
@Composable
fun SendToScreenDialog(
    cameraHost: String,
    cameraChannel: Int,
    cameraName: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sender = remember { ScreenLinkSender(context) }
    val scope = rememberCoroutineScope()
    val targets by sender.targets.collectAsState()
    val searching by sender.searching.collectAsState()
    var step by remember { mutableStateOf(SendStep.PICK) }
    var target by remember { mutableStateOf<LinkTarget?>(null) }
    var code by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        sender.startDiscovery()
        onDispose { sender.stopDiscovery() }
    }

    fun send(cmd: String, arg: String? = null, after: (Boolean) -> Unit = {}) {
        val t = target ?: return
        val c = code
        scope.launch {
            val reply = sender.send(t, LinkMessage(code = c, cmd = cmd, host = cameraHost, channel = cameraChannel, arg = arg))
            // PTZ/zoom acks are frequent: only surface their errors.
            if (!reply.ok || cmd !in setOf(LinkCommand.PTZ, LinkCommand.ZOOM)) status = reply.msg
            after(reply.ok)
        }
    }

    fun openOnTv() {
        busy = true
        send(LinkCommand.OPEN) { ok ->
            busy = false
            if (ok) {
                target?.let { sender.saveCode(it, code) }
                step = SendStep.REMOTE
            } else if (status?.startsWith("Código") == true) {
                target?.let { sender.forgetCode(it) }
                step = SendStep.CODE
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Cast, null) },
        title = {
            Text(
                when (step) {
                    SendStep.PICK -> "Enviar a pantalla"
                    SendStep.CODE -> "Código de la TV"
                    SendStep.REMOTE -> target?.name ?: "TV"
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (step) {
                    SendStep.PICK -> {
                        Text("Pantallas con Click Vigía en esta red", style = MaterialTheme.typography.labelLarge)
                        if (targets.isEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (searching) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Buscando… Abre Click Vigía en la TV (misma red Wi-Fi).",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        targets.forEach { t ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        target = t
                                        val saved = sender.savedCode(t)
                                        if (saved != null) {
                                            code = saved
                                            openOnTv()
                                        } else {
                                            step = SendStep.CODE
                                        }
                                    }
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Tv, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(t.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Text("Chromecast u otra pantalla", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                        Text(
                            "Chromecast no reproduce el RTSP de las cámaras directamente. Puedes duplicar la pantalla del celular con el sistema.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = {
                            val ok = runCatching {
                                context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }.isSuccess
                            if (!ok) status = "Este celular no tiene «Enviar pantalla» del sistema. Usa el acceso rápido «Smart View/Transmitir»."
                        }) { Text("Duplicar pantalla del celular") }
                    }
                    SendStep.CODE -> {
                        Text(
                            "Escribe el código de 4 cifras que aparece en la pantalla de inicio de Click Vigía en la TV.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedTextField(
                            value = code,
                            onValueChange = { code = it.filter(Char::isDigit).take(4) },
                            singleLine = true,
                            label = { Text("Código") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.widthIn(max = 200.dp),
                        )
                    }
                    SendStep.REMOTE -> {
                        Text(
                            "$cameraName en la TV · mantén una flecha para girar",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        RemotePad(
                            onPtz = { dir -> send(LinkCommand.PTZ, dir) },
                            onStop = { send(LinkCommand.PTZ, "stop") },
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            RemoteAction(Icons.Default.ZoomOut, "Alejar") { send(LinkCommand.ZOOM, "out") }
                            RemoteAction(Icons.Default.ZoomIn, "Acercar") { send(LinkCommand.ZOOM, "in") }
                            RemoteAction(Icons.Default.Hd, "Resolución") { send(LinkCommand.QUALITY) }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            RemoteAction(Icons.Default.CameraAlt, "Foto") { send(LinkCommand.PHOTO) }
                            RemoteAction(Icons.Default.Videocam, "Vídeo") { send(LinkCommand.VIDEO) }
                            RemoteAction(Icons.AutoMirrored.Filled.VolumeUp, "Audio") { send(LinkCommand.AUDIO) }
                        }
                    }
                }
                status?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            when (step) {
                SendStep.CODE -> TextButton(
                    enabled = ScreenLinkProtocol.isValidCode(code) && !busy,
                    onClick = { openOnTv() },
                ) { Text(if (busy) "Conectando…" else "Enviar") }
                SendStep.REMOTE -> TextButton(onClick = { send(LinkCommand.CLOSE) { onDismiss() } }) { Text("Cerrar en la TV") }
                SendStep.PICK -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (step == SendStep.REMOTE) "Ocultar" else "Cancelar") }
        },
    )
}

/** Compact hold-to-move cross for the TV's PTZ (press = move, release = stop). */
@Composable
private fun RemotePad(onPtz: (String) -> Unit, onStop: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        HoldKey(Icons.Default.North, "Arriba", { onPtz("DIRECTION_UP") }, onStop)
        Row(verticalAlignment = Alignment.CenterVertically) {
            HoldKey(Icons.Default.West, "Izquierda", { onPtz("DIRECTION_LEFT") }, onStop)
            Spacer(Modifier.size(44.dp))
            HoldKey(Icons.Default.East, "Derecha", { onPtz("DIRECTION_RIGHT") }, onStop)
        }
        HoldKey(Icons.Default.South, "Abajo", { onPtz("DIRECTION_DOWN") }, onStop)
    }
}

@Composable
private fun HoldKey(icon: ImageVector, desc: String, onDown: () -> Unit, onUp: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        Modifier
            .size(44.dp)
            .graphicsLayer { val s = if (pressed) 0.94f else 1f; scaleX = s; scaleY = s }
            .clip(CircleShape)
            .background(
                if (pressed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    pressed = true
                    onDown()
                    waitForUpOrCancellation()
                    pressed = false
                    onUp()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, Modifier.size(20.dp))
    }
}

@Composable
private fun RemoteAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, maxLines = 1)
    }
}
