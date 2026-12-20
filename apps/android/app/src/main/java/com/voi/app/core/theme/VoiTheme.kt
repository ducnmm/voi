package com.voi.app.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class AppThemeMode(val wireValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromWire(value: String?): AppThemeMode =
            entries.firstOrNull { it.wireValue == value } ?: SYSTEM
    }
}

@Immutable
data class VoiPalette(
    val background: Color,
    val surface: Color,
    val fill: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val court: Color,
    val accent: Color,
    val destructive: Color,
    val success: Color,
    val isDark: Boolean
)

val LightVoiPalette = VoiPalette(
    background = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    fill = Color(0x1F767680), // rgba(118,118,128,0.12)
    ink = Color(0xFF000000),
    muted = Color(0x993C3C43), // rgba(60,60,67,0.60)
    line = Color(0x2E3C3C43), // ~0.18 separator
    court = Color(0xFF007AFF),
    accent = Color(0xFFFF9500),
    destructive = Color(0xFFFF3B30),
    success = Color(0xFF34C759),
    isDark = false
)

val DarkVoiPalette = VoiPalette(
    background = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    fill = Color(0x3D767680), // rgba(118,118,128,0.24)
    ink = Color(0xFFFFFFFF),
    muted = Color(0x99EBEBF5), // rgba(235,235,245,0.60)
    line = Color(0x8C545458), // ~0.55 separator
    court = Color(0xFF0A84FF),
    accent = Color(0xFFFF9F0A),
    destructive = Color(0xFFFF453A),
    success = Color(0xFF30D158),
    isDark = true
)

object VoiSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
}

object VoiRadius {
    val compact = 10.dp
    val control = 12.dp
    val message = 18.dp
    val card = 20.dp
    val prominent = 20.dp
}

val LocalVoiColors = staticCompositionLocalOf { LightVoiPalette }

private val VoiTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold),
    headlineLarge = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold)
)

@Composable
fun VoiTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val palette = if (useDark) DarkVoiPalette else LightVoiPalette
    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.court,
            onPrimary = Color.White,
            secondary = palette.accent,
            onSecondary = Color.Black,
            background = palette.background,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.fill,
            onSurfaceVariant = palette.muted,
            outline = palette.line,
            error = palette.destructive,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = palette.court,
            onPrimary = Color.White,
            secondary = palette.accent,
            onSecondary = Color.White,
            background = palette.background,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.fill,
            onSurfaceVariant = palette.muted,
            outline = palette.line,
            error = palette.destructive,
            onError = Color.White
        )
    }

    CompositionLocalProvider(LocalVoiColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VoiTypography,
            content = content
        )
    }
}
