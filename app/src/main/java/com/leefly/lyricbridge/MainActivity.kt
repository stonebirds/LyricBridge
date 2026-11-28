package com.leefly.lyricbridge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.leefly.lyricbridge.media.MediaSessionSource
import com.leefly.lyricbridge.sync.ScreenLyricsSyncService
import com.leefly.lyricbridge.ui.LyricBridgeApp
import com.leefly.lyricbridge.ui.theme.LyricBridgeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ScreenLyricsSyncService.isRequested(this)) ScreenLyricsSyncService.start(this)
        enableEdgeToEdge()
        setContent { LyricBridgeTheme { LyricBridgeApp() } }
    }
    override fun onResume() {
        super.onResume()
        MediaSessionSource.get(this).setForeground(true)
    }

    override fun onPause() {
        MediaSessionSource.get(this).setForeground(false)
        super.onPause()
    }
}
