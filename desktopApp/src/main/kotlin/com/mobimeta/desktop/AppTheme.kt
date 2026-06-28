package com.mobimeta.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.ui.unit.dp

val LocalTextScale = staticCompositionLocalOf { 1f }

@Composable
fun ReMetaTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val primary = Color(settings.buttonArgb)
    val onPrimary = contrastingText(primary)
    val colors = if (dark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primary.copy(alpha = 0.32f),
            onPrimaryContainer = Color.White,
            background = Color(0xff181a1b),
            surface = Color(0xff202124),
            surfaceVariant = Color(0xff303134),
            surfaceDim = Color(0xff181a1b),
            surfaceBright = Color(0xff3c4043),
            surfaceContainerLowest = Color(0xff181a1b),
            surfaceContainerLow = Color(0xff202124),
            surfaceContainer = Color(0xff252629),
            surfaceContainerHigh = Color(0xff303134),
            surfaceContainerHighest = Color(0xff3c4043),
            outline = Color(0xff9aa0a6),
            outlineVariant = Color(0xff5f6368),
            surfaceTint = primary,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primary.copy(alpha = 0.16f),
            onPrimaryContainer = Color(0xff202124),
            background = Color.White,
            surface = Color.White,
            surfaceVariant = Color(0xfff1f3f4),
            surfaceDim = Color(0xffe3e6e8),
            surfaceBright = Color.White,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xfff8f9fa),
            surfaceContainer = Color(0xfff1f3f4),
            surfaceContainerHigh = Color(0xffe8eaed),
            surfaceContainerHighest = Color(0xffdadce0),
            outline = Color(0xff5f6368),
            outlineVariant = Color(0xffdadce0),
            surfaceTint = primary,
        )
    }
    CompositionLocalProvider(
        LocalMinimumInteractiveComponentSize provides 0.dp,
        LocalTextScale provides settings.textScale,
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = scaledTypography(settings.textScale),
            content = content,
        )
    }
}

private fun scaledTypography(scale: Float): Typography {
    val base = Typography()
    fun TextStyle.scaled() = copy(
        fontSize = fontSize.scaled(scale),
        lineHeight = fontSize.scaled(scale * 1.18f),
    )
    return base.copy(
        displayLarge = base.displayLarge.scaled(),
        displayMedium = base.displayMedium.scaled(),
        displaySmall = base.displaySmall.scaled(),
        headlineLarge = base.headlineLarge.scaled(),
        headlineMedium = base.headlineMedium.scaled(),
        headlineSmall = base.headlineSmall.scaled(),
        titleLarge = base.titleLarge.scaled(),
        titleMedium = base.titleMedium.scaled(),
        titleSmall = base.titleSmall.scaled(),
        bodyLarge = base.bodyLarge.scaled(),
        bodyMedium = base.bodyMedium.scaled(),
        bodySmall = base.bodySmall.scaled(),
        labelLarge = base.labelLarge.scaled(),
        labelMedium = base.labelMedium.scaled(),
        labelSmall = base.labelSmall.scaled(),
    )
}

private fun TextUnit.scaled(scale: Float): TextUnit =
    if (this == TextUnit.Unspecified) this else (value * scale).sp

private fun contrastingText(color: Color): Color {
    val luminance = 0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue
    return if (luminance > 0.58f) Color(0xff202124) else Color.White
}
