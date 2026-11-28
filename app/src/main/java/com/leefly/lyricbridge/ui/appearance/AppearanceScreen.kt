package com.leefly.lyricbridge.ui.appearance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.leefly.lyricbridge.lyrics.LyricFrame
import com.leefly.lyricbridge.ui.components.ScreenPreview

@Composable
fun AppearanceScreen(
    title: String?,
    lyrics: LyricFrame?,
    positionMs: Long?,
    durationMs: Long,
    large: Boolean,
    onLargeChange: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("返回") }
            Text("屏幕外观", style = MaterialTheme.typography.headlineSmall)
        }
        Text("本地预览")
        ScreenPreview(title, lyrics, positionMs, durationMs, large,
            Modifier.align(Alignment.CenterHorizontally).sizeIn(maxWidth = 300.dp).fillMaxWidth())
        Text("颜色主题", style = MaterialTheme.typography.titleMedium)
        Text("珊瑚橙")
        Text("字号", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!large, onClick = { onLargeChange(false) }, label = { Text("标准") })
            FilterChip(large, onClick = { onLargeChange(true) }, label = { Text("大字") })
        }
        Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) { Text("应用到设备") }
        Text("添加并连接屏幕后可应用", style = MaterialTheme.typography.bodySmall)
    }
}
