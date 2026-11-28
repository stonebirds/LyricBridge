package com.leefly.lyricbridge.lyrics

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

internal data class LyricCandidate(
    val title: String,
    val artist: String,
    val durationSeconds: Double,
    val timedLyrics: String,
)

internal fun matchingLyrics(
    title: String,
    artist: String,
    durationMs: Long,
    candidates: List<LyricCandidate>,
): String? {
    val name = title.normalized()
    val performer = artist.normalized()
    if (name.isBlank() || performer.isBlank()) return null
    val durationSeconds = durationMs / 1_000.0
    fun LyricCandidate.distance() = if (durationSeconds > 0 && this.durationSeconds > 0) {
        abs(durationSeconds - this.durationSeconds)
    } else {
        0.0
    }

    return candidates.asSequence()
        .filter { it.title.normalized() == name && it.artist.normalized() == performer }
        .filter { it.timedLyrics.isNotBlank() && it.distance() <= 5.0 }
        .sortedWith(compareBy<LyricCandidate> { it.durationSeconds <= 0 }.thenBy { it.distance() })
        .map(LyricCandidate::timedLyrics)
        .firstOrNull { lyrics -> LrcParser.parse(lyrics).lines.any { it.text.isNotBlank() } }
}

private fun String.normalized() = Normalizer.normalize(this, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT)
    .replace(Regex("[\\p{Z}\\s]+"), "")
