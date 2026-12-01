package com.cleanspace.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Same look as PaisaTrack and PhoneGuard, with a teal accent. */
private val LightColors = lightColorScheme(
    primary = Color(0xFF0D9488),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5F3EF),
    onPrimaryContainer = Color(0xFF053B36),
    secondaryContainer = Color(0xFFD5F3EF),
    onSecondaryContainer = Color(0xFF053B36),
    background = Color(0xFFF5F8F8),
    onBackground = Color(0xFF13201F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF13201F),
    surfaceVariant = Color(0xFFEBF1F0),
    onSurfaceVariant = Color(0xFF5B6B69),
    surfaceContainer = Color(0xFFFFFFFF),
    outline = Color(0xFFC6D2D0),
    outlineVariant = Color(0xFFE0E7E6),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2B),
    primaryContainer = Color(0xFF134E48),
    onPrimaryContainer = Color(0xFFCCF5EE),
    secondaryContainer = Color(0xFF134E48),
    onSecondaryContainer = Color(0xFFCCF5EE),
    background = Color(0xFF0D1514),
    onBackground = Color(0xFFE5EEEC),
    surface = Color(0xFF16201F),
    onSurface = Color(0xFFE5EEEC),
    surfaceVariant = Color(0xFF1E2A29),
    onSurfaceVariant = Color(0xFF98A9A6),
    surfaceContainer = Color(0xFF16201F),
    outline = Color(0xFF3A4847),
    outlineVariant = Color(0xFF283533),
)

data class ExtraColors(
    val danger: Color,
    val ok: Color,
    val warn: Color,
    val warnBg: Color,
    val parts: List<Color>,
)

private val LightExtra = ExtraColors(
    danger = Color(0xFFC2413A), ok = Color(0xFF1E8A4C), warn = Color(0xFFB26B00), warnBg = Color(0xFFFFF1D6),
    parts = listOf(
        Color(0xFF0EA5E9), Color(0xFF8B5CF6), Color(0xFF22C55E), Color(0xFFF59E0B), Color(0xFFEF6B5B), Color(0xFFB8C4C2),
    ),
)
private val DarkExtra = ExtraColors(
    danger = Color(0xFFF0766E), ok = Color(0xFF52C784), warn = Color(0xFFF2B84B), warnBg = Color(0xFF3A2C10),
    parts = listOf(
        Color(0xFF38BDF8), Color(0xFFA78BFA), Color(0xFF4ADE80), Color(0xFFFBBF24), Color(0xFFF2877A), Color(0xFF4B5A58),
    ),
)

val LocalExtra = staticCompositionLocalOf { LightExtra }

@Composable
fun CleanTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors) {
        CompositionLocalProvider(LocalExtra provides if (dark) DarkExtra else LightExtra, content = content)
    }
}
