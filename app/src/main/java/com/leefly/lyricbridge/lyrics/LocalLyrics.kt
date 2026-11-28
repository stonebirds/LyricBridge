package com.leefly.lyricbridge.lyrics

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

class LocalLyrics(private val context: Context) {
    private val preferences = context.getSharedPreferences("lyric_offsets", Context.MODE_PRIVATE)

    fun load(track: String): LrcDocument? = read(fileFor(track))

    fun loadOnline(track: String): LrcDocument? = read(onlineFile(track))

    fun saveOnline(track: String, lyrics: String): LrcDocument {
        val content = lyrics.toByteArray(Charsets.UTF_8)
        val document = LrcParser.parse(lyrics)
        if (content.size <= MAX_BYTES) write(onlineFile(track), content)
        return document
    }

    private fun read(file: AtomicFile): LrcDocument? = try {
        file.openRead().use { LrcParser.parse(decode(readBounded(it))) }
    } catch (_: java.io.FileNotFoundException) {
        null
    }

    fun import(track: String, uri: Uri): LrcDocument {
        val contents = context.contentResolver.openInputStream(uri)?.use(::readBounded)
            ?: throw java.io.IOException("无法打开歌词文件")
        val parsed = LrcParser.parse(decode(contents))
        require(parsed.lines.any { it.text.isNotBlank() }) { "歌词文件没有有效的时间标签" }
        write(fileFor(track), contents)
        return parsed
    }

    private fun write(file: AtomicFile, contents: ByteArray) {
        val stream = file.startWrite()
        try {
            stream.write(contents)
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
    }

    fun offset(track: String): Long = preferences.getLong(key(track), 0)

    fun saveOffset(track: String, offset: Long) {
        preferences.edit().putLong(key(track), offset).apply()
    }

    private fun fileFor(track: String) =
        AtomicFile(File(context.filesDir, "lyrics/${key(track)}.lrc"))

    private fun onlineFile(track: String) =
        AtomicFile(File(context.cacheDir, "lyrics/${key(track)}.lrc"))

    private fun key(track: String): String = MessageDigest.getInstance("SHA-256")
        .digest(track.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    private fun readBounded(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size() + count <= MAX_BYTES) { "歌词文件超过 512 KB" }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private companion object {
        const val MAX_BYTES = 512 * 1024
    }

    private fun decode(bytes: ByteArray): String {
        val charset = when {
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16
            else -> Charsets.UTF_8
        }
        return bytes.toString(charset)
    }
}
