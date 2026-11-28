package com.leefly.lyricbridge.device.wifi

import android.net.Network
import com.leefly.lyricbridge.device.DeviceAddress
import com.leefly.lyricbridge.device.PairingCode
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object LanPairing {
    fun newNonce() = ByteArray(16).also { SecureRandom().nextBytes(it) }.hex()

    fun pair(network: Network, address: DeviceAddress, code: PairingCode, nonce: String): String {
        val proof = signature(code.token, "client", code.deviceId, nonce)
        val payload = JSONObject().put("v", 1).put("id", code.deviceId)
            .put("nonce", nonce).put("proof", proof)
        val reply = ScreenInfoClient.request(network, address, "pair", payload)
        val expected = signature(code.token, "screen", code.deviceId, nonce)
        val returned = reply.optString("proof")
        check(reply.optInt("v") == 1 && reply.optString("id") == code.deviceId &&
            MessageDigest.isEqual(returned.toByteArray(Charsets.US_ASCII), expected.toByteArray(Charsets.US_ASCII))) {
            "设备身份验证失败"
        }
        return signature(code.token, "key", code.deviceId, nonce)
    }

    internal fun signature(token: String, purpose: String, deviceId: String, nonce: String): String =
        signature(token, "lyricbridge/1:$purpose:$deviceId:$nonce")

    internal fun payloadSignature(
        token: String,
        purpose: String,
        deviceId: String,
        nonce: String,
        payload: String,
    ): String = signature(token, "lyricbridge/1:$purpose:$deviceId:$nonce:$payload")

    private fun signature(token: String, message: String): String =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(token.toByteArray(Charsets.US_ASCII), "HmacSHA256"))
            doFinal(message.toByteArray(Charsets.UTF_8)).hex()
        }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
}
