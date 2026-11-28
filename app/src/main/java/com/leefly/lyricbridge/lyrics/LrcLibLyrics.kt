package com.leefly.lyricbridge.lyrics

import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

object LrcLibLyrics {
    fun find(title: String, artist: String, durationMs: Long): String? {
        if (title.isBlank() || artist.isBlank()) return null
        val query = "track_name=${encoded(title)}&artist_name=${encoded(artist)}"
        val connection = URL("https://lrclib.net/api/search?$query").openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 4500
            connection.readTimeout = 4500
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "LyricBridge/0.1 (https://github.com/stonebirds/LyricBridge)")
            val status = connection.responseCode
            if (status != HttpsURLConnection.HTTP_OK) throw IOException("在线歌词查询失败（$status）")

            val response = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > 1_048_576) throw IOException("在线歌词响应过长")
                    output.write(buffer, 0, count)
                }
                output.toString(Charsets.UTF_8.name())
            }
            val results = JSONArray(response)
            val candidates = buildList {
                for (index in 0 until results.length()) {
                    val result = results.optJSONObject(index) ?: continue
                    if (result.optBoolean("instrumental") || result.isNull("syncedLyrics")) continue
                    add(
                        LyricCandidate(
                            title = result.optString("trackName"),
                            artist = result.optString("artistName"),
                            durationSeconds = result.optDouble("duration", 0.0),
                            timedLyrics = result.optString("syncedLyrics"),
                        ),
                    )
                }
            }
            return matchingLyrics(title, artist, durationMs, candidates)
        } finally {
            connection.disconnect()
        }
    }

    private fun encoded(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
}
