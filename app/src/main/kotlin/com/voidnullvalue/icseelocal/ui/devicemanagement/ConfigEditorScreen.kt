package com.voidnullvalue.icseelocal.ui.devicemanagement

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voidnullvalue.icseelocal.config.ConfigFieldDocs
import com.voidnullvalue.icseelocal.config.ConfigMetadataCache

/**
 * Editor for named DVRIP configs. Record and Detect.MotionDetect have dedicated
 * UIs because their raw protocol structures are too technical for normal use.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigEditorScreen(
    configName: String,
    label: String,
    onBack: () -> Unit,
    viewModel: DeviceManagementViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val value = state.configValues[configName]
    var metadata by remember { mutableStateOf<ConfigMetadataCache?>(null) }

    LaunchedEffect(configName) {
        metadata = viewModel.getConfigMetadata(configName)
        if (value == null) viewModel.refreshConfig(configName)
    }

    com.voidnullvalue.icseelocal.ui.components.AppScaffold(title = label, onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState())) {
            if (value == null) {
                if (state.busy) {
                    CircularProgressIndicator(Modifier.padding(vertical = 12.dp))
                    Text("Consultando configuración de la cámara…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("La cámara no respondió a esta configuración. Vuelve atrás y entra de nuevo para reintentar.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                ConfigFieldDocs.configIntro(configName)?.let { intro ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    ) {
                        Row(Modifier.padding(14.dp)) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(intro, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                val editable = remember(configName, value) { EditableJson.from(value) }
                when (configName) {
                    "Record" -> RecordScheduleEditor(
                        root = editable,
                        onApplyPreset = { viewModel.applyMotionOnlyRecordPreset(it) },
                    )
                    "Detect.MotionDetect" -> MotionDetectionEditor(editable)
                    else -> JsonEditorNode(name = label, node = editable, metadata = metadata)
                }
                if (editable.hasInvalidInput()) Text("Revisa los campos marcados y los horarios antes de guardar.", color = MaterialTheme.colorScheme.error)
                if (state.busy) CircularProgressIndicator(Modifier.padding(top = 16.dp))
                state.errorMessage?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
                state.statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
                com.voidnullvalue.icseelocal.ui.components.GradientButton(
                    text = "Guardar",
                    busy = state.busy,
                    enabled = !state.busy && !editable.hasInvalidInput(),
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    onClick = { viewModel.saveConfig(configName, editable.toJsonElement()) },
                )
            }
        }
    }
}
