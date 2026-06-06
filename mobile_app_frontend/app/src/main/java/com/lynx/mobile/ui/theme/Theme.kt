package com.lynx.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LynxColors = darkColorScheme(
    primary = Color(0xFF1D9BD1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1264A3),
    secondary = Color(0xFF2BAC76),
    background = Color(0xFF1A1D21),
    surface = Color(0xFF222529),
    surfaceVariant = Color(0xFF2C2D30),
    onBackground = Color(0xFFD1D2D3),
    onSurface = Color(0xFFE8E8E8),
    onSurfaceVariant = Color(0xFFABABAD),
    outline = Color(0xFF565856),
    error = Color(0xFFE01E5A),
)

val LoginLightColorScheme = lightColorScheme(
    primary = Color(0xFF1264A3),
    onPrimary = Color.White,
    background = Color(0xFFF5F2EB),
    surface = Color.White,
    onBackground = Color(0xFF1A1D21),
    onSurface = Color(0xFF1A1D21),
    onSurfaceVariant = Color(0xFF404449),
    outline = Color(0xFF6B7280),
    error = Color(0xFFE01E5A),
)

@Composable
fun LynxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LynxColors,
        content = content,
    )
}
