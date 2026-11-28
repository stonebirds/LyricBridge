package com.leefly.lyricbridge.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CoralTheme = lightColorScheme(
    primary = Color(0xFFAE3C28),
    onPrimary = Color(0xFFFFF7F4),
    primaryContainer = Color(0xFFFAE6DF),
    onPrimaryContainer = Color(0xFF8C2818),
    secondaryContainer = Color(0xFFE2EBEE),
    background = Color(0xFFF8FAFB),
    surface = Color(0xFFF8FAFB),
    surfaceVariant = Color(0xFFEDF2F4),
    onSurface = Color(0xFF20272D),
    onSurfaceVariant = Color(0xFF536068),
    outlineVariant = Color(0xFFD5DEE2),
)

@Composable
fun LyricBridgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = CoralTheme, typography = Typography, content = content)
}
