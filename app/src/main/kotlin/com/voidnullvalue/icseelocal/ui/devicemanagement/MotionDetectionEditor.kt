package com.voidnullvalue.icseelocal.ui.devicemanagement

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * Friendly editor for Detect.MotionDetect.
 *
 * The camera exposes one large DVRIP structure shared by many Xiongmai models.
 * The generic JSON editor is intentionally not used here: it would expose raw
 * masks, PIR fields, repeated PTZ arrays and other firmware internals that are
 * not useful for normal operation. Hidden values remain in [root] untouched and
 * are therefore round-tripped exactly when the user presses Guardar.
 */
@Composable
fun MotionDetectionEditor(root: EditableJson) {
    val obj = root.findMotionObject()
    if (obj == null) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                "La cámara respondió, pero esta versión del firmware usa una estructura de detección no reconocida. Los valores internos se conservarán sin cambios.",
                modifier = Modifier.padding(14.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val enabled = obj.directPrim("Enable")
    val eventHandler = obj.directNode("EventHandler")
    val recordEnable = eventHandler?.findPrim("RecordEnable")
    val snapshotEnable = eventHandler?.findPrim("SnapEnable")
    val messageEnable = eventHandler?.findPrim("MessageEnable")
    val logEnable = eventHandler?.findPrim("LogEnable")
    val recordLatch = eventHandler?.findPrim("RecordLatch")
    val eventLatch = eventHandler?.findPrim("EventLatch")
    val timeSections = obj.collectPrims("TimeSection")
    val regions = obj.collectPrims("Region")
    val sensitivity = obj.directPrim("Level")

    var showSchedule by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
        SectionTitle("Detección")
        enabled?.let {
            FriendlySwitch(
                node = it,
                label = "Detectar movimiento",
                description = "Activa la detección de movimiento de la cámara.",
            )
        }

        sensitivity?.let { level ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("Sensibilidad", style = MaterialTheme.typography.titleSmall)
                    Text(
                        motionSensitivityLabel(parseUnsigned(level.text.value)?.toInt()),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                    Row(Modifier.fillMaxWidth()) {
                        TextButton(onClick = { level.setNumericValue(5) }) { Text("Alta") }
                        TextButton(onClick = { level.setNumericValue(6) }) { Text("Muy alta") }
                    }
                    Text(
                        "Alta usa nivel 5; Muy alta usa el máximo del protocolo (nivel 6).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("Zona de detección", style = MaterialTheme.typography.titleSmall)
                Text(
                    regionSummary(regions),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 3.dp),
                )
                Text(
                    "La máscara interna de celdas se conserva sin mostrar sus números técnicos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (regions.isNotEmpty()) {
                    TextButton(onClick = { regions.forEach { it.setFullRegionMask() } }) {
                        Text("Usar toda la imagen")
                    }
                }
            }
        }

        if (timeSections.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("Horario de detección", style = MaterialTheme.typography.titleSmall)
                    Text(
                        scheduleSummary(timeSections),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                    TextButton(onClick = { showSchedule = !showSchedule }) {
                        Text(if (showSchedule) "Ocultar detalle" else "Ver detalle")
                    }
                    if (showSchedule) {
                        ScheduleDetail(timeSections)
                    }
                }
            }
        }

        SectionTitle("Grabación")
        if (recordEnable != null) {
            FriendlySwitch(
                node = recordEnable,
                label = "Grabar al detectar",
                description = "Guarda video en la microSD cuando se produce un evento de movimiento.",
            )
            val active = recordEnable.isEnabledValue()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                Text(
                    if (active) {
                        "Activado. Con el horario de grabación en “Por movimiento”, la cámara puede guardar solo los eventos."
                    } else {
                        "Desactivado. Actívalo para que los eventos de movimiento se graben en la microSD."
                    },
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        } else {
            Text(
                "La cámara no devolvió el campo de grabación por evento en esta configuración.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        recordLatch?.let {
            NumericPrimField(
                node = it,
                label = "Segundos después del movimiento",
                description = "Tiempo adicional de grabación después de que termina el evento.",
            )
        }

        SectionTitle("Avisos")
        messageEnable?.let {
            FriendlySwitch(
                node = it,
                label = "Avisos de detección",
                description = "Solicita los avisos de movimiento que admite el firmware.",
            )
        }

        Spacer(Modifier.height(6.dp))
        TextButton(onClick = { showAdvanced = !showAdvanced }) {
            Text(if (showAdvanced) "Ocultar opciones avanzadas" else "Opciones avanzadas")
        }

        if (showAdvanced) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("Opciones seguras", style = MaterialTheme.typography.titleSmall)
                    snapshotEnable?.let {
                        FriendlySwitch(
                            node = it,
                            label = "Capturar imagen al detectar",
                            description = "Solicita una fotografía cuando ocurre el evento, si el firmware lo admite.",
                        )
                    }
                    logEnable?.let {
                        FriendlySwitch(
                            node = it,
                            label = "Registrar evento",
                            description = "Anota el evento en el registro interno de la cámara.",
                        )
                    }
                    eventLatch?.let {
                        NumericPrimField(
                            node = it,
                            label = "Retención del evento (s)",
                            description = "Mantiene activo el estado del evento; no es la duración del video. 2–5 s es un valor razonable. La duración posterior del video se controla arriba en “Segundos después del movimiento”.",
                        )
                    }
                    Text(
                        "FTP, correo, MMS, salida cableada, matriz de video, PIR, PTZ y máscaras internas se conservan sin cambios. No se muestran porque su presencia en el protocolo no confirma que este modelo tenga ese hardware o servicio.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
    )
}

@Composable
private fun FriendlySwitch(
    node: EditableJson.Prim,
    label: String,
    description: String,
) {
    var raw by node.text
    val checked = node.isEnabledValue(raw)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = { on -> raw = node.encodeEnabled(on) },
        )
    }
}

