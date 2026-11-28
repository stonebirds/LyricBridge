package com.leefly.lyricbridge.device

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.io.File

data class PairedScreen(
    val deviceId: String,
    val address: DeviceAddress?,
    val bleAddress: String?,
    val key: String,
)

class PairedScreenStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "paired-screen.json"))
    val changes = mutableChanges.asStateFlow()

    fun load(): PairedScreen? = try {
        file.openRead().bufferedReader().use { reader ->
            val record = JSONObject(reader.readText())
            val id = record.optString("id")
            val host = record.optString("host")
            val port = record.optInt("port", DeviceAddress.defaultPort)
            val key = record.optString("key")
            val address = if (host.isBlank()) null else DeviceAddress.parse("$host:$port")
            val bleAddress = record.optString("bleAddress")
                .takeIf { it.matches(bleAddressPattern) }
            if (!id.matches(Regex("[A-Za-z0-9_-]{6,48}")) ||
                !key.matches(Regex("[0-9a-f]{64}")) || (address == null && bleAddress == null)
            ) null else PairedScreen(id, address, bleAddress, key)
        }
    } catch (_: java.io.IOException) {
        null
    } catch (_: org.json.JSONException) {
        null
    }

    fun deviceId(): String? = load()?.deviceId

    fun saveWifi(id: String, address: DeviceAddress, key: String) {
        val existing = load()?.takeIf { it.deviceId == id }
        write(PairedScreen(id, address, existing?.bleAddress, key))
    }

    fun saveBle(id: String, bleAddress: String, key: String) {
        require(bleAddress.matches(bleAddressPattern)) { "Invalid BLE address" }
        val existing = load()?.takeIf { it.deviceId == id }
        write(PairedScreen(id, existing?.address, bleAddress, key))
    }

    fun updateWifiAddress(id: String, address: DeviceAddress): Boolean {
        val existing = load()?.takeIf { it.deviceId == id } ?: return false
        if (existing.address?.host == address.host && existing.address.port == address.port) return true
        write(existing.copy(address = address))
        return true
    }

    fun updateBleAddress(id: String, bleAddress: String): Boolean {
        if (!bleAddress.matches(bleAddressPattern)) return false
        val existing = load()?.takeIf { it.deviceId == id } ?: return false
        if (existing.bleAddress == bleAddress) return true
        write(existing.copy(bleAddress = bleAddress))
        return true
    }

    private fun write(screen: PairedScreen) {
        val record = JSONObject()
            .put("id", screen.deviceId)
            .put("key", screen.key)
        screen.address?.let { record.put("host", it.host).put("port", it.port) }
        screen.bleAddress?.let { record.put("bleAddress", it) }
        val stream = file.startWrite()
        try {
            stream.write(record.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
            mutableChanges.update { it + 1 }
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
    }

    private companion object {
        val mutableChanges = MutableStateFlow(0L)
        val bleAddressPattern = Regex("(?i:[0-9a-f]{2})(?::[0-9a-f]{2}){5}")
    }
}
