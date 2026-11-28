package com.leefly.lyricbridge.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leefly.lyricbridge.lyrics.LyricFrame

private val ScreenBackground = Color(0xFF19242A)
private val ScreenText = Color(0xFFF3F7F8)
private val ScreenMuted = Color(0xFFADBCC1)
private val ScreenAccent = Color(0xFFFF9A80)

@Composable
fun ScreenPreview(
    title: String?,
    lyrics: LyricFrame?,
    positionMs: Long?,
    durationMs: Long,
    large: Boolean = false,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier.aspectRatio(1f)
            .background(Color(0xFF2D3940), RoundedCornerShape(18.dp))
            .padding(6.dp)
            .background(ScreenBackground, RoundedCornerShape(12.dp))
            .padding(16.dp),
    ) {
        val fontSize = ((maxWidth.value + 32f) / 240f * if (large) 29f else 25f).sp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Text(title ?: "等待歌曲", color = ScreenText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(lyrics?.previous.orEmpty().ifBlank { " " }, color = ScreenMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    lyrics?.current.orEmpty().ifBlank { if (lyrics == null) "暂无歌词" else " " },
                    color = ScreenText,
                    fontSize = fontSize,
                    lineHeight = fontSize * 1.15f,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(Modifier.width(28.dp).height(3.dp).background(ScreenAccent, RoundedCornerShape(2.dp)))
                Text(lyrics?.next.orEmpty().ifBlank { " " }, color = ScreenMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val progress = if (durationMs > 0 && positionMs != null) {
                    (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                } else 0f
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = ScreenAccent,
                    trackColor = Color(0xFF3D4B51),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(positionMs?.let(::durationLabel) ?: "–:––", color = ScreenMuted, fontSize = 12.sp)
                    Text(durationMs.takeIf { it > 0 }?.let(::durationLabel) ?: "–:––", color = ScreenMuted, fontSize = 12.sp)
                }
            }
        }
    }
}

private fun durationLabel(ms: Long): String {
    val seconds = ms / 1_000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
