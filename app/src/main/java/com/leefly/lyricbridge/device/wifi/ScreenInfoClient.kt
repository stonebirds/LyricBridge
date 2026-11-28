package com.leefly.lyricbridge.device.wifi

import android.net.Network
import com.leefly.lyricbridge.device.DeviceAddress
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL

data class ScreenInfo(val id: String, val name: String)

object ScreenInfoClient {
    fun query(network: Network, address: DeviceAddress): ScreenInfo {
        val info = request(network, address, "info")
        check(info.optInt("v") == 1) { "设备协议版本不匹配" }
        val id = info.optString("id")
        check(id.matches(Regex("[A-Za-z0-9_-]{6,48}"))) { "设备标识无效" }
        return ScreenInfo(id, info.optString("name").take(48).ifBlank { "LyricBridge 屏幕" })
    }

    internal fun request(network: Network, address: DeviceAddress, endpoint: String, body: JSONObject? = null): JSONObject {
        val url = URL("http", address.host, address.port, "/lyricbridge/v1/$endpoint")
        val connection = network.openConnection(url, Proxy.NO_PROXY) as HttpURLConnection
        try {
            connection.connectTimeout = 3000
            connection.readTimeout = 3000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                val encoded = body.toString().toByteArray(Charsets.UTF_8)
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(encoded.size)
                connection.outputStream.use { it.write(encoded) }
            }
            check(connection.responseCode == HttpURLConnection.HTTP_OK) { "设备拒绝请求或配对码已过期" }
            val bytes = connection.inputStream.use { input ->
                val response = ByteArrayOutputStream()
                val buffer = ByteArray(512)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    check(response.size() + count <= 4096) { "设备响应过长" }
                    response.write(buffer, 0, count)
                }
                response.toByteArray()
            }
            return JSONObject(bytes.toString(Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }
}
