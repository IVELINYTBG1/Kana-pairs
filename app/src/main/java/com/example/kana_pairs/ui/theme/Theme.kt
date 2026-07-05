package com.example.kana_pairs.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkScheme = darkColorScheme(
    primary = Duo.Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF15380A),
    onPrimaryContainer = Color(0xFFA8E980),
    secondary = Duo.Blue,
    onSecondary = Color.White,
    tertiary = Duo.Purple,
    error = Duo.Red,
    onError = Color.White,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
)

private val LightScheme = lightColorScheme(
    primary = Duo.Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8F5C0),
    onPrimaryContainer = Color(0xFF1D3A08),
    secondary = Duo.Blue,
    onSecondary = Color.White,
    tertiary = Duo.Purple,
    error = Duo.Red,
    onError = Color.White,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
)

@Composable
fun KanaTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = KanaTypography,
        content = content,
    )
}
