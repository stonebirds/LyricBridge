package com.leefly.lyricbridge.ui.musicscreen

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.leefly.lyricbridge.media.MediaAccess
import com.leefly.lyricbridge.ui.components.ScreenPreview

@Composable
fun MusicScreen(state: MusicScreenState, onAppearance: () -> Unit) {
    val context = LocalContext.current
    val playback = state.playback
    var showPlayers by remember { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        state.onScreenSyncChange(true)
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("音乐屏", style = MaterialTheme.typography.headlineMedium)
        Box {
            OutlinedButton(onClick = { showPlayers = true }) {
                Text(state.selectedPlayer?.let(::playerLabel) ?: "自动选择播放器")
            }
            DropdownMenu(expanded = showPlayers, onDismissRequest = { showPlayers = false }) {
                DropdownMenuItem(
                    text = { Text("自动选择播放器") },
                    onClick = {
                        state.onSelectPlayer(null)
                        showPlayers = false
                    },
                )
                for (player in state.players) {
                    DropdownMenuItem(
                        text = { Text(playerLabel(player)) },
                        onClick = {
                            state.onSelectPlayer(player)
                            showPlayers = false
                        },
                    )
                }
            }
        }
        if (playback == null) {
            val status = when (state.mediaAccess) {
                MediaAccess.Waiting -> "正在读取播放器"
                MediaAccess.NeedsPermission -> "开启通知使用权后可读取歌曲和播放进度"
                MediaAccess.Unavailable -> "暂时无法读取系统媒体会话"
                MediaAccess.Ready -> state.selectedPlayer?.let {
                    "等待 ${playerLabel(it)} 播放音乐"
                } ?: "打开播放器开始听歌"
            }
            Text(status)
            if (state.mediaAccess == MediaAccess.NeedsPermission) {
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
                    Text("开启通知使用权")
                }
            } else if (state.mediaAccess != MediaAccess.Waiting) {
                TextButton(onClick = state.onRefreshPlayer) { Text("刷新播放器") }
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

        Text("本地屏幕预览", style = MaterialTheme.typography.titleSmall)
        ScreenPreview(
            playback?.title, state.frame, state.positionMs, playback?.durationMs ?: 0,
            modifier = Modifier.align(Alignment.CenterHorizontally).sizeIn(maxWidth = 300.dp).fillMaxWidth(),
        )
        Button(
            onClick = {
                if (!state.screenSyncEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    state.onScreenSyncChange(!state.screenSyncEnabled)
                }
            },
            enabled = state.hasPairedScreen,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (state.screenSyncEnabled) "停止同步" else "同步到桌面屏")
        }
        state.screenSyncStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (!state.hasPairedScreen) {
            Text("请先在设备页扫描桌面屏二维码", style = MaterialTheme.typography.bodySmall)
        }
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
        state.lyricStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("在线歌词")
                Text("向 LRCLIB 提供歌名和歌手以查词", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = state.onlineLyricsEnabled, onCheckedChange = state.onOnlineLyricsChange)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = state.onImport, enabled = playback != null) { Text("导入 LRC") }
            if (state.canRetryLyrics) TextButton(onClick = state.onRetryLyrics) { Text("重试查词") }
        }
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
