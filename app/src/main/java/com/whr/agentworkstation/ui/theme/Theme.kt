package com.whr.agentworkstation.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    background = Color(0xFFF7F7F8),
    onBackground = Color(0xFF1A1A1A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFFF1F2F4),
    onSurfaceVariant = Color(0xFF6B7280),
    outline = Color(0xFFE3E5E8),
    outlineVariant = Color(0xFFEEF0F2),
    error = Color(0xFFDC2626)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6EA0FF),
    onPrimary = Color(0xFF0B1B3A),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    background = Color(0xFF111214),
    onBackground = Color(0xFFE8EAED),
    surface = Color(0xFF1B1C1F),
    onSurface = Color(0xFFE8EAED),
    surfaceVariant = Color(0xFF25272B),
    onSurfaceVariant = Color(0xFF9AA0A6),
    outline = Color(0xFF34373C),
    outlineVariant = Color(0xFF2A2C30),
    error = Color(0xFFF87171)
)

@Composable
fun AppTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content
    )
}
