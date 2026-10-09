package com.voidnullvalue.icseelocal.ui.devicemanagement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voidnullvalue.icseelocal.model.ConnectionState
import com.voidnullvalue.icseelocal.ptz.PtzSettings
import com.voidnullvalue.icseelocal.ui.components.AppScaffold
import com.voidnullvalue.icseelocal.ui.components.GradientButton
import com.voidnullvalue.icseelocal.ui.components.NavTile
import com.voidnullvalue.icseelocal.ui.components.SectionCard
import com.voidnullvalue.icseelocal.ui.components.StatusColors
import com.voidnullvalue.icseelocal.ui.components.StatusPill
import com.voidnullvalue.icseelocal.ui.components.RevealablePasswordField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceManagementScreen(
    cameraId: String,
    onOpenConfig: (configName: String, label: String) -> Unit,
    onOpenImageSettings: () -> Unit,
    onOpenRecordings: () -> Unit,
    onBack: () -> Unit,
    viewModel: DeviceManagementViewModel = viewModel(),
) {
    // Connecting/disconnecting is driven centrally by MainActivity (see
    // enterFocus/leaveFocus on the ViewModel) based on which device-management-
    // family screen is actually on screen -- not from here, since this composable
    // also unmounts when navigating to ConfigEditor/ImageSettings/PlaybackBrowser
    // (same family, same session must keep running).
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var invertPtz by remember { mutableStateOf(PtzSettings.isInverted(context)) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var showUsernameDialog by remember { mutableStateOf(false) }

    AppScaffold(title = "Administrar cámara", onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val (label, dot) = when (state.connectionState) {
                    is ConnectionState.Authenticated -> "Conectada" to StatusColors.ok
                    is ConnectionState.Failed -> "Falló la conexión" to StatusColors.bad
                    else -> "Conectando…" to StatusColors.warn
                }
                StatusPill(label, dot)
                Spacer(Modifier.weight(1f))
                if (state.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
            state.errorMessage?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp)) }
            state.statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp)) }

            SectionCard(title = "General", icon = Icons.Default.Tune) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Invertir controles de movimiento", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Invierte las direcciones de giro e inclinación",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = invertPtz,
                        onCheckedChange = { checked ->
                            invertPtz = checked
                            PtzSettings.setInverted(context, checked)
                        },
                    )
                }
            }

            SectionCard(title = "Información de la cámara", icon = Icons.Default.Info) {
                val info = state.systemInfo
                if (info == null) {
                    Text("Todavía sin cargar", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    SelectionContainer {
                        Column {
                            InfoRow("Modelo", info.deviceModel)
                            InfoRow("Hardware", "${info.hardware} (rev ${info.hardwareVersion})")
                            InfoRow("Firmware", info.softwareVersion)
                            InfoRow("Fecha de compilación", info.buildTime)
                            InfoRow("Número de serie", info.serialNo)
                            InfoRow("PID", info.pid)
                            InfoRow("Tiempo encendida", formatUptime(info.deviceRunTimeSeconds))
                        }
                    }
                }
            }

            SectionCard(title = "Hora de la cámara", icon = Icons.Default.AccessTime) {
                Text(state.deviceTime ?: "Todavía sin consultar", style = MaterialTheme.typography.bodyLarge)
                state.clockSyncStatus?.let { syncStatus ->
                    Text(syncStatus, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GradientButton(
                        "Consultar",
                        modifier = Modifier.weight(1f),
                        enabled = !state.busy,
                        onClick = { viewModel.refreshTime() },
                    )
                    OutlinedButton(
                        onClick = { viewModel.setCameraClock() },
                        enabled = !state.busy,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) { Text("Sincronizar") }
                }
            }

            SectionCard(title = "Tarjeta SD", icon = Icons.Default.SdStorage) {
                val summary = state.storageInfo?.let { storageSummary(it.toString()) }
                if (summary == null) {
                    Text("Tarjeta no detectada o todavía sin consultar", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(summary.first, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { summary.second },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    Spacer(Modifier.height(8.dp))
                    storageDetails(state.storageInfo.toString()).forEach { (label, value) ->
                        InfoRow(label, value)
                    }
                }
                Spacer(Modifier.height(14.dp))
                NavTile(icon = Icons.Default.Videocam, title = "Grabaciones", subtitle = "Ver y descargar grabaciones", onClick = onOpenRecordings)
                Spacer(Modifier.height(8.dp))
                DangerButton("Formatear tarjeta", enabled = state.storageInfo != null) { viewModel.requestFormat() }
            }

            SectionCard(title = "Ajustes", icon = Icons.Default.Tune) {
                val imageAvailable = state.configValues.containsKey("Camera.Param") || state.configValues.containsKey("Camera.ParamEx")
                NavTile(
                    icon = Icons.Default.Tune,
                    title = "Ajustes de imagen",
                    subtitle = if (imageAvailable) "Exposición, día y noche, balance de blancos…" else "No disponible en esta cámara",
                    enabled = imageAvailable,
                    onClick = onOpenImageSettings,
                )
            }

            SectionCard(title = "Ajustes avanzados", icon = Icons.Default.Tune) {
                AdvancedConfig.entries.forEach { cfg ->
                    val loaded = state.configValues.containsKey(cfg.configName)
                    // MotionDetect is known to be supported by this camera, but an
                    // occasional DVRIP read can time out while the device is busy. Keep
                    // the tile usable so ConfigEditorScreen can retry that config alone.
                    val retryableMotion = cfg == AdvancedConfig.MOTION_DETECT
                    val available = loaded || retryableMotion
                    NavTile(
                        icon = Icons.Default.Tune,
                        title = cfg.label,
                        subtitle = when {
                            loaded -> null
                            retryableMotion -> "Toca para consultar la cámara"
                            else -> "No compatible con esta cámara"
                        },
                        enabled = available,
                        onClick = { onOpenConfig(cfg.configName, cfg.label) },
                    )
                }
            }

            SectionCard(title = "Acceso", icon = Icons.Default.Lock) {
                NavTile(icon = Icons.Default.Person, title = "Cambiar usuario", onClick = { showUsernameDialog = true })
                Spacer(Modifier.height(8.dp))
                NavTile(icon = Icons.Default.Password, title = "Cambiar contraseña", onClick = { showPasswordDialog = true })
            }

            SectionCard(title = "Cuentas de esta cámara", icon = Icons.Default.ManageAccounts) {
                Text(
                    "Cuentas informadas por la cámara. Los permisos y tipos de cuenta dependen del modelo y del firmware.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                GradientButton(
                    text = if (state.accountsQuerying) "Leyendo…" else "Mostrar cuentas",
                    busy = state.accountsQuerying,
                    enabled = state.connectionState is ConnectionState.Authenticated && !state.accountsQuerying,
                    onClick = { viewModel.loadAccounts() },
                )
                state.accounts?.let { accounts ->
                    if (accounts.isEmpty()) {
                        Text("La cámara no devolvió cuentas.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    } else {
                        SelectionContainer { Column { accounts.forEach { AccountRow(it) } } }
                    }
                }
            }

            SectionCard(title = "Reinicio", icon = Icons.Default.PowerSettingsNew) {
                DangerButton("Reiniciar cámara", icon = Icons.Default.RestartAlt) { viewModel.requestReboot() }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (state.rebootRequested) {
        RebootConfirmDialog(onConfirm = { viewModel.reboot() }, onDismiss = { viewModel.cancelReboot() })
    }
    if (state.formatRequested) {
        FormatConfirmDialog(onConfirm = { viewModel.formatSdCard() }, onDismiss = { viewModel.cancelFormat() })
    }
    if (showPasswordDialog) {
        ChangePasswordDialog(
            busy = state.passwordChangeInFlight,
            onConfirm = { newPassword ->
                viewModel.changePassword(newPassword)
                showPasswordDialog = false
            },
            onDismiss = { showPasswordDialog = false },
        )
    }
    if (showUsernameDialog) {
        ChangeUsernameDialog(
            busy = state.busy,
            onConfirm = { newUsername ->
                viewModel.changeUsername(newUsername)
                showUsernameDialog = false
            },
            onDismiss = { showUsernameDialog = false },
        )
    }
}

/** Destructive action button (error-tinted, rounded). */
@Composable
private fun DangerButton(text: String, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        shape = RoundedCornerShape(14.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

/** Parses TotalSpace/RemainSpace (MB, hex or decimal) into a "X GB free of Y GB" + used fraction. */
private fun storageSummary(json: String): Pair<String, Float>? {
    fun num(key: String) = Regex("\"$key\"\\s*:\\s*\"?(0x[0-9a-fA-F]+|\\d+)").find(json)?.groupValues?.get(1)
    val total = num("TotalSpace") ?: return null
    val remain = num("RemainSpace") ?: return null
    fun parse(s: String) = if (s.startsWith("0x")) s.substring(2).toLong(16) else s.toLong()
    val totalMb = parse(total)
    val remainMb = parse(remain)
    if (totalMb <= 0) return null
    val usedMb = (totalMb - remainMb).coerceIn(0, totalMb)
    val gb = 1024.0
    return "%.1f GB libres de %.1f GB".format(remainMb / gb, totalMb / gb) to (usedMb.toFloat() / totalMb.toFloat())
}


private fun storageDetails(json: String): List<Pair<String, String>> {
    fun values(key: String): List<String> {
        val quoted = Regex("\\\"$key\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"").findAll(json).map { it.groupValues[1] }
        val plain = Regex("\\\"$key\\\"\\s*:\\s*([^,}\\]]+)").findAll(json).map { it.groupValues[1].trim().trim('\"') }
        return (quoted + plain).filter { it.isNotBlank() }.distinct().toList()
    }
    fun first(vararg keys: String): String? = keys.asSequence().flatMap { values(it).asSequence() }.firstOrNull()
    val rows = mutableListOf<Pair<String, String>>()
    val totalMb = first("TotalSpace")?.toDoubleOrNull()
    val remainMb = first("RemainSpace")?.toDoubleOrNull()
    if (totalMb != null && remainMb != null && totalMb > 0.0) {
        val usedMb = (totalMb - remainMb).coerceAtLeast(0.0)
        rows += "Usado" to "%.1f GB (%.0f%%)".format(usedMb / 1024.0, (usedMb / totalMb) * 100.0)
    }
    val status = first("Status", "State", "StorageStatus")
    val type = first("Type", "StorageType")
    val partitions = first("PartitionNum", "PartNumber", "PartitionCount")
    val serial = first("LogicSerialNo", "SerialNo")
    val oldest = first("OldStartTime", "OldEndTime")?.takeUnless { it.startsWith("0000-") }
    val newest = first("NewEndTime", "NewStartTime")?.takeUnless { it.startsWith("0000-") }
    status?.let { rows += "Estado" to it }
    type?.let { rows += "Tipo" to it }
    partitions?.let { rows += "Particiones" to it }
    serial?.let { rows += "ID lógico" to it }
    if (oldest != null || newest != null) rows += "Rango de grabación" to "${oldest ?: "?"} → ${newest ?: "?"}"
    return rows.take(6)
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(end = 8.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun AccountRow(account: DeviceAccount) {
    val isFactoryTest = account.memo.contains("factory test", ignoreCase = true)
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row {
            Text(account.name.ifBlank { "(sin nombre)" }, style = MaterialTheme.typography.titleSmall)
            if (isFactoryTest) {
                Text(
                    "  ⚠ cuenta de prueba",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (account.memo.isNotBlank()) {
            Text("Descripción: ${account.memo}", style = MaterialTheme.typography.bodySmall)
        }
        Text(
            "Grupo: ${account.group.ifBlank { "-" }}   " +
                "Contraseña: ${if (account.hasPassword || account.hasPasswordV2) "configurada" else "vacía"}" +
                (if (account.reserved) "   reservada" else "") +
                (if (account.sharable) "   compartible" else ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun formatUptime(seconds: Long): String {
    val days = seconds / 86400
    val hours = (seconds % 86400) / 3600
    val minutes = (seconds % 3600) / 60
    return "${days}d ${hours}h ${minutes}m"
}

@Composable
private fun RebootConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card {
            Column(Modifier.padding(16.dp)) {
                Text("¿Reiniciar la cámara?", style = MaterialTheme.typography.titleMedium)
                Text(
                    "La cámara se desconectará temporalmente mientras se reinicia.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                )
                Row {
                    Button(onClick = onConfirm, modifier = Modifier.padding(end = 8.dp)) { Text("Reiniciar") }
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                }
            }
        }
    }
}

@Composable
private fun FormatConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card {
            Column(Modifier.padding(16.dp)) {
                Text("¿Formatear la tarjeta SD?", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Se borrarán permanentemente TODAS las grabaciones de la tarjeta. No se puede deshacer.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                )
                Row {
                    Button(onClick = onConfirm, modifier = Modifier.padding(end = 8.dp)) { Text("Borrar todo") }
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                }
            }
        }
    }
}

@Composable
private fun ChangePasswordDialog(busy: Boolean, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val mismatch = confirmPassword.isNotEmpty() && newPassword != confirmPassword
    Dialog(onDismissRequest = onDismiss) {
        Card {
            Column(Modifier.padding(16.dp)) {
                Text("Cambiar la contraseña de la cámara", style = MaterialTheme.typography.titleMedium)
                RevealablePasswordField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = "Nueva contraseña",
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                RevealablePasswordField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = "Confirmar contraseña",
                    isError = mismatch,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                if (mismatch) {
                    Text("Las contraseñas no coinciden", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.padding(top = 16.dp)) {
                    Button(
                        onClick = { onConfirm(newPassword) },
                        enabled = !busy && newPassword.isNotBlank() && !mismatch,
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(if (busy) "Guardando…" else "Guardar") }
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                }
            }
        }
    }
}

@Composable
private fun ChangeUsernameDialog(busy: Boolean, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var newUsername by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Card {
            Column(Modifier.padding(16.dp)) {
                Text("Cambiar el usuario de la cámara", style = MaterialTheme.typography.titleMedium)
                Text(
                    "La aplicación volverá a conectarse con el nuevo usuario y la misma contraseña.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
                OutlinedTextField(
                    value = newUsername,
                    onValueChange = { newUsername = it },
                    label = { Text("Nuevo usuario") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                Row(Modifier.padding(top = 16.dp)) {
                    Button(
                        onClick = { onConfirm(newUsername) },
                        enabled = !busy && newUsername.isNotBlank(),
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(if (busy) "Guardando…" else "Guardar") }
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                }
            }
        }
    }
}
