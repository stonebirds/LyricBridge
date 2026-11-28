package com.leefly.lyricbridge.lyrics

data class LyricLine(val atMs: Long, val text: String)

data class LrcDocument(val lines: List<LyricLine>, val fileOffsetMs: Long)

object LrcParser {
    private val timeTag = Regex("""\[(\d{1,5}):([0-5]\d)(?:[.:](\d{1,3}))?\]""")
    private val offsetTag = Regex("""(?i)^\[offset:\s*([+-]?\d+)\s*\]$""")

    fun parse(input: String): LrcDocument {
        var offset = 0L
        val lines = buildList {
            input.lineSequence().forEach { raw ->
                val line = raw.trim().removePrefix("\uFEFF")
                val declaredOffset = offsetTag.matchEntire(line)?.groupValues?.get(1)?.toLongOrNull()
                if (declaredOffset != null) offset = declaredOffset
                val timestamps = mutableListOf<MatchResult>()
                var end = 0
                while (true) {
                    val timestamp = timeTag.matchAt(line, end) ?: break
                    timestamps.add(timestamp)
                    end = timestamp.range.last + 1
                }
                val text = line.substring(end).trim()
                for (timestamp in timestamps) {
                    val (_, minutes, seconds, fraction) = timestamp.groupValues
                    val milliseconds = minutes.toLong() * 60_000 + seconds.toLong() * 1_000 +
                        fraction.padEnd(3, '0').toLong()
                    add(LyricLine(milliseconds, text))
                }
            }
        }
        // Keep a blank timed line as part of the timeline so instrumental breaks clear the screen.
        val sorted = lines.sortedBy(LyricLine::atMs).groupBy(LyricLine::atMs).map { (time, group) ->
            LyricLine(time, group.map(LyricLine::text).distinct().filter(String::isNotEmpty).joinToString("\n"))
        }
        return LrcDocument(sorted, offset.coerceIn(-600_000L, 600_000L))
    }
}
