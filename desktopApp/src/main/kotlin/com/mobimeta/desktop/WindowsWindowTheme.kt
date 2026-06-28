package com.mobimeta.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.awt.ComposeWindow
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.win32.StdCallLibrary
import java.awt.EventQueue

@Composable
fun ApplyWindowTheme(window: ComposeWindow, settings: AppSettings) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    LaunchedEffect(window, dark) {
        WindowsWindowTheme.apply(window, dark)
    }
}

internal object WindowsWindowTheme {
    private const val USE_IMMERSIVE_DARK_MODE_BEFORE_20H1 = 19
    private const val USE_IMMERSIVE_DARK_MODE = 20
    private const val BORDER_COLOR = 34
    private const val CAPTION_COLOR = 35
    private const val TEXT_COLOR = 36
    private const val COLOR_DEFAULT = -1

    fun apply(window: ComposeWindow, dark: Boolean) {
        if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) return
        EventQueue.invokeLater {
            runCatching {
                val handle = HWND(Native.getWindowPointer(window))
                val enabled = if (dark) 1 else 0
                if (!setInt(handle, USE_IMMERSIVE_DARK_MODE, enabled)) {
                    setInt(handle, USE_IMMERSIVE_DARK_MODE_BEFORE_20H1, enabled)
                }
                setInt(handle, BORDER_COLOR, if (dark) colorRef(0x181a1b) else COLOR_DEFAULT)
                setInt(handle, CAPTION_COLOR, if (dark) colorRef(0x181a1b) else COLOR_DEFAULT)
                setInt(handle, TEXT_COLOR, if (dark) colorRef(0xffffff) else COLOR_DEFAULT)
            }.onFailure { debugLog("Could not apply Windows title bar theme: ${it.message}") }
        }
    }

    private fun setInt(window: HWND, attribute: Int, value: Int): Boolean {
        val memory = Memory(Int.SIZE_BYTES.toLong()).apply { setInt(0, value) }
        return DwmApi.INSTANCE.DwmSetWindowAttribute(window, attribute, memory, Int.SIZE_BYTES) == 0
    }

    private fun colorRef(rgb: Int): Int {
        val red = rgb shr 16 and 0xff
        val green = rgb shr 8 and 0xff
        val blue = rgb and 0xff
        return red or (green shl 8) or (blue shl 16)
    }

    private interface DwmApi : StdCallLibrary {
        fun DwmSetWindowAttribute(window: HWND, attribute: Int, value: Pointer, valueSize: Int): Int

        companion object {
            val INSTANCE: DwmApi = Native.load("dwmapi", DwmApi::class.java)
        }
    }
}
