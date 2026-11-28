package com.leefly.lyricbridge

import com.leefly.lyricbridge.lyrics.LyricCandidate
import com.leefly.lyricbridge.lyrics.matchingLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricMatchTest {
    @Test
    fun selectsClosestMatchingRecordingWithTimedLyrics() {
        val matches = listOf(
            LyricCandidate("稻香", "周杰伦", 223.0, "plain text"),
            LyricCandidate("稻香", "周杰伦", 270.0, "[00:01]现场版"),
            LyricCandidate("稻香", "其他歌手", 223.0, "[00:01]翻唱"),
            LyricCandidate("稻香", "周杰伦", 0.0, "[00:01]时长未知"),
            LyricCandidate("稻香", "周杰伦", 224.0, "[00:01]有时间轴"),
        )
        assertEquals("[00:01]有时间轴", matchingLyrics(" 稻香 ", "周杰伦", 223_000, matches))
    }

    @Test
    fun rejectsMismatchedTrackAndPlainLyrics() {
        val matches = listOf(
            LyricCandidate("稻香（现场版）", "周杰伦", 223.0, "[00:01]现场版"),
            LyricCandidate("稻香", "周杰伦", 223.0, "没有时间戳"),
        )
        assertNull(matchingLyrics("稻香", "周杰伦", 223_000, matches))
    }
}
