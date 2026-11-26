package com.voidnullvalue.icseelocal.config

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Discovers and patches lighting / day-night fields across XM firmware variants.
 *
 * Cameras disagree on shape:
 * - `Camera.ParamEx[0].WhiteLight.WorkMode` ("Close"/"Open"/"Auto"/…) — white LED
 * - `Camera.ParamEx[0].DayNightSwitch` as **object** or **array** with `SwitchMode`
 * - `Camera.Param[0].DayNightColor` — legacy colour/IR mode
 */
data class CameraLightingCaps(
    val whiteLight: Boolean = false,
    val dayNightSwitch: Boolean = false,
    val dayNightColor: Boolean = false,
    val whiteLightMode: String? = null,
    val dayNightMode: Int? = null,
    val intelligentDoubleLight: Boolean = false,
    val motionLightLevel: Int? = null,
    val motionLightDurationSeconds: Int? = null,
) {
    val hasAnyLightControl: Boolean get() = whiteLight || dayNightSwitch || dayNightColor

    val summary: String
        get() = buildList {
            if (intelligentDoubleLight) add("Doble luz automática")
            else if (whiteLight) add("control de LED blancos")
            if (dayNightSwitch) add("cambio día y noche")
            if (dayNightColor) add("modo de imagen")
            if (isEmpty()) add("sin controles detectados")
        }.joinToString(", ")
}

object CameraLighting {
    fun probe(param: JsonElement?, paramEx: JsonElement?, whiteLight: JsonElement? = null): CameraLightingCaps {
        val chEx = channelObj(paramEx)
        val chParam = channelObj(param)
        val white = (whiteLight as? JsonObject) ?: findWhiteLight(chEx)
        val dns = findDayNightSwitch(chEx)
        val dnc = chParam?.get("DayNightColor")
        val moveTrig = white?.get("MoveTrigLight") as? JsonObject
        return CameraLightingCaps(
            whiteLight = white != null,
            dayNightSwitch = dns != null,
            dayNightColor = dnc != null,
            whiteLightMode = white?.let { readWorkMode(it) },
            dayNightMode = dns?.let { readSwitchMode(it) } ?: dnc?.let { parseIntish(it) },
            intelligentDoubleLight = isIntelligentDoubleLight(param, white),
            motionLightLevel = moveTrig?.get("Level")?.let { parseIntish(it) },
            motionLightDurationSeconds = moveTrig?.get("Duration")?.let { parseIntish(it) },
        )
    }

    /**
     * Cycles white LED when present; otherwise day/night mode.
     * Returns updated root config name + patched element, or null if unsupported.
     */
    fun toggle(
        param: JsonElement?,
        paramEx: JsonElement?,
        whiteLight: JsonElement? = null,
    ): ToggleResult? {
        val caps = probe(param, paramEx, whiteLight)
        if (whiteLight is JsonObject) {
            val next = nextWhiteMode(caps.whiteLightMode)
            val patched = patchDirectWhiteLight(whiteLight, next)
            return ToggleResult("Camera.WhiteLight", patched, "Luz: $next", caps.copy(whiteLightMode = next))
        }
        if (caps.whiteLight && paramEx != null) {
            val next = nextWhiteMode(caps.whiteLightMode)
            val patched = patchWhiteLight(paramEx, next) ?: return null
            return ToggleResult("Camera.ParamEx", patched, "Luz: $next", caps.copy(whiteLightMode = next))
        }
        if (caps.dayNightSwitch && paramEx != null) {
            val next = nextDayNight(caps.dayNightMode ?: 0)
            val patched = patchDayNightSwitch(paramEx, next) ?: return null
            val label = when (next) { 1 -> "Modo día"; 2 -> "Modo noche"; else -> "Día/noche automático" }
            return ToggleResult("Camera.ParamEx", patched, label, caps.copy(dayNightMode = next))
        }
        if (caps.dayNightColor && param != null) {
            val next = nextDayNightColor(caps.dayNightMode ?: 0)
            val patched = patchDayNightColor(param, next) ?: return null
            val label = when (next) { 1 -> "Día (color)"; 2 -> "Noche (IR)"; else -> "Color/IR automático" }
            return ToggleResult("Camera.Param", patched, label, caps.copy(dayNightMode = next))
        }
        return null
    }

    /** Verified on XM530_R80X20-PQ via VMS IntellMotionDetect and a physical walk test.
     * Keep exposure, gain, duration, sensitivity and schedule from the camera.
     */
    data class DoubleLightSettings(val param: JsonElement, val whiteLight: JsonObject)

    enum class Mode(val label: String, val dayNight: Int, val workMode: String) {
        WHITE("Color", 1, "Open"),
        INFRARED("Infrarrojo", 0, "Close"),
        INTELLIGENT("Automático", 3, "Intelligent"),
    }

