package com.leefly.lyricbridge.device

import java.net.URI

class PairingCode private constructor(val deviceId: String, val token: String, val address: DeviceAddress?) {
    companion object {
        private val idFormat = Regex("[A-Za-z0-9_-]{6,48}")
        private val tokenFormat = Regex("[A-Za-z0-9_-]{22,64}")
        private val shortCodeFormat = Regex("[0-9]{6}")

        fun parse(text: String): PairingCode? {
            if (text.length > 240) return null
            val uri = try {
                URI(text.trim())
            } catch (_: java.net.URISyntaxException) {
                return null
            }
            if (uri.scheme != "lyricbridge" || uri.rawAuthority != "pair" ||
                uri.rawPath != "" || uri.rawFragment != null
            ) return null

            val entries = uri.rawQuery?.split('&') ?: return null
            val values = mutableMapOf<String, String>()
            for (entry in entries) {
                val key = entry.substringBefore('=', "")
                val value = entry.substringAfter('=', "")
                if (key !in setOf("v", "id", "token", "ip") || value.isEmpty() || values.put(key, value) != null) {
                    return null
                }
            }
            val id = values["id"] ?: return null
            val token = values["token"] ?: return null
            if (values["v"] != "1" || !idFormat.matches(id) || !tokenFormat.matches(token)) return null
            val address = values["ip"]?.let { DeviceAddress.parse(it) ?: return null }
            return PairingCode(id, token, address)
        }

        fun isShortCode(value: String): Boolean = shortCodeFormat.matches(value)
    }
}
