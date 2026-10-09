package com.voidnullvalue.icseelocal.ui.blepairing

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voidnullvalue.icseelocal.ble.BleCameraBeacon
import com.voidnullvalue.icseelocal.ui.components.RevealablePasswordField
import com.voidnullvalue.icseelocal.ble.BlePairedCamera
import com.voidnullvalue.icseelocal.ble.CameraBlePairingClient

private val requiredBlePermissions: Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlePairingScreen(
    onPaired: (BlePairedCamera) -> Unit,
    onCancel: () -> Unit,
    viewModel: BlePairingViewModel = viewModel(),
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(hasAllPermissions(context, requiredBlePermissions))
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        hasPermission = results.values.all { it }
    }

    val beacons by viewModel.beacons.collectAsState()
    val scanError by viewModel.scanError.collectAsState()
    val pairingState by viewModel.pairingState.collectAsState()
    var selectedAddress by remember { mutableStateOf<String?>(null) }
    var ssid by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    LaunchedEffect(hasPermission) {
        if (hasPermission) viewModel.startScan() else permissionLauncher.launch(requiredBlePermissions)
    }
    DisposableEffect(Unit) { onDispose { viewModel.stopScan() } }

    com.voidnullvalue.icseelocal.ui.components.AppScaffold(title = "Vincular por Bluetooth", onBack = onCancel) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState())) {
            when (val state = pairingState) {
                is BlePairingUiState.Idle -> {
                    if (!hasPermission) {
                        Text("Se necesita permiso de Bluetooth para buscar cámaras.")
                    } else {
                        Text("Buscando cámaras en modo de vinculación…", style = MaterialTheme.typography.titleMedium)
                        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            beacons.forEach { beacon ->
                                BeaconRow(beacon, selected = beacon.address == selectedAddress, onClick = { selectedAddress = beacon.address })
                            }
                            if (beacons.isEmpty()) {
                                val err = scanError
                                if (err != null) {
                                    Text("Error de búsqueda: $err", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                } else {
                                    Text("Todavía no se encontraron cámaras. Comprueba que estén encendidas y en modo de vinculación.", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = ssid,
                            onValueChange = { ssid = it },
                            label = { Text("Nombre de la red wifi (SSID)") },
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        )
                        RevealablePasswordField(
                            value = password,
                            onValueChange = { password = it },
                            label = "Contraseña del wifi",
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                            Button(
                                onClick = { selectedAddress?.let { viewModel.pair(it, ssid, password) } },
                                enabled = selectedAddress != null && ssid.isNotBlank(),
                                modifier = Modifier.padding(end = 8.dp),
                            ) { Text("Vincular") }
                            Button(onClick = onCancel) { Text("Cancelar") }
                        }
                    }
                }
                is BlePairingUiState.Pairing -> {
                    Row(Modifier.fillMaxWidth().padding(top = 32.dp)) {
                        CircularProgressIndicator(Modifier.padding(end = 12.dp))
                        Text("Vinculando: enviando los datos del wifi por Bluetooth…")
                    }
                }
                is BlePairingUiState.Success -> {
                    Text("✓ Vinculada", style = MaterialTheme.typography.titleMedium)
                    Text("Cámara conectada a la red: ${state.camera.host}", modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)

                    // Highlight the provisioned credentials prominently so they're not lost.
                    // These come from the camera's ACK and will be saved when the user continues.
                    if (state.camera.xkfuUsername != null && state.camera.xkfuPassword != null) {
                        // Show real provisioned account (not factory admin)
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        ) {
                            // Selectable so the user can long-press to copy either field --
                            // there's no clean single "value" to put on a clipboard button here.
                            SelectionContainer {
                                Column(Modifier.padding(16.dp)) {
                                    Text("Datos de acceso creados al vincular:", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        "Usuario: ${state.camera.xkfuUsername}",
                                        modifier = Modifier.padding(top = 12.dp),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    RevealablePasswordField(
                                        value = state.camera.xkfuPassword,
                                        onValueChange = {},
                                        label = "Contraseña de la cámara",
                                        readOnly = true,
                                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    )
                                    Text(
                                        "Guarda estos datos; los necesitarás para acceder a la cámara.",
                                        modifier = Modifier.padding(top = 12.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    state.camera.mac?.let {
                                        Text("MAC: $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        // Fallback: show admin account from ACK
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            SelectionContainer {
                                Column(Modifier.padding(16.dp)) {
                                    Text("Datos de acceso recibidos de la cámara:", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        "Usuario: ${state.camera.username}",
                                        modifier = Modifier.padding(top = 12.dp),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    RevealablePasswordField(
                                        value = state.camera.password,
                                        onValueChange = {},
                                        label = "Contraseña de la cámara",
                                        readOnly = true,
                                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    )
                                    state.camera.mac?.let {
                                        Text("MAC: $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
                                    }
                                }
                            }
                        }
                    }

                    Button(onClick = { onPaired(state.camera) }, modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
                        Text("Continuar a los ajustes de cámara")
                    }
                }
                is BlePairingUiState.Failed -> {
                    if (state.errorCode == CameraBlePairingClient.ERROR_PROVISIONED_NO_ACK) {
                        // Not a real failure: the credentials were sent and the camera is
                        // joining WiFi; it just didn't report back over Bluetooth.
                        Text("✓ Datos enviados a la cámara", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "La cámara está conectándose al wifi. Se perdió Bluetooth antes de recibir su dirección; comprueba la conexión en la red.",
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        ) {
                            SelectionContainer {
                                Column(Modifier.padding(16.dp)) {
                                    Text("No se pudieron recuperar los datos de acceso asignados", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        "Añade la cámara por su dirección IP con sus datos de acceso. Después podrás cambiar la contraseña.",
                                        modifier = Modifier.padding(top = 8.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    Text(
                                        "Acceso de fábrica usado por este método: admin / sin contraseña (según modelo)",
                                        modifier = Modifier.padding(top = 12.dp),
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                }
                            }
                        }
                    } else {
                        val errorMessage = when (state.errorCode) {
                            CameraBlePairingClient.ERROR_BLUETOOTH_DISABLED -> "Bluetooth está desactivado. Actívalo y vuelve a intentar."
                            else -> "Falló la vinculación (código ${state.errorCode}). Comprueba el modo de vinculación y reintenta."
                        }
                        Text(errorMessage, style = MaterialTheme.typography.titleMedium)
                    }
                    state.detail?.let {
                        Text(it, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                        Button(onClick = { viewModel.reset(); viewModel.startScan() }, modifier = Modifier.padding(end = 8.dp)) { Text("Reintentar") }
                        Button(onClick = onCancel) { Text("Cancelar") }
                    }
                }
            }
        }
    }
}

@Composable
private fun BeaconRow(beacon: BleCameraBeacon, selected: Boolean, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(onClick = onClick),
        colors = if (selected) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp)) {
            Column(Modifier.padding(end = 8.dp)) {
                Text(beacon.name ?: beacon.address, style = MaterialTheme.typography.titleSmall)
                Text(beacon.address, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun hasAllPermissions(context: Context, permissions: Array<String>): Boolean =
    permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