    /** WHITE is a requested profile, not a verified physical LED state. */
    fun prepareMode(param: JsonElement?, whiteLight: JsonElement?, mode: Mode): DoubleLightSettings? {
        val base = prepareIntelligentDoubleLight(param, whiteLight) ?: return null
        val patched = mapChannel(base.param) { ch ->
            buildJsonObject {
                ch.forEach { (k, v) -> put(k, v) }
                put("DayNightColor", JsonPrimitive("0x" + mode.dayNight.toString(16).padStart(8, '0')))
            }
        } ?: return null
        return DoubleLightSettings(patched, patchDirectWhiteLight(base.whiteLight, mode.workMode))
    }

    fun matchesMode(param: JsonElement?, whiteLight: JsonElement?, mode: Mode): Boolean {
        val ch = channelObj(param) ?: return false
        val white = whiteLight as? JsonObject ?: return false
        return ch["DayNightColor"]?.let { parseIntish(it) } == mode.dayNight &&
            ch["IRCUTMode"]?.let { parseIntish(it) } == 0 &&
            readWorkMode(white)?.equals(mode.workMode, ignoreCase = true) == true
    }

    fun prepareIntelligentDoubleLight(
        param: JsonElement?,
        whiteLight: JsonElement?,
    ): DoubleLightSettings? {
        val white = whiteLight as? JsonObject ?: return null
        if (white["WorkMode"] !is JsonPrimitive || param == null) return null
        val patched = mapChannel(param) { ch ->
            if (ch["DayNightColor"] !is JsonPrimitive || ch["IRCUTMode"] !is JsonPrimitive) {
                return@mapChannel null
            }
            buildJsonObject {
                ch.forEach { (k, v) -> put(k, v) }
                put("DayNightColor", JsonPrimitive("0x00000003"))
                put("IRCUTMode", JsonPrimitive(0))
            }
        } ?: return null
        return DoubleLightSettings(patched, patchDirectWhiteLight(white, "Intelligent"))
    }

    fun isIntelligentDoubleLight(param: JsonElement?, whiteLight: JsonElement?): Boolean {
        val ch = channelObj(param) ?: return false
        val white = whiteLight as? JsonObject ?: return false
        return ch["DayNightColor"]?.let { parseIntish(it) } == 3 &&
            ch["IRCUTMode"]?.let { parseIntish(it) } == 0 &&
            readWorkMode(white)?.equals("Intelligent", ignoreCase = true) == true
    }

    fun setDirectWhiteLightMode(
        whiteLight: JsonElement?,
        workMode: String,
    ): ToggleResult? {
        val white = whiteLight as? JsonObject ?: return null
        val patched = patchDirectWhiteLight(white, workMode)
        val caps = probe(null, null, white).copy(whiteLightMode = workMode)
        return ToggleResult(
            "Camera.WhiteLight",
            patched,
            "White light: $workMode",
            caps,
        )
    }

    fun setMotionLightLevel(whiteLight: JsonElement?, level: Int): ToggleResult? {
        val white = whiteLight as? JsonObject ?: return null
        val patched = patchMoveTrigLight(white, level = level) ?: return null
        val caps = probe(null, null, patched)
        return ToggleResult(
            "Camera.WhiteLight",
            patched,
            "Sensibilidad de iluminación: $level",
            caps,
        )
    }

    fun setMotionLightDuration(whiteLight: JsonElement?, seconds: Int): ToggleResult? {
        val white = whiteLight as? JsonObject ?: return null
        val patched = patchMoveTrigLight(white, durationSeconds = seconds) ?: return null
        val caps = probe(null, null, patched)
        return ToggleResult(
            "Camera.WhiteLight",
            patched,
            "Duración de iluminación: ${seconds}s",
            caps,
        )
    }

    data class ToggleResult(
        val configName: String,
        val patched: JsonElement,
        val statusLabel: String,
        val caps: CameraLightingCaps,
    )

    private fun nextWhiteMode(current: String?): String = when (current?.lowercase()) {
        "open", "on", "keepopen", "1" -> "Close"
        "close", "off", "0", null -> "Open"
        else -> "Open" // Auto/Timing/etc. → force on
    }

    private fun nextDayNight(mode: Int): Int = when (mode) { 0 -> 1; 1 -> 2; else -> 0 }

    /** DayNightColor legacy: 0 often off/auto-ish; map cycle 0→1→2→0. */
    private fun nextDayNightColor(mode: Int): Int = when (mode) { 0 -> 1; 1 -> 2; else -> 0 }

    private fun channelObj(root: JsonElement?): JsonObject? = when (root) {
        is JsonArray -> root.firstOrNull() as? JsonObject
        is JsonObject -> root.values.firstOrNull { it is JsonArray }?.let { (it as JsonArray).firstOrNull() as? JsonObject }
            ?: root
        else -> null
    }

    private fun findWhiteLight(ch: JsonObject?): JsonObject? =
        ch?.get("WhiteLight") as? JsonObject

    private fun findDayNightSwitch(ch: JsonObject?): JsonElement? {
        val raw = ch?.get("DayNightSwitch") ?: return null
        return when (raw) {
            is JsonObject -> raw
            is JsonArray -> raw.firstOrNull()
            else -> null
        }
    }

