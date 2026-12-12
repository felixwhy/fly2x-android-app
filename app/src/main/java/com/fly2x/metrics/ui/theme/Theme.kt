package com.fly2x.metrics.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Fly2xColors.Indigo,
    onPrimary = Color.White,
    primaryContainer = Fly2xColors.Indigo,
    onPrimaryContainer = Color.White,
    secondary = Fly2xColors.Cyan,
    onSecondary = Color(0xFF06131A),
    tertiary = Fly2xColors.Violet,
    background = Fly2xColors.BgDeep,
    onBackground = Fly2xColors.TextPrimary,
    surface = Fly2xColors.BgMid,
    onSurface = Fly2xColors.TextPrimary,
    surfaceVariant = Fly2xColors.BgCard,
    onSurfaceVariant = Fly2xColors.TextSecondary,
    outline = Fly2xColors.TextMuted,
    error = Fly2xColors.Danger,
    onError = Color(0xFF1A0A0E),
)

private val LightColors = lightColorScheme(
    primary = Fly2xColors.Indigo,
    onPrimary = Color.White,
    secondary = Color(0xFF0891B2),
    onSecondary = Color.White,
    tertiary = Fly2xColors.Violet,
    background = Fly2xColors.LightBg,
    onBackground = Fly2xColors.TextOnLight,
    surface = Color.White,
    onSurface = Fly2xColors.TextOnLight,
    surfaceVariant = Color(0xFFEDEFF7),
    onSurfaceVariant = Color(0xFF4B5266),
    outline = Color(0xFFB6BCCB),
    error = Color(0xFFD6455D),
    onError = Color.White,
)

@Composable
fun Fly2xTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Fly2xTypography,
        content = content,
    )
}
