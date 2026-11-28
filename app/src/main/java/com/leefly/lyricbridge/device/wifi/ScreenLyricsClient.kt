package com.leefly.lyricbridge.device.wifi

import android.net.Network
import com.leefly.lyricbridge.device.PairedScreen
import org.json.JSONObject

data class ScreenLyricsUpdate(
    val active: Boolean,
    val title: String = "",
    val artist: String = "",
    val previous: String = "",
    val current: String = "",
    val next: String = "",
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val playing: Boolean = false,
)

object ScreenLyricsClient {
    fun send(network: Network, screen: PairedScreen, update: ScreenLyricsUpdate) {
        val address = screen.address ?: error("桌面屏局域网地址尚未发现")
        val payload = JSONObject().put("active", update.active)
        if (update.active) {
            payload.put("title", update.title.takeUtf8(maximumMetadataBytes))
                .put("artist", update.artist.takeUtf8(maximumMetadataBytes))
                .put("previous", update.previous.takeUtf8(maximumLyricBytes))
                .put("current", update.current.takeUtf8(maximumLyricBytes))
                .put("next", update.next.takeUtf8(maximumLyricBytes))
                .put("positionMs", update.positionMs.coerceIn(0, maximumDurationMs))
                .put("durationMs", update.durationMs.coerceIn(0, maximumDurationMs))
                .put("playing", update.playing)
        }
        val encoded = payload.toString()
        val nonce = LanPairing.newNonce()
        val proof = LanPairing.payloadSignature(
            screen.key,
            "lyrics",
            screen.deviceId,
            nonce,
            encoded,
        )
        val request = JSONObject().put("v", 1)
            .put("id", screen.deviceId)
            .put("nonce", nonce)
            .put("payload", encoded)
            .put("proof", proof)
        val reply = ScreenInfoClient.request(network, address, "lyrics", request)
        check(reply.optInt("v") == 1 && reply.optBoolean("ok")) { "歌词同步被显示屏拒绝" }
    }

    private const val maximumDurationMs = 24L * 60 * 60 * 1000
    private const val maximumMetadataBytes = 256
    private const val maximumLyricBytes = 768
}

internal fun String.takeUtf8(maximumBytes: Int): String {
    require(maximumBytes >= 0)
    if (toByteArray(Charsets.UTF_8).size <= maximumBytes) return this
    val result = StringBuilder()
    var used = 0
    var index = 0
    while (index < length) {
        val codePoint = codePointAt(index)
        val bytes = when {
            codePoint <= 0x7f -> 1
            codePoint <= 0x7ff -> 2
            codePoint <= 0xffff -> 3
            else -> 4
        }
        if (used + bytes > maximumBytes) break
        result.appendCodePoint(codePoint)
        used += bytes
        index += Character.charCount(codePoint)
    }
    return result.toString()
}