@Composable
private fun NumericPrimField(
    node: EditableJson.Prim,
    label: String,
    description: String,
) {
    var value by node.text
    OutlinedTextField(
        value = value,
        onValueChange = { next ->
            val filtered = next.filter { it.isDigit() }
            value = filtered
            node.inputError.value = if (filtered.isBlank()) "Introduce un número." else null
        },
        label = { Text(label) },
        supportingText = { Text(node.inputError.value ?: description) },
        isError = node.inputError.value != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    )
}

@Composable
private fun ScheduleDetail(timeSections: List<EditableJson.Prim>) {
    val days = listOf("Domingo", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado")
    val perDay = if (timeSections.size >= 7 && timeSections.size % 7 == 0) timeSections.size / 7 else 0
    if (perDay == 0) {
        Text(
            "La cámara devolvió ${timeSections.size} períodos. Se conservan sin modificar.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    days.forEachIndexed { dayIndex, day ->
        val sections = timeSections.subList(dayIndex * perDay, (dayIndex + 1) * perDay)
        val active = sections.mapNotNull { friendlyActiveTime(it.text.value) }
        Text(
            "$day: ${if (active.isEmpty()) "sin horario" else active.joinToString(", ")}",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(vertical = 2.dp),
        )
    }
}

private fun scheduleSummary(timeSections: List<EditableJson.Prim>): String {
    val perDay = if (timeSections.size >= 7 && timeSections.size % 7 == 0) timeSections.size / 7 else return "Programación guardada en la cámara"
    val dayValues = (0 until 7).map { day ->
        timeSections.subList(day * perDay, (day + 1) * perDay).mapNotNull { friendlyActiveTime(it.text.value) }
    }
    if (dayValues.all { it.size == 1 && it[0] == "00:00–24:00" }) return "Todos los días · 24 horas"
    if (dayValues.distinct().size == 1 && dayValues.first().isNotEmpty()) return "Todos los días · ${dayValues.first().joinToString(", ")}"
    return "Horario personalizado"
}

private fun friendlyActiveTime(raw: String): String? {
    val parts = raw.trim().split(' ', limit = 2)
    if (parts.size < 2 || parts[0] == "0") return null
    val range = parts[1].split('-', limit = 2)
    if (range.size != 2) return null
    fun short(t: String): String = t.split(':').take(2).joinToString(":")
    return "${short(range[0])}–${short(range[1])}"
}

private fun regionSummary(regions: List<EditableJson.Prim>): String {
    if (regions.isEmpty()) return "Configuración conservada"
    val values = regions.mapNotNull { parseUnsigned(it.text.value) }
    if (values.size == regions.size && values.all { it == 0xffffffffL || it == 0x7fffffffL }) return "Toda la imagen"
    if (values.size == regions.size && values.all { it == 0L }) return "Sin celdas activas"
    return "Zona personalizada"
}

private fun motionSensitivityLabel(level: Int?): String = when (level) {
    6 -> "Muy alta · nivel 6"
    5 -> "Alta · nivel 5"
    null -> "Sin dato"
    else -> "Nivel $level"
}

private fun EditableJson.Prim.setNumericValue(value: Int) {
    text.value = when (kind) {
        EditableJson.Prim.Kind.STRING -> if (initial.startsWith("0x", ignoreCase = true)) {
            "0x" + value.toString(16).padStart((initial.length - 2).coerceAtLeast(1), '0')
        } else value.toString()
        EditableJson.Prim.Kind.DOUBLE -> "$value.0"
        EditableJson.Prim.Kind.INT, EditableJson.Prim.Kind.LONG -> value.toString()
        EditableJson.Prim.Kind.BOOLEAN -> (value != 0).toString()
    }
    inputError.value = null
}

private fun EditableJson.Prim.setFullRegionMask() {
    text.value = when (kind) {
        EditableJson.Prim.Kind.STRING -> if (initial.startsWith("0x", ignoreCase = true)) "0xffffffff" else "4294967295"
        EditableJson.Prim.Kind.LONG -> "4294967295"
        // JSON Int cannot represent unsigned 0xffffffff; all positive bits still cover the valid grid cells.
        EditableJson.Prim.Kind.INT -> Int.MAX_VALUE.toString()
        EditableJson.Prim.Kind.DOUBLE -> "4294967295.0"
        EditableJson.Prim.Kind.BOOLEAN -> "true"
    }
    inputError.value = null
}

private fun EditableJson.findMotionObject(): EditableJson.Obj? = when (this) {
    is EditableJson.Obj -> {
        val hasEnable = entries.any { it.first == "Enable" }
        val hasEventHandler = entries.any { it.first == "EventHandler" }
        if (hasEnable && hasEventHandler) this
        else entries.asSequence().mapNotNull { it.second.findMotionObject() }.firstOrNull()
    }
    is EditableJson.Arr -> items.asSequence().mapNotNull { it.findMotionObject() }.firstOrNull()
    is EditableJson.Prim, is EditableJson.Null -> null
}

private fun EditableJson.Obj.directNode(key: String): EditableJson? = entries.firstOrNull { it.first == key }?.second
private fun EditableJson.Obj.directPrim(key: String): EditableJson.Prim? = directNode(key) as? EditableJson.Prim

private fun EditableJson.findPrim(fieldKey: String): EditableJson.Prim? = when (this) {
    is EditableJson.Prim -> if (this.fieldKey == fieldKey) this else null
    is EditableJson.Obj -> entries.asSequence().mapNotNull { it.second.findPrim(fieldKey) }.firstOrNull()
    is EditableJson.Arr -> items.asSequence().mapNotNull { it.findPrim(fieldKey) }.firstOrNull()
    is EditableJson.Null -> null
}

private fun EditableJson.collectPrims(fieldKey: String): List<EditableJson.Prim> = when (this) {
    is EditableJson.Prim -> if (this.fieldKey == fieldKey) listOf(this) else emptyList()
    is EditableJson.Obj -> entries.flatMap { it.second.collectPrims(fieldKey) }
    is EditableJson.Arr -> items.flatMap { it.collectPrims(fieldKey) }
    is EditableJson.Null -> emptyList()
}

private fun EditableJson.Prim.isEnabledValue(rawValue: String = text.value): Boolean {
    if (rawValue.equals("true", ignoreCase = true)) return true
    if (rawValue.equals("false", ignoreCase = true)) return false
    return (parseUnsigned(rawValue) ?: 0L) != 0L
}

private fun EditableJson.Prim.encodeEnabled(enabled: Boolean): String = when (kind) {
    EditableJson.Prim.Kind.BOOLEAN -> enabled.toString()
    EditableJson.Prim.Kind.DOUBLE -> if (enabled) "1.0" else "0.0"
    EditableJson.Prim.Kind.INT, EditableJson.Prim.Kind.LONG -> if (enabled) "1" else "0"
    EditableJson.Prim.Kind.STRING -> {
        when {
            initial.startsWith("0x", ignoreCase = true) -> if (enabled) "0x00000001" else "0x00000000"
            initial.equals("true", ignoreCase = true) || initial.equals("false", ignoreCase = true) -> enabled.toString()
            else -> if (enabled) "1" else "0"
        }
    }
}

private fun parseUnsigned(raw: String): Long? {
    val value = raw.trim()
    return if (value.startsWith("0x", ignoreCase = true)) {
        value.substring(2).toLongOrNull(16)
    } else {
        value.toLongOrNull()
    }
}