    private fun readWorkMode(white: JsonObject): String? =
        (white["WorkMode"] as? JsonPrimitive)?.contentOrNull

    private fun readSwitchMode(dns: JsonElement): Int? = when (dns) {
        is JsonObject -> dns["SwitchMode"]?.let { parseIntish(it) }
        else -> null
    }

    private fun parseIntish(el: JsonElement): Int? {
        val p = el as? JsonPrimitive ?: return null
        val text = p.contentOrNull?.trim() ?: return null
        return if (text.startsWith("0x", ignoreCase = true)) text.substring(2).toIntOrNull(16)
        else text.toIntOrNull() ?: text.toDoubleOrNull()?.toInt()
    }

    private fun patchDirectWhiteLight(white: JsonObject, workMode: String): JsonObject =
        buildJsonObject {
            white.forEach { (k, v) -> if (k != "WorkMode") put(k, v) }
            put("WorkMode", JsonPrimitive(workMode))
        }

    private fun patchMoveTrigLight(
        white: JsonObject,
        level: Int? = null,
        durationSeconds: Int? = null,
    ): JsonObject? {
        val current = white["MoveTrigLight"] as? JsonObject ?: return null
        val updated = buildJsonObject {
            current.forEach { (k, v) -> put(k, v) }
            level?.let { put("Level", JsonPrimitive(it)) }
            durationSeconds?.let { put("Duration", JsonPrimitive(it)) }
        }
        return buildJsonObject {
            white.forEach { (k, v) -> if (k != "MoveTrigLight") put(k, v) }
            put("MoveTrigLight", updated)
        }
    }

    private fun patchWhiteLight(root: JsonElement, workMode: String): JsonElement? =
        mapChannel(root) { ch ->
            val white = ch["WhiteLight"] as? JsonObject ?: return@mapChannel null
            val newWhite = buildJsonObject {
                white.forEach { (k, v) -> if (k != "WorkMode") put(k, v) }
                put("WorkMode", JsonPrimitive(workMode))
            }
            buildJsonObject {
                ch.forEach { (k, v) -> if (k != "WhiteLight") put(k, v) }
                put("WhiteLight", newWhite)
            }
        }

    private fun patchDayNightSwitch(root: JsonElement, mode: Int): JsonElement? =
        mapChannel(root) { ch ->
            when (val dns = ch["DayNightSwitch"]) {
                is JsonObject -> {
                    val newDns = buildJsonObject {
                        dns.forEach { (k, v) -> if (k != "SwitchMode") put(k, v) }
                        put("SwitchMode", JsonPrimitive(mode))
                    }
                    buildJsonObject {
                        ch.forEach { (k, v) -> if (k != "DayNightSwitch") put(k, v) }
                        put("DayNightSwitch", newDns)
                    }
                }
                is JsonArray -> {
                    if (dns.isEmpty()) return@mapChannel null
                    val dns0 = dns[0] as? JsonObject ?: return@mapChannel null
                    val newDns0 = buildJsonObject {
                        dns0.forEach { (k, v) -> if (k != "SwitchMode") put(k, v) }
                        put("SwitchMode", JsonPrimitive(mode))
                    }
                    val newDns = buildJsonArray {
                        add(newDns0)
                        for (i in 1 until dns.size) add(dns[i])
                    }
                    buildJsonObject {
                        ch.forEach { (k, v) -> if (k != "DayNightSwitch") put(k, v) }
                        put("DayNightSwitch", newDns)
                    }
                }
                else -> null
            }
        }

    private fun patchDayNightColor(root: JsonElement, mode: Int): JsonElement? =
        mapChannel(root) { ch ->
            if (ch["DayNightColor"] == null) return@mapChannel null
            buildJsonObject {
                ch.forEach { (k, v) -> if (k != "DayNightColor") put(k, v) }
                put("DayNightColor", JsonPrimitive(mode))
            }
        }

    /** Rewrite channel 0 inside a Param / ParamEx array (or single object). */
    private fun mapChannel(root: JsonElement, transform: (JsonObject) -> JsonObject?): JsonElement? {
        when (root) {
            is JsonArray -> {
                if (root.isEmpty()) return null
                val first = root[0] as? JsonObject ?: return null
                val newFirst = transform(first) ?: return null
                return buildJsonArray {
                    add(newFirst)
                    for (i in 1 until root.size) add(root[i])
                }
            }
            is JsonObject -> {
                // Unusual envelope with nested array
                val key = root.keys.firstOrNull { root[it] is JsonArray }
                if (key != null) {
                    val arr = root[key] as JsonArray
                    val mapped = mapChannel(arr, transform) as? JsonArray ?: return null
                    return buildJsonObject {
                        root.forEach { (k, v) -> if (k != key) put(k, v) }
                        put(key, mapped)
                    }
                }
                return transform(root)
            }
            else -> return null
        }
    }
}
