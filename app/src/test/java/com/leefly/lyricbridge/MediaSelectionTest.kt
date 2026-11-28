package com.leefly.lyricbridge

import com.leefly.lyricbridge.media.PlaybackSnapshot
import com.leefly.lyricbridge.media.selectPlayback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaSelectionTest {
    private val qq = PlaybackSnapshot("com.tencent.qqmusic", "QQ 歌曲", "", 200_000, 30_000, 1_000, 1f, true)
    private val netease = qq.copy(packageName = "com.netease.cloudmusic", title = "网易云歌曲", isPlaying = false)

    @Test
    fun automaticSelectionPrefersPlayingSession() {
        assertEquals(qq, selectPlayback(listOf(netease, qq), null))
    }

    @Test
    fun manualSelectionWaitsForChosenPlayerAndNeverShowsAnotherPlayersTrack() {
        assertNull(selectPlayback(listOf(qq), netease.packageName))
        assertEquals(netease, selectPlayback(listOf(qq, netease), netease.packageName))
        assertEquals(qq, selectPlayback(listOf(qq, netease), null))
    }
}
