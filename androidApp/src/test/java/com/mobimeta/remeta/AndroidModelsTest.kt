package com.mobimeta.remeta

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mobimeta.core.BookParser
import com.mobimeta.core.currentEdits
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AndroidModelsTest {
    @Test
    fun stringsHaveMatchingKeysAndNoDragDescription() {
        var language = UiLanguage.ENGLISH
        val strings = AndroidStrings { language }

        assertTrue(strings.keysMatch())
        assertEquals("Open book", strings["open"])
        assertEquals("Add", strings["add"])
        assertEquals("Delete", strings["remove"])
        language = UiLanguage.CHINESE
        assertEquals("打开书籍", strings["open"])
        assertEquals("新增", strings["add"])
        assertEquals("删除", strings["remove"])
        assertFails { strings["dropHint"] }
        assertFails { strings["emptyBody"] }
    }

    @Test
    fun supportedExtensionsAreCaseInsensitive() {
        requireSupportedBookName("BOOK.MOBI")
        requireSupportedBookName("book.azw")
        requireSupportedBookName("book.AZW3")
        assertFails { requireSupportedBookName("book.epub") }
    }

    @Test
    fun internalAndSuggestedNamesRemainWithinUtf8FilenameLimits() {
        val longName = "超长中文书名".repeat(80) + ".azw3"
        val internal = internalBookFilename(longName)
        val suggested = suggestedCopyNameFor(longName)

        assertTrue(internal.matches(Regex("[0-9a-f]{16}\\.azw3")))
        assertTrue(internal.toByteArray(Charsets.UTF_8).size < 64)
        assertTrue(suggested.toByteArray(Charsets.UTF_8).size <= 240)
        assertTrue(suggested.endsWith("_new.azw3"))
        assertEquals("a😀", truncateUtf8("a😀b", 5))
    }

    @Test
    fun colorsAreAdjustedToReadableContrastInBothModes() {
        val darkSelected = 0xff202124.toInt()
        val lightSelected = 0xffffffff.toInt()
        val darkVisible = visibleColorForMode(darkSelected, dark = true)
        val lightVisible = visibleColorForMode(lightSelected, dark = false)

        assertTrue(darkVisible.luminance() > Color(darkSelected).luminance())
        assertTrue(contrastRatio(darkVisible, Color(0xff343538)) >= 4.5f)
        assertTrue(lightVisible.luminance() < Color(lightSelected).luminance())
        assertTrue(contrastRatio(lightVisible, Color.White) >= 4.5f)
        assertFalse(lightVisible == Color(lightSelected))
    }

    @Test
    fun androidFileSourceParsesAndSafeSaverValidatesSample() {
        val sample = sampleBook()
        val document = BookParser().parse(AndroidFileSource(sample))
        val directory = Files.createTempDirectory("remeta-android-save-test").toFile()
        val output = directory.resolve("saved.azw3")
        try {
            AndroidSafeBookSaver.save(sample, document, document.currentEdits, output, safeMode = false)
            assertTrue(output.isFile)
            assertEquals(document.title, BookParser().parse(AndroidFileSource(output)).title)
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun sampleBook(): File {
        System.getenv("REMETA_SAMPLE_BOOKS_DIR")
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.listFiles()
            ?.firstOrNull { it.extension.equals("azw3", ignoreCase = true) }
            ?.let { return it }

        val candidates = listOf(File("sample-books"), File("../sample-books"))
        val sample = candidates.firstNotNullOfOrNull { directory ->
            directory.listFiles()?.firstOrNull { it.extension.equals("azw3", ignoreCase = true) }
        }
        org.junit.Assume.assumeTrue(
            "Sample AZW3 was not found; set REMETA_SAMPLE_BOOKS_DIR to run sample unit test",
            sample != null,
        )
        return sample!!
    }
}
