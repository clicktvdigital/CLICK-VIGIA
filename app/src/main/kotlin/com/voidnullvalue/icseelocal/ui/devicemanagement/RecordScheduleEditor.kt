package com.voidnullvalue.icseelocal.ui.devicemanagement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidnullvalue.icseelocal.ui.components.SectionCard

private val DAY_NAMES = listOf("Domingo", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado")
private val REC_TYPES = listOf(
    0 to "Desactivado",
    1 to "Continua",
    2 to "Por movimiento",
    4 to "Por alarma",
    3 to "Continua y movimiento",
    5 to "Continua y alarma",
    6 to "Movimiento y alarma",
    7 to "Todos los eventos",
)

/**
 * Friendly weekly recording editor for Xiongmai's native `Record` JSON.
 *
 * Important: this firmware stores TWO parallel 7x6 matrices:
 *  - `TimeSection`: worksheet only; its leading number is 1=enabled / 0=disabled.
 *  - `Mask`: recording-type bit mask; bit0=regular, bit1=motion, bit2=alarm.
 *
 * Older revisions incorrectly treated the TimeSection prefix itself as the record
 * type and left Mask=0x7 untouched. That makes the UI say "Por movimiento" while
 * the firmware still has regular+motion+alarm enabled. This editor always updates
 * both matrices together when Mask is present.
 */
@Composable
fun RecordScheduleEditor(
    root: EditableJson,
    onApplyPreset: ((kotlinx.serialization.json.JsonElement) -> Unit)? = null,
) {
    val timeSection = findRecordArray(root, "TimeSection")
    if (timeSection == null || timeSection.items.isEmpty()) {
        Text(
            "La cámara no devolvió un horario de grabación reconocible.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val maskArray = findRecordArray(root, "Mask")

    val timeDays = timeSection.items.map { day ->
        (day as? EditableJson.Arr)?.items?.filterIsInstance<EditableJson.Prim>() ?: emptyList()
    }
    val maskDays = maskArray?.items?.map { day ->
        (day as? EditableJson.Arr)?.items?.filterIsInstance<EditableJson.Prim>() ?: emptyList()
    }

    val days = timeDays.mapIndexed { dayIndex, times ->
        times.mapIndexed { sectionIndex, timePrim ->
            ScheduleCell(
                time = timePrim,
                mask = maskDays?.getOrNull(dayIndex)?.getOrNull(sectionIndex),
            )
        }
    }

    Column(Modifier.fillMaxWidth()) {
        SectionCard(title = "Ahorro de espacio") {
            Text(
                "Para tarjetas pequeñas, usa solo movimiento. La app sincroniza el horario y la máscara de tipo que usa realmente el firmware.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    days.forEach { sections ->
                        sections.forEachIndexed { index, cell ->
                            val current = parseTime(cell.time.text.value)
                            if (index == 0) {
                                cell.time.text.value = formatTime(current.copy(enabled = true, start = "00:00", end = "24:00"))
                                cell.setType(2)
                            } else {
                                cell.time.text.value = formatTime(current.copy(enabled = false))
                                cell.setType(0)
                            }
                        }
                    }
                    findPrimByKey(root, "RecordMode")
                        ?.takeIf { it.kind == EditableJson.Prim.Kind.STRING }
                        ?.text
                        ?.value = "ConfigRecord"
                    onApplyPreset?.invoke(root.toJsonElement())
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text("Aplicar solo movimiento 24/7")
            }
            Text(
                "Se guarda como horario activo 24/7 + tipo Movimiento (máscara 0x2). “Grabar al detectar” también debe estar activado.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        days.forEachIndexed { d, sections ->
            DayCard(
                name = DAY_NAMES.getOrElse(d) { "Día ${d + 1}" },
                sections = sections,
                onCopyToAll = {
                    val source = sections.map { it.snapshot() }
                    days.forEach { target ->
                        target.forEachIndexed { i, cell -> source.getOrNull(i)?.let { snapshot -> cell.restore(snapshot) } }
                    }
                },
            )
        }
    }
}

private data class CellSnapshot(val time: String, val type: Int)

private data class ScheduleCell(
    val time: EditableJson.Prim,
    val mask: EditableJson.Prim?,
) {
    fun window(): TimeWindow = parseTime(time.text.value)

    fun type(): Int {
        val maskValue = mask?.text?.value?.let(::parseMask)
        // Legacy fallback only for cameras that truly do not expose the parallel Mask matrix.
        return maskValue ?: parseLegacyType(time.text.value)
    }

    fun setType(value: Int) {
        if (mask != null) {
            mask.text.value = formatMask(value, mask.text.value)
            val current = window()
            time.text.value = formatTime(current.copy(enabled = value != 0))
        } else {
            val current = window()
            time.text.value = formatLegacy(value, current.start, current.end)
        }
    }

    fun snapshot() = CellSnapshot(time.text.value, type())

    fun restore(snapshot: CellSnapshot) {
        time.text.value = snapshot.time
        setType(snapshot.type)
    }
}

@Composable
private fun DayCard(name: String, sections: List<ScheduleCell>, onCopyToAll: () -> Unit) {
    SectionCard(title = name) {
        val active = sections.filter { it.window().enabled && it.type() != 0 }
        if (active.isEmpty()) {
            Text(
                "Sin grabación el $name.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        active.forEach { SectionRow(it) }

        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            val firstOff = sections.firstOrNull { !it.window().enabled || it.type() == 0 }
            if (firstOff != null) {
                TextButton(onClick = {
                    val w = firstOff.window()
                    firstOff.time.text.value = formatTime(w.copy(enabled = true, start = "00:00", end = "24:00"))
                    // Safer default for a security camera with limited storage.
                    firstOff.setType(2)
                }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.width(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Añadir horario")
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onCopyToAll) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.width(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Copiar a todos los días")
            }
        }
    }
}

@Composable
private fun SectionRow(cell: ScheduleCell) {
    val timeText by cell.time.text
    // Reading the state makes Compose update when setType mutates Mask.
    val maskText = cell.mask?.text?.value
    @Suppress("UNUSED_VARIABLE") val recomposeMask = maskText
    val win = parseTime(timeText)
    val type = cell.type()

    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TypeDropdown(type, Modifier.weight(1f)) { newType -> cell.setType(newType) }
            IconButton(onClick = {
                cell.time.text.value = formatTime(win.copy(enabled = false))
                cell.setType(0)
            }) {
                Icon(Icons.Default.Close, contentDescription = "Quitar horario", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TimeField(win.start, Modifier.weight(1f)) {
                cell.time.text.value = formatTime(win.copy(enabled = true, start = it))
            }
            Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TimeField(win.end, Modifier.weight(1f)) {
                cell.time.text.value = formatTime(win.copy(enabled = true, end = it))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TypeDropdown(type: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val label = REC_TYPES.firstOrNull { it.first == type }?.second ?: "Tipo $type"
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = label,
            onValueChange = {},
            readOnly = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            REC_TYPES.filter { it.first != 0 }.forEach { (value, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(value); expanded = false })
            }
        }
    }
}

@Composable
private fun TimeField(value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it) },
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(textAlign = TextAlign.Center, fontSize = 14.sp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

private data class TimeWindow(val enabled: Boolean, val start: String, val end: String)

private fun parseTime(s: String): TimeWindow {
    val sp = s.trim().split(Regex("\\s+"), limit = 2)
    val enabled = (sp.getOrNull(0)?.toIntOrNull() ?: 0) != 0
    val range = (sp.getOrNull(1) ?: "00:00:00-24:00:00").split("-")
    fun hm(t: String?) = (t ?: "00:00:00").trim().let { if (it.length >= 5) it.substring(0, 5) else it }
    return TimeWindow(enabled, hm(range.getOrNull(0)), hm(range.getOrNull(1)))
}

private fun parseLegacyType(s: String): Int = s.trim().substringBefore(' ').toIntOrNull() ?: 0

private fun parseMask(s: String): Int? = runCatching {
    val cleaned = s.trim()
    when {
        cleaned.startsWith("0x", ignoreCase = true) -> cleaned.substring(2).toLong(16).toInt()
        else -> cleaned.toInt()
    }
}.getOrNull()

private fun formatMask(value: Int, original: String): String {
    val cleaned = original.trim()
    return if (cleaned.startsWith("0x", ignoreCase = true)) {
        val width = (cleaned.length - 2).coerceAtLeast(8)
        "0x" + value.toString(16).uppercase().padStart(width, '0')
    } else {
        value.toString()
    }
}

private fun formatTime(w: TimeWindow): String = "${if (w.enabled) 1 else 0} ${sec(w.start)}-${sec(w.end)}"

private fun formatLegacy(type: Int, start: String, end: String): String = "$type ${sec(start)}-${sec(end)}"

private fun sec(t: String): String {
    val cleaned = t.trim()
    return when {
        cleaned.count { it == ':' } >= 2 -> cleaned
        cleaned.contains(':') -> "$cleaned:00"
        else -> "$cleaned:00:00"
    }
}

private fun findPrimByKey(root: EditableJson, key: String): EditableJson.Prim? = when (root) {
    is EditableJson.Obj -> root.entries.firstNotNullOfOrNull { (k, v) ->
        if (k == key) v as? EditableJson.Prim else findPrimByKey(v, key)
    }
    is EditableJson.Arr -> root.items.firstNotNullOfOrNull { findPrimByKey(it, key) }
    else -> null
}

private fun findRecordArray(root: EditableJson, key: String): EditableJson.Arr? {
    fun EditableJson.get(name: String): EditableJson? =
        (this as? EditableJson.Obj)?.entries?.firstOrNull { it.first == name }?.second
    val record = root.get("Record") ?: root
    val channel = when (record) {
        is EditableJson.Arr -> record.items.firstOrNull() as? EditableJson.Obj
        is EditableJson.Obj -> record
        else -> null
    } ?: return null
    return channel.entries.firstOrNull { it.first == key }?.second as? EditableJson.Arr
}
