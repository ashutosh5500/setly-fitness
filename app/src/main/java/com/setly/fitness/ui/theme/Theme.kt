package com.setly.fitness.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ReferenceAccent = Color(0xFFCBB8FF)

private val DarkColors = darkColorScheme(
    primary = ReferenceAccent,
    onPrimary = Color(0xFF2C194F),
    primaryContainer = Color(0xFF44336A),
    onPrimaryContainer = Color(0xFFEADDFF),
    surfaceContainer = Color(0xFF231E30),
    surfaceContainerHigh = Color(0xFF2C263B),
    secondary = Color(0xFF8971C5),
    background = Color(0xFF171421),
    surface = Color(0xFF171421),
    onBackground = Color(0xFFEEEEEE),
    onSurface = Color(0xFFEEEEEE)
)
private val LightColors = lightColorScheme(
    primary = Color(0xFF63479B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEADDFF),
    onPrimaryContainer = Color(0xFF281548),
    surfaceContainer = Color(0xFFF0E9F8),
    surfaceContainerHigh = Color(0xFFECE3F6),
    secondary = Color(0xFF8971C5),
    background = Color(0xFFFAF7FF),
    surface = Color(0xFFFAF7FF),
    onBackground = Color(0xFF333333),
    onSurface = Color(0xFF333333)
)

@Composable
fun SetlyTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography, content = content)
}
