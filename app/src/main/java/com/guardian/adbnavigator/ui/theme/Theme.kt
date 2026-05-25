package com.guardian.adbnavigator.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = NeonPrimary,
    secondary = TacticalHeader,
    tertiary = AlertWarning,
    background = ObsidianBase,
    surface = TacticalSurface,
    surfaceVariant = TacticalHeader,
    onPrimary = Color.Black,
    onSecondary = TextPrimary,
    onTertiary = Color.Black,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextDataLabel,
    outline = TextDimmed,
    outlineVariant = TacticalHeader,
    error = AlertCritical
)

private val LightColorScheme = lightColorScheme(
    primary = NeonPrimary,
    secondary = TacticalHeader,
    tertiary = AlertWarning,
    background = Color(0xFFF9F9F9),
    surface = Color.White,
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onTertiary = Color.White,
    onBackground = Color.Black,
    onSurface = Color.Black
)

@Composable
fun AdbNavigatorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FluidTypography,
        shapes = CommandDeckShapes,
        content = content
    )
}
