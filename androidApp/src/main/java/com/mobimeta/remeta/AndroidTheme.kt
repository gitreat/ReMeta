package com.mobimeta.remeta

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import android.view.Window
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

val LocalTextScale = staticCompositionLocalOf { 1f }

@Composable
fun ReMetaAndroidTheme(settings: AndroidAppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val primary = visibleColorForMode(settings.buttonArgb, dark)
    val onPrimary = contrastingText(primary)
    val colors = if (dark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primary.copy(alpha = 0.32f),
            onPrimaryContainer = Color(0xfff1f3f4),
            background = Color(0xff181a1b),
            onBackground = Color(0xffe8eaed),
            surface = Color(0xff202124),
            onSurface = Color(0xffe8eaed),
            surfaceVariant = Color(0xff303134),
            onSurfaceVariant = Color(0xffbdc1c6),
            surfaceDim = Color(0xff181a1b),
            surfaceBright = Color(0xff3a3b3e),
            surfaceContainerLowest = Color(0xff141516),
            surfaceContainerLow = Color(0xff1d1e20),
            surfaceContainer = Color(0xff252629),
            surfaceContainerHigh = Color(0xff2b2c2f),
            surfaceContainerHighest = Color(0xff343538),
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
            onBackground = Color(0xff202124),
            surface = Color.White,
            onSurface = Color(0xff202124),
            surfaceVariant = Color(0xfff1f3f4),
            onSurfaceVariant = Color(0xff5f6368),
            surfaceDim = Color(0xffdadce0),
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
    val activity = LocalContext.current.findActivity()
    SideEffect {
        activity?.window?.applySystemBarTheme(dark, colors.background)
    }
    CompositionLocalProvider(LocalTextScale provides settings.textScale) {
        MaterialTheme(colorScheme = colors, typography = scaledTypography(settings.textScale)) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
                content = content,
            )
        }
    }
}

enum class SettingsDialog { TEXT_SIZE, THEME_COLOR, ACCENT_COLOR }

@Composable
fun AndroidSettingsDialogs(
    strings: AndroidStrings,
    settings: AndroidAppSettings,
    dialog: SettingsDialog?,
    dismiss: () -> Unit,
) {
    when (dialog) {
        SettingsDialog.TEXT_SIZE -> TextSizeDialog(strings, settings, dismiss)
        SettingsDialog.THEME_COLOR -> ColorPickerDialog(
            strings, strings["themeColorTitle"], settings.buttonArgb, AndroidAppSettings.DEFAULT_BUTTON_ARGB,
            settings::updateButtonArgb, dismiss,
        )
        SettingsDialog.ACCENT_COLOR -> ColorPickerDialog(
            strings, strings["accentColorTitle"], settings.accentArgb, AndroidAppSettings.DEFAULT_ACCENT_ARGB,
            settings::updateAccentArgb, dismiss,
        )
        null -> Unit
    }
}

@Composable
private fun TextSizeDialog(strings: AndroidStrings, settings: AndroidAppSettings, dismiss: () -> Unit) {
    val initial = remember { settings.textScale }
    AlertDialog(
        onDismissRequest = {
            settings.updateTextScale(initial)
            dismiss()
        },
        title = { Text(strings["textSizeTitle"]) },
        text = {
            Column {
                Text("${(settings.textScale * 100).roundToInt()}%")
                Slider(
                    value = settings.textScale,
                    onValueChange = settings::updateTextScale,
                    valueRange = AndroidAppSettings.MIN_TEXT_SCALE..AndroidAppSettings.MAX_TEXT_SCALE,
                    steps = 69,
                )
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(strings["ok"]) } },
        dismissButton = {
            Row {
                TextButton(onClick = { settings.updateTextScale(1f) }) { Text(strings["reset"]) }
                TextButton(onClick = {
                    settings.updateTextScale(initial)
                    dismiss()
                }) { Text(strings["cancel"]) }
            }
        },
    )
}

@Composable
private fun ColorPickerDialog(
    strings: AndroidStrings,
    title: String,
    initialArgb: Int,
    defaultArgb: Int,
    onApply: (Int) -> Unit,
    dismiss: () -> Unit,
) {
    val initial = remember(initialArgb) { argbToHsv(initialArgb) }
    var hue by remember { mutableStateOf(initial[0]) }
    var saturation by remember { mutableStateOf(initial[1]) }
    var brightness by remember { mutableStateOf(initial[2]) }
    val selected = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(38.dp).background(Color(selected), MaterialTheme.shapes.small))
                ColorSlider(strings["hue"], hue, 0f..360f) { hue = it }
                ColorSlider(strings["saturation"], saturation, 0f..1f) { saturation = it }
                ColorSlider(strings["brightness"], brightness, 0f..1f) { brightness = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onApply(selected)
                dismiss()
            }) { Text(strings["ok"]) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    val reset = argbToHsv(defaultArgb)
                    hue = reset[0]
                    saturation = reset[1]
                    brightness = reset[2]
                }) { Text(strings["reset"]) }
                TextButton(onClick = dismiss) { Text(strings["cancel"]) }
            }
        },
    )
}

@Composable
private fun ColorSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onValue: (Float) -> Unit) {
    Column(Modifier.padding(top = 2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Slider(value = value, onValueChange = onValue, valueRange = range)
    }
}

private fun argbToHsv(argb: Int): FloatArray = FloatArray(3).also { android.graphics.Color.colorToHSV(argb, it) }

private fun scaledTypography(scale: Float): Typography {
    val base = Typography()
    fun TextStyle.scaled() = copy(fontSize = fontSize.scaled(scale), lineHeight = fontSize.scaled(scale * 1.18f))
    return base.copy(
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

internal fun visibleColorForMode(argb: Int, dark: Boolean): Color {
    var color = Color(argb)
    val background = if (dark) Color(0xff343538) else Color.White
    val target = if (dark) Color.White else Color.Black
    while (contrastRatio(color, background) < 4.5f) {
        color = lerp(color, target, 0.12f)
    }
    return color
}

internal fun contrastRatio(first: Color, second: Color): Float {
    val lighter = maxOf(first.luminance(), second.luminance())
    val darker = minOf(first.luminance(), second.luminance())
    return (lighter + 0.05f) / (darker + 0.05f)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Suppress("DEPRECATION")
private fun Window.applySystemBarTheme(dark: Boolean, background: Color) {
    val backgroundArgb = background.toArgb()
    statusBarColor = backgroundArgb
    navigationBarColor = if (!dark && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        Color(0xff202124).toArgb()
    } else {
        backgroundArgb
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        navigationBarDividerColor = backgroundArgb
    }

    val lightStatusFlag = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
    val lightNavigationFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    } else {
        0
    }
    val cleared = decorView.systemUiVisibility and (lightStatusFlag or lightNavigationFlag).inv()
    decorView.systemUiVisibility = if (dark) {
        cleared
    } else {
        cleared or lightStatusFlag or lightNavigationFlag
    }
}
