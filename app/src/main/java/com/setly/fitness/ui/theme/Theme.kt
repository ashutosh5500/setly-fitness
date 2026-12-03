package com.setly.fitness.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ReferenceAccent = Color(0xFFCBB8FF)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFD4FA65),
    onPrimary = Color(0xFF192100),
    primaryContainer = Color(0xFF374320),
    onPrimaryContainer = Color(0xFFE2F8AE),
    surfaceContainer = Color(0xFF202629),
    surfaceContainerHigh = Color(0xFF293034),
    secondary = Color(0xFFBEC9AA),
    onSecondary = Color(0xFF252D1F),
    secondaryContainer = Color(0xFF303536),
    onSecondaryContainer = Color(0xFFF1F3EE),
    onSurfaceVariant = Color(0xFFCFD5CF),
    outline = Color(0xFF89938B),
    outlineVariant = Color(0xFF46504B),
    background = Color(0xFF111416),
    surface = Color(0xFF111416),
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
