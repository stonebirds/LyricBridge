package com.leefly.lyricbridge.device

class DeviceAddress private constructor(val host: String, val port: Int) {
    companion object {
        const val defaultPort = 8787

        fun parse(input: String): DeviceAddress? {
            val parts = input.trim().split(':')
            if (parts.size !in 1..2) return null
            val octets = parts[0].split('.')
            if (octets.size != 4 || octets.any { octet ->
                    octet.length !in 1..3 || octet.any { it !in '0'..'9' } ||
                        octet.toInt() !in 0..255 || (octet.length > 1 && octet.startsWith('0'))
                }
            ) return null
            val port = if (parts.size == 1) defaultPort else {
                val rawPort = parts[1]
                if (rawPort.length !in 1..5 || rawPort.any { it !in '0'..'9' }) return null
                rawPort.toInt().takeIf { it in 1..65535 } ?: return null
            }
            return DeviceAddress(parts[0], port)
        }
    }
}
