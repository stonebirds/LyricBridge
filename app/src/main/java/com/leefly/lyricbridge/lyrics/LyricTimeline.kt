package com.leefly.lyricbridge.lyrics

data class LyricFrame(val previous: String, val current: String, val next: String)

fun LrcDocument.frameAt(positionMs: Long, offsetMs: Long = 0): LyricFrame {
    val target = positionMs + fileOffsetMs + offsetMs
    val found = lines.binarySearchBy(target, selector = LyricLine::atMs)
    val index = if (found >= 0) found else -found - 2
    return LyricFrame(
        previous = lines.getOrNull(index - 1)?.text.orEmpty(),
        current = lines.getOrNull(index)?.text.orEmpty(),
        next = lines.getOrNull(index + 1)?.text.orEmpty(),
    )
}
