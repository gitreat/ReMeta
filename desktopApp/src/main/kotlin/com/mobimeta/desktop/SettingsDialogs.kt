package com.mobimeta.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.awt.Color as AwtColor
import kotlin.math.roundToInt

class WindowSettingsState {
    var showTextSizeDialog by mutableStateOf(false)
    var showThemeColorDialog by mutableStateOf(false)
    var showAccentColorDialog by mutableStateOf(false)
}

@Composable
fun SettingsDialogs(strings: Strings, settings: AppSettings, state: WindowSettingsState) {
    if (state.showTextSizeDialog) TextSizeDialog(strings, settings) { state.showTextSizeDialog = false }
    if (state.showThemeColorDialog) {
        ColorPickerDialog(
            strings = strings,
            title = strings["themeColorTitle"],
            initialArgb = settings.buttonArgb,
            defaultArgb = AppSettings.DEFAULT_BUTTON_ARGB,
            onApply = settings::updateButtonArgb,
            dismiss = { state.showThemeColorDialog = false },
        )
    }
    if (state.showAccentColorDialog) {
        ColorPickerDialog(
            strings = strings,
            title = strings["accentColorTitle"],
            initialArgb = settings.accentArgb,
            defaultArgb = AppSettings.DEFAULT_ACCENT_ARGB,
            onApply = settings::updateAccentArgb,
            dismiss = { state.showAccentColorDialog = false },
        )
    }
}

@Composable
private fun TextSizeDialog(strings: Strings, settings: AppSettings, dismiss: () -> Unit) {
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
                    valueRange = AppSettings.MIN_TEXT_SCALE..AppSettings.MAX_TEXT_SCALE,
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
    strings: Strings,
    title: String,
    initialArgb: Int,
    defaultArgb: Int,
    onApply: (Int) -> Unit,
    dismiss: () -> Unit,
) {
    val initialHsv = remember(initialArgb) { argbToHsv(initialArgb) }
    var hue by remember { mutableStateOf(initialHsv[0]) }
    var saturation by remember { mutableStateOf(initialHsv[1]) }
    var brightness by remember { mutableStateOf(initialHsv[2]) }
    val selected = hsvToArgb(hue, saturation, brightness)

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(38.dp)
                        .background(Color(selected), MaterialTheme.shapes.small),
                )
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

internal fun isAsinType(type: Int): Boolean = type == 113 || type == 504

private fun argbToHsv(argb: Int): FloatArray {
    val red = argb shr 16 and 0xff
    val green = argb shr 8 and 0xff
    val blue = argb and 0xff
    return AwtColor.RGBtoHSB(red, green, blue, null).also { it[0] *= 360f }
}

private fun hsvToArgb(hue: Float, saturation: Float, brightness: Float): Int =
    AwtColor.HSBtoRGB(hue / 360f, saturation, brightness)
