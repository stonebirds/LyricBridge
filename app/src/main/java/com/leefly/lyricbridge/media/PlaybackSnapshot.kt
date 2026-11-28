package com.leefly.lyricbridge.media

data class PlaybackSnapshot(
    val packageName: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val positionMs: Long?,
    val updatedAtMs: Long,
    val speed: Float,
    val isPlaying: Boolean,
    val mediaId: String = "",
) {
    val trackKey: String
        get() = listOf(packageName, mediaId, title, artist).joinToString(separator = "") { "${it.length}:${it}" }

    fun positionAt(nowMs: Long): Long? {
        val reported = positionMs ?: return null
        val elapsed = if (isPlaying && updatedAtMs > 0 && speed.isFinite()) {
            (nowMs - updatedAtMs).coerceAtLeast(0) * speed.toDouble()
        } else {
            0.0
        }
        val position = (reported + elapsed).toLong().coerceAtLeast(0)
        return if (durationMs > 0) position.coerceAtMost(durationMs) else position
    }
}
