package com.voidnullvalue.icseelocal.ui.diagnostics

import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.media3.common.util.UnstableApi
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voidnullvalue.icseelocal.model.ConnectionState
import com.voidnullvalue.icseelocal.ui.live.LiveControlViewModel

/**
 * Sanitized diagnostics only -- never plaintext passwords, AES keys, RSA
 * blocks, mic contents, or full video frames, per the task brief.
 *
 * Reuses the same [LiveControlViewModel] instance as the live control
 * screen (default Compose `viewModel()` scoping is per-Activity here, since
 * this app does not use Navigation-Compose) so the numbers shown are for
 * whichever camera is currently open, live.
 */
@OptIn(ExperimentalMaterial3Api::class, UnstableApi::class)
@Composable
fun DiagnosticsScreen(
    onBack: () -> Unit,
    viewModel: LiveControlViewModel = viewModel(),
) {
    val context = LocalContext.current
    val camera by viewModel.camera.collectAsState()
    val state by viewModel.connectionState.collectAsState()
    val videoStats by viewModel.videoStats.collectAsState()
    val networkDiagnostic by viewModel.networkDiagnostic.collectAsState()
    val autoSupportRunning by viewModel.autoSupportRunning.collectAsState()
    val autoSupportReport by viewModel.autoSupportReport.collectAsState()

    com.voidnullvalue.icseelocal.ui.components.AppScaffold(title = "Diagnóstico", onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState())) {
            DiagnosticRow("Estado de conexión", state.label)
            DiagnosticRow("Dirección de la cámara", camera?.let { "${it.host}:${it.dvripPort}" } ?: "-")
            DiagnosticRow(
                "Identificador de sesión",
                when (state) {
                    is ConnectionState.Authenticated -> "0x%08X".format((state as ConnectionState.Authenticated).sessionId.toLong())
                    is ConnectionState.Streaming -> "0x%08X".format((state as ConnectionState.Streaming).sessionId.toLong())
                    else -> "-"
                },
            )
            DiagnosticRow(
                "Intervalo de mantenimiento de conexión",
                when (state) {
                    is ConnectionState.Authenticated -> "${(state as ConnectionState.Authenticated).aliveIntervalSeconds}s"
                    else -> "-"
                },
            )
            DiagnosticRow(
                "Último error",
                when (state) {
                    is ConnectionState.Failed -> (state as ConnectionState.Failed).reason
                    else -> "-"
                },
            )
            DiagnosticRow("Bytes de video recibidos", videoStats.videoBytesReceived.toString())
            DiagnosticRow("Tramas multimedia DVRIP", videoStats.dvripMediaFrames.toString())
            DiagnosticRow("Códec detectado", videoStats.detectedCodec.toString())
            DiagnosticRow("Cuadros decodificados", videoStats.framesDecoded.toString())
            DiagnosticRow("Cuadros descartados", videoStats.framesDropped.toString())
            DiagnosticRow("Errores de decodificación", videoStats.decoderErrors.toString())
            DiagnosticRow("Último error de video", videoStats.lastError ?: "-")
            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            Text("Autosoporte · analizar y recuperar", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            Text("Analiza teléfono → red local → puertos de cámara → video y sesión. " +
                "Recupera únicamente lo necesario y respeta los límites de acceso.")
            Button(onClick = viewModel::runAutoSupport, enabled = !autoSupportRunning) {
                Text(if (autoSupportRunning) "Autosoporte trabajando…" else "Iniciar Autosoporte")
            }
            Text(autoSupportReport, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            Text("Herramientas manuales", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            Text("El análisis de red y refrescar el video no consumen intentos de acceso DVRIP.")
            Button(onClick = viewModel::analyzeNetwork) { Text("Analizar conexión (DNS y puertos)") }
            Text(networkDiagnostic, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            Button(onClick = viewModel::refreshVideoOnly) { Text("Refrescar solo video RTSP") }
            Button(onClick = viewModel::clearTemporaryThumbCache) { Text("Limpiar miniaturas temporales") }
            Button(onClick = { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }) {
                Text("Abrir ajustes Wi-Fi del teléfono")
            }
            Text("Para iniciar sesión DVRIP nuevamente, usa Reconectar en Controles solo cuando haya terminado la pausa. Esta pantalla no reinicia el Wi-Fi del teléfono ni limpia su DNS global.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(label, style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
        Text(value, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
    }
}
