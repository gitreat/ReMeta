package com.mobimeta.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import java.util.prefs.Preferences

enum class UiLanguage { CHINESE, ENGLISH }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

private enum class LegacyButtonTheme(val argb: Int) {
    GRAY(0xff5f6368.toInt()),
    BLUE(0xff3367d6.toInt()),
    GREEN(0xff188038.toInt()),
    PURPLE(0xff8430ce.toInt()),
    ORANGE(0xffc26401.toInt()),
}

class AppSettings(
    private val store: AppSettingsStore = AppSettingsStore(),
) {
    var language by mutableStateOf(store.loadLanguage())
        private set
    var themeMode by mutableStateOf(store.loadThemeMode())
        private set
    var buttonArgb by mutableStateOf(store.loadButtonArgb())
        private set
    var accentArgb by mutableStateOf(store.loadAccentArgb())
        private set
    var textScale by mutableStateOf(store.loadTextScale())
        private set

    fun updateLanguage(value: UiLanguage) {
        language = value
        store.saveLanguage(value)
    }

    fun updateThemeMode(value: ThemeMode) {
        themeMode = value
        store.saveThemeMode(value)
    }

    fun updateButtonArgb(value: Int) {
        buttonArgb = value or 0xff000000.toInt()
        store.saveButtonArgb(buttonArgb)
    }

    fun updateAccentArgb(value: Int) {
        accentArgb = value or 0xff000000.toInt()
        store.saveAccentArgb(accentArgb)
    }

    fun updateTextScale(value: Float) {
        textScale = value.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
        store.saveTextScale(textScale)
    }

    companion object {
        const val MIN_TEXT_SCALE = 0.8f
        const val MAX_TEXT_SCALE = 1.5f
        const val DEFAULT_BUTTON_ARGB = 0xff5f6368.toInt()
        const val DEFAULT_ACCENT_ARGB = 0xff1967d2.toInt()
    }
}

class AppSettingsStore(
    private val preferences: Preferences = Preferences.userRoot().node("com.remeta.desktop"),
) {
    fun loadLanguage(): UiLanguage =
        enumValue(preferences.get(LANGUAGE_KEY, null), defaultLanguage())

    fun loadThemeMode(): ThemeMode =
        enumValue(preferences.get(THEME_MODE_KEY, null), ThemeMode.SYSTEM)

    fun loadButtonArgb(): Int {
        if (preferences.get(BUTTON_ARGB_KEY, null) != null) {
            return preferences.getInt(BUTTON_ARGB_KEY, AppSettings.DEFAULT_BUTTON_ARGB) or 0xff000000.toInt()
        }
        val legacy = enumValue(preferences.get(LEGACY_BUTTON_THEME_KEY, null), LegacyButtonTheme.GRAY)
        return legacy.argb.also { preferences.putInt(BUTTON_ARGB_KEY, it) }
    }

    fun loadAccentArgb(): Int =
        preferences.getInt(ACCENT_KEY, AppSettings.DEFAULT_ACCENT_ARGB) or 0xff000000.toInt()

    fun loadTextScale(): Float =
        preferences.getFloat(TEXT_SCALE_KEY, 1f).coerceIn(AppSettings.MIN_TEXT_SCALE, AppSettings.MAX_TEXT_SCALE)

    fun saveLanguage(value: UiLanguage) = preferences.put(LANGUAGE_KEY, value.name)
    fun saveThemeMode(value: ThemeMode) = preferences.put(THEME_MODE_KEY, value.name)
    fun saveButtonArgb(value: Int) = preferences.putInt(BUTTON_ARGB_KEY, value)
    fun saveAccentArgb(value: Int) = preferences.putInt(ACCENT_KEY, value)
    fun saveTextScale(value: Float) = preferences.putFloat(TEXT_SCALE_KEY, value)

    private fun defaultLanguage(): UiLanguage =
        if (Locale.getDefault().language.startsWith("zh")) UiLanguage.CHINESE else UiLanguage.ENGLISH

    private inline fun <reified T : Enum<T>> enumValue(value: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == value } ?: fallback

    companion object {
        private const val LANGUAGE_KEY = "ui.language"
        private const val THEME_MODE_KEY = "ui.themeMode"
        private const val BUTTON_ARGB_KEY = "ui.buttonArgb"
        private const val LEGACY_BUTTON_THEME_KEY = "ui.buttonTheme"
        private const val ACCENT_KEY = "ui.accentArgb"
        private const val TEXT_SCALE_KEY = "ui.textScale"
    }
}
