package com.eggfine.hypergo.utils

internal const val UNKNOWN_SSID = "<unknown ssid>"

/** The address as a number; `null` for anything but four plain numbers from 0 to 255. */
internal fun parseIpv4(ip: String): Int? {
    val parts = ip.trim().split('.')
    if (parts.size != 4) return null
    var result = 0
    for (part in parts) {
        if (part.isEmpty() || part.length > 3 || !part.all { it in '0'..'9' }) return null
        if (part.length > 1 && part[0] == '0') return null
        val v = part.toIntOrNull() ?: return null
        if (v !in 0..255) return null
        result = (result shl 8) or v
    }
    return result
}

internal fun formatIpv4(value: Int): String =
    "${(value ushr 24) and 0xFF}.${(value ushr 16) and 0xFF}.${(value ushr 8) and 0xFF}.${value and 0xFF}"

/** The name of a network without the quotes that Android puts around it; empty when Android does not tell it. */
internal fun unquoteSsid(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed == UNKNOWN_SSID) return ""
    return if (trimmed.length >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) trimmed.substring(1, trimmed.length - 1) else trimmed
}
