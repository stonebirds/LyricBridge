package com.leefly.lyricbridge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.leefly.lyricbridge.ui.LyricBridgeApp
import com.leefly.lyricbridge.ui.theme.LyricBridgeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { LyricBridgeTheme { LyricBridgeApp() } }
    }
}
