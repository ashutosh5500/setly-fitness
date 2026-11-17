package com.setly.fitness.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ReferenceAccent = Color(0xFF33B5E5)

private val DarkColors = darkColorScheme(
    primary = ReferenceAccent,
    secondary = Color(0xFF149E88),
    background = Color(0xFF222222),
    surface = Color(0xFF222222),
    onBackground = Color(0xFFEEEEEE),
    onSurface = Color(0xFFEEEEEE)
)
private val LightColors = lightColorScheme(
    primary = Color(0xFF159AC4),
    secondary = Color(0xFF149E88),
    background = Color(0xFFF5F5F5),
    surface = Color(0xFFF5F5F5),
    onBackground = Color(0xFF333333),
    onSurface = Color(0xFF333333)
)

@Composable
fun SetlyTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography, content = content)
}
