package com.voidnullvalue.icseelocal.ui.devicemanagement

/** Presentation conversion only. The JSON type and unchanged wire value are preserved. */
object SettingValueCodec {
    private val ipKeys = setOf("HostIP", "GateWay", "Submask", "Dns1", "Dns2")
    val channelMasks = setOf("RecordMask", "SnapShotMask", "ShowInfoMask", "MatrixMask", "TourMask", "AlarmOutMask")
    fun isIp(key: String) = key in ipKeys
    fun isHex(value: String) = value.matches(Regex("0[xX][0-9a-fA-F]{1,8}"))
    fun number(value: String): Long? = if (isHex(value)) value.substring(2).toLongOrNull(16) else value.toLongOrNull()
    fun display(key: String, wire: String): String {
        if (!isHex(wire)) return wire
        val n = number(wire) ?: return wire
        return if (isIp(key)) (0..3).joinToString(".") { ((n shr (8 * it)) and 255).toString() }
        else n.toString()
    }
    fun encode(key: String, display: String, original: String): String? {
        if (isIp(key)) {
            val octets = display.split('.')
            if (octets.size != 4 || octets.any { !it.matches(Regex("[0-9]{1,3}")) || it.toInt() !in 0..255 }) return null
            if (!isHex(original)) return octets.joinToString(".") { it.toInt().toString() }
            val n = octets.mapIndexed { i, s -> s.toLong() shl (8 * i) }.fold(0L) { a, b -> a or b }
            return "0x" + n.toString(16).uppercase().padStart(8, '0')
        }
        if (!isHex(original)) return display
        val n = display.toLongOrNull()?.takeIf { it in 0..0xFFFFFFFFL } ?: return null
        return "0x" + n.toString(16).uppercase().padStart(original.length - 2, '0')
    }
    fun validTimeSection(value: String): Boolean {
        val m = Regex("([0-7]) ([0-9]{2}):([0-9]{2}):([0-9]{2})-([0-9]{2}):([0-9]{2}):([0-9]{2})").matchEntire(value) ?: return false
        fun seconds(start: Int): Int? {
            val h = m.groupValues[start].toInt(); val min = m.groupValues[start + 1].toInt(); val sec = m.groupValues[start + 2].toInt()
            if (min !in 0..59 || sec !in 0..59 || h !in 0..24 || (h == 24 && (min != 0 || sec != 0))) return null
            return h * 3600 + min * 60 + sec
        }
        val start = seconds(2) ?: return false
        val end = seconds(5) ?: return false
        return start <= end
    }
}
