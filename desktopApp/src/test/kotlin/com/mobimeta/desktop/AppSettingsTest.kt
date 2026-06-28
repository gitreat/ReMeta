package com.mobimeta.desktop

import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppSettingsTest {
    @Test
    fun settingsPersistAndTextScaleIsClamped() = withPreferences { preferences ->
        val settings = AppSettings(AppSettingsStore(preferences))

        settings.updateLanguage(UiLanguage.CHINESE)
        settings.updateThemeMode(ThemeMode.DARK)
        settings.updateButtonArgb(0x00123456)
        settings.updateAccentArgb(0x00123456)
        settings.updateTextScale(99f)

        val reloaded = AppSettings(AppSettingsStore(preferences))
        assertEquals(UiLanguage.CHINESE, reloaded.language)
        assertEquals(ThemeMode.DARK, reloaded.themeMode)
        assertEquals(0xff123456.toInt(), reloaded.buttonArgb)
        assertEquals(0xff123456.toInt(), reloaded.accentArgb)
        assertEquals(AppSettings.MAX_TEXT_SCALE, reloaded.textScale)
    }

    @Test
    fun invalidStoredSettingsFallBackToDefaults() = withPreferences { preferences ->
        preferences.put("ui.language", "INVALID")
        preferences.put("ui.themeMode", "INVALID")
        preferences.put("ui.buttonArgb", "INVALID")
        preferences.putFloat("ui.textScale", -20f)

        val store = AppSettingsStore(preferences)
        assertEquals(ThemeMode.SYSTEM, store.loadThemeMode())
        assertEquals(AppSettings.DEFAULT_BUTTON_ARGB, store.loadButtonArgb())
        assertEquals(AppSettings.MIN_TEXT_SCALE, store.loadTextScale())
    }

    @Test
    fun legacyButtonThemeMigratesToCustomColor() = withPreferences { preferences ->
        preferences.put("ui.buttonTheme", "PURPLE")

        val store = AppSettingsStore(preferences)

        assertEquals(0xff8430ce.toInt(), store.loadButtonArgb())
        assertEquals(0xff8430ce.toInt(), preferences.getInt("ui.buttonArgb", 0))
    }

    @Test
    fun stringsSwitchImmediatelyAndHaveMatchingKeys() {
        var language = UiLanguage.ENGLISH
        val strings = Strings { language }

        assertTrue(strings.keysMatch())
        assertEquals("Theme", strings["theme"])
        assertEquals("File", strings["file"])
        assertEquals("Language", strings["language"])

        language = UiLanguage.CHINESE
        assertEquals("主题", strings["theme"])
        assertEquals("文件", strings["file"])
        assertEquals("语言", strings["language"])
        assertFalse(strings["theme"].contains("Theme"))
    }

    @Test
    fun recentBooksCanBeRemovedAndCleared() = withPreferences { preferences ->
        val directory = Files.createTempDirectory("remeta-recent-test").toFile()
        val first = directory.resolve("first.azw3").apply { writeBytes(byteArrayOf(1)) }
        val second = directory.resolve("second.mobi").apply { writeBytes(byteArrayOf(2)) }
        try {
            val recent = RecentFiles(preferences)
            recent.add(first)
            recent.add(second)

            assertEquals(listOf(second.canonicalFile, first.canonicalFile), recent.load())
            assertEquals(listOf(second.canonicalFile), recent.remove(first))
            assertTrue(recent.clear().isEmpty())
            assertTrue(recent.load().isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun droppedPathsAreAllDispatchedWithoutSilentlyFilteringInvalidFiles() {
        val opened = mutableListOf<String>()
        val paths = listOf("one.AZW3", "two.txt", "three.MOBI")

        assertTrue(dispatchDroppedFiles(paths) { opened += it.path })
        assertEquals(paths, opened)
        assertFalse(dispatchDroppedFiles(emptyList()) { error("must not be called") })
    }

    @Test
    fun droppedFileUrisDecodeToExistingFiles() {
        val directory = Files.createTempDirectory("remeta 拖放测试").toFile()
        val file = directory.resolve("中文 空格.azw3").apply { writeBytes(byteArrayOf(1)) }
        try {
            val parsed = parseDroppedFile(file.toURI().toString())

            assertTrue(parsed.isFile)
            assertEquals(file.canonicalFile, parsed.canonicalFile)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun droppedPlainPathsAndUnparseableUrisRemainUsableForValidation() {
        val plain = File("books/plain.AZW3")
        val malformed = "file:%not-a-valid-uri"

        assertEquals(plain, parseDroppedFile(plain.path))
        assertEquals(File(malformed), parseDroppedFile(malformed))
    }

    @Test
    fun droppedUncFileUriBecomesAWindowsUncPath() {
        assertEquals(
            File("\\\\server\\share\\中文 book.azw3"),
            parseDroppedFile("file://server/share/%E4%B8%AD%E6%96%87%20book.azw3"),
        )
    }

    @Test
    fun droppedFileUrisAreDispatchedAsDecodedFiles() {
        val directory = Files.createTempDirectory("remeta-drop-dispatch").toFile()
        val first = directory.resolve("first.azw3").apply { writeBytes(byteArrayOf(1)) }
        val second = directory.resolve("second.mobi").apply { writeBytes(byteArrayOf(2)) }
        try {
            val opened = mutableListOf<File>()

            assertTrue(dispatchDroppedFiles(listOf(first.toURI().toString(), second.toURI().toString()), opened::add))
            assertEquals(listOf(first.canonicalFile, second.canonicalFile), opened.map { it.canonicalFile })
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun onlyAsinTypesAreAccented() {
        assertTrue(isAsinType(113))
        assertTrue(isAsinType(504))
        assertFalse(isAsinType(104))
        assertFalse(isAsinType(501))
    }

    @Test
    fun compactRowsAlwaysLeaveSpaceBeyondTheTextLine() {
        val scales = listOf(0.8f, 1f, 1.5f)
        scales.forEach { scale ->
            assertTrue(compactRowMinHeightDp(scale) > compactTextLineHeightDp(scale))
        }
        assertTrue(compactRowMinHeightDp(1.5f) > compactRowMinHeightDp(1f))
    }

    private fun withPreferences(block: (Preferences) -> Unit) {
        val preferences = Preferences.userRoot().node("com.remeta.desktop.tests/${UUID.randomUUID()}")
        try {
            block(preferences)
        } finally {
            preferences.removeNode()
        }
    }
}
