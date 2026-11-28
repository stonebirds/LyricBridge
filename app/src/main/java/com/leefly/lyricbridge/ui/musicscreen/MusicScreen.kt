package com.leefly.lyricbridge.ui.musicscreen

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.leefly.lyricbridge.media.MediaNotificationListener
import com.leefly.lyricbridge.ui.components.ScreenPreview

@Composable
fun MusicScreen(state: MusicScreenState, onAppearance: () -> Unit) {
    val context = LocalContext.current
    var authorized by remember(context) {
        mutableStateOf(context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context))
    }
    DisposableEffect(context) {
        val lifecycle = (context as? LifecycleOwner)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                authorized = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    val playback = state.playback
    var showPlayers by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("音乐屏", style = MaterialTheme.typography.headlineMedium)
        if (playback == null) {
            Text(if (authorized) "打开播放器开始听歌" else "开启通知使用权后可读取歌曲和播放进度")
            if (!authorized) {
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
                    Text("开启通知使用权")
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(playback.title, style = MaterialTheme.typography.headlineSmall)
                val playbackStatus = when {
                    playback.isPlaying -> "播放中"
                    state.positionMs != null -> "已暂停"
                    else -> "等待进度"
                }
                Text(
                    listOf(playback.artist, playerLabel(playback.packageName), playbackStatus)
                        .filter(String::isNotBlank).joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (state.players.isNotEmpty()) {
            Box {
                OutlinedButton(onClick = { showPlayers = true }) {
                    Text(state.selectedPlayer?.let(::playerLabel) ?: "自动选择播放器")
                }
                DropdownMenu(expanded = showPlayers, onDismissRequest = { showPlayers = false }) {
                    DropdownMenuItem(
                        text = { Text("自动选择") },
                        onClick = {
                            MediaNotificationListener.selectPlayer(null)
                            showPlayers = false
                        },
                    )
                    for (player in state.players) {
                        DropdownMenuItem(
                            text = { Text(playerLabel(player)) },
                            onClick = {
                                MediaNotificationListener.selectPlayer(player)
                                showPlayers = false
                            },
                        )
                    }
                }
            }
        }

        Text("本地屏幕预览", style = MaterialTheme.typography.titleSmall)
        ScreenPreview(
            playback?.title, state.frame, state.positionMs, playback?.durationMs ?: 0,
            modifier = Modifier.align(Alignment.CenterHorizontally).sizeIn(maxWidth = 300.dp).fillMaxWidth(),
        )
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("屏幕外观", style = MaterialTheme.typography.titleMedium)
                Text("珊瑚橙 · 字号预览", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onAppearance) { Text("打开") }
        }
        HorizontalDivider()
        Text("歌词工具", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = state.onImport, enabled = playback != null) { Text("导入 LRC") }
        if (state.lyricLoaded) {
            Text("歌词偏移 ${state.offsetMs} ms")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { state.onOffset(-100) }) { Text("−100 ms") }
                OutlinedButton(onClick = { state.onOffset(100) }) { Text("+100 ms") }
            }
        }
        state.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun playerLabel(packageName: String) = when (packageName) {
    "com.tencent.qqmusic" -> "QQ 音乐"
    "com.netease.cloudmusic" -> "网易云音乐"
    else -> packageName
}
