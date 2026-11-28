package com.leefly.lyricbridge

import com.leefly.lyricbridge.lyrics.LrcParser
import com.leefly.lyricbridge.lyrics.frameAt
import com.leefly.lyricbridge.media.PlaybackSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsTest {
    @Test
    fun sortedTimedLyricsFollowSeekAndOffset() {
        val document = LrcParser.parse(
            "\uFEFF[offset:+100]\n[00:03.2]第二句\n[00:01.50][00:05.000]第一句\n[00:04.00]",
        )
        assertEquals(listOf(1500L, 3200L, 4000L, 5000L), document.lines.map { it.atMs })
        assertEquals("第一句", document.frameAt(1400).current)
        assertEquals("第二句", document.frameAt(3000, 100).current)
        assertEquals("", document.frameAt(3900).current)
        assertEquals("第一句", document.frameAt(1400).current)
    }

    @Test
    fun timestampInLyricTextStaysVisible() {
        val line = LrcParser.parse("[00:10.00]后来到了[00:15]的时候").lines.single()
        assertEquals(10000L, line.atMs)
        assertEquals("后来到了[00:15]的时候", line.text)
    }

    @Test
    fun playbackUsesReportedPositionAndMonotonicUpdateTime() {
        val snapshot = PlaybackSnapshot("player", "song", "artist", 4000, 1000, 500, 2f, true)
        assertEquals(3000L, snapshot.positionAt(1500))
        assertEquals(4000L, snapshot.positionAt(9000))
        assertEquals(1000L, snapshot.copy(isPlaying = false).positionAt(1500))
        assertEquals(1000L, snapshot.copy(updatedAtMs = 0).positionAt(1500))
        assertNull(snapshot.copy(positionMs = null).positionAt(1500))
    }
}
