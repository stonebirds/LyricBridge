package com.leefly.lyricbridge.device

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File

class PairedScreenStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "paired-screen.json"))

    fun deviceId(): String? = try {
        file.openRead().bufferedReader().use { JSONObject(it.readText()).optString("id").ifBlank { null } }
    } catch (_: java.io.IOException) {
        null
    } catch (_: org.json.JSONException) {
        null
    }

    fun save(id: String, address: DeviceAddress, key: String) {
        val record = JSONObject().put("id", id).put("host", address.host).put("port", address.port).put("key", key)
        val stream = file.startWrite()
        try {
            stream.write(record.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
    }
}
