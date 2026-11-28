package com.leefly.lyricbridge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.leefly.lyricbridge.R
import com.leefly.lyricbridge.ui.appearance.AppearanceScreen
import com.leefly.lyricbridge.ui.device.DeviceScreen
import com.leefly.lyricbridge.ui.musicscreen.MusicScreen
import com.leefly.lyricbridge.ui.musicscreen.rememberMusicScreenState

private enum class Route { Music, Device, Appearance }

@Composable
fun LyricBridgeApp() {
    var route by rememberSaveable { mutableStateOf(Route.Music) }
    var largeLyrics by rememberSaveable { mutableStateOf(false) }
    val music = rememberMusicScreenState()
    BackHandler(route != Route.Music) { route = Route.Music }

    Scaffold(
        bottomBar = {
            if (route != Route.Appearance) {
                NavigationBar {
                    NavigationBarItem(
                        selected = route == Route.Music,
                        onClick = { route = Route.Music },
                        icon = { Icon(painterResource(R.drawable.ic_music_screen), contentDescription = null) },
                        label = { Text("音乐屏") },
                    )
                    NavigationBarItem(
                        selected = route == Route.Device,
                        onClick = { route = Route.Device },
                        icon = { Icon(painterResource(R.drawable.ic_device), contentDescription = null) },
                        label = { Text("设备") },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            when (route) {
                Route.Music -> MusicScreen(music, onAppearance = { route = Route.Appearance })
                Route.Device -> DeviceScreen()
                Route.Appearance -> AppearanceScreen(
                    title = music.playback?.title,
                    lyrics = music.frame,
                    positionMs = music.positionMs,
                    durationMs = music.playback?.durationMs ?: 0,
                    large = largeLyrics,
                    onLargeChange = { largeLyrics = it },
                    onBack = { route = Route.Music },
                )
            }
        }
    }
}
