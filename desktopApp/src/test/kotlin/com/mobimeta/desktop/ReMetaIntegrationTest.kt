package com.mobimeta.desktop

import com.mobimeta.core.BookEncoding
import com.mobimeta.core.BookParser
import com.mobimeta.core.MetadataValue
import com.mobimeta.core.currentEdits
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReMetaIntegrationTest {
    @Test
    fun sampleAzw3MatchesSourceSoftwareGoldenValues() {
        val document = BookParser().parse(FileSource(sampleBook()))

        assertEquals("摄影光学与镜头", document.title)
        assertEquals(BookEncoding.UTF8, document.characterEncoding)
        assertEquals(4, document.locale)
        assertEquals("浙江摄影出版社", textValue(document, 101))
        assertEquals("钱元凯", textValue(document, 100))
        assertEquals("9787551429856", textValue(document, 104))
        assertEquals(MetadataValue.BooleanValue(false), document.exthRecords.first { it.type == 404 }.metadataValue(document.characterEncoding))
        assertTrue(document.exthRecords.first { it.type == 534 }.metadataValue(document.characterEncoding) is MetadataValue.RawBytes)
        assertTrue(document.formatHeaderInfo().contains("Header Length: 264"))
        assertTrue(document.formatHeaderInfo().contains("Compression: HUFF/CDIC"))
    }

    @Test
    fun openingSameFileFocusesExistingIndependentWindow() {
        val controller = DesktopController(Strings(chinese = false))
        val sample = sampleBook()

        controller.requestOpen(sample)
        controller.requestOpen(sample)

        assertEquals(1, controller.sessions.size)
        assertEquals(1, controller.sessions.single().focusRequest)
    }

    @Test
    fun droppedSampleFileUriOpensThroughTheExistingControllerFlow() {
        val controller = DesktopController(Strings(chinese = false))
        val sample = sampleBook()

        assertTrue(dispatchDroppedFiles(listOf(sample.toURI().toString()), controller::requestOpen))
        assertEquals(sample.canonicalFile, controller.sessions.single().sourceFile)
    }

    @Test
    fun editorSessionPreservesBookLanguageMetadataWithoutAnEditorControl() {
        val document = BookParser().parse(FileSource(sampleBook()))
        val edits = DocumentSession(sampleBook(), document).editsOrNull()!!

        assertEquals(document.locale, edits.locale)
        assertEquals(document.inputLanguage, edits.inputLanguage)
        assertEquals(document.outputLanguage, edits.outputLanguage)
    }

    @Test
    fun sampleRawRecordsKeepTheirDetailsEntryPoint() {
        val document = BookParser().parse(FileSource(sampleBook()))
        val session = DocumentSession(sampleBook(), document)
        val rawIndex = session.records.indexOfFirst(::supportsRawDetails)

        assertTrue(rawIndex >= 0)
        session.rawRecordIndex = rawIndex
        assertEquals(rawIndex, session.rawRecordIndex)
    }

    @Test
    fun sampleAzw3CanBeSavedAndStrictlyValidated() {
        val source = sampleBook()
        val document = BookParser().parse(FileSource(source))
        val output = Files.createTempDirectory("remeta-azw3-test").resolve("sample_new.azw3").toFile()
        try {
            SafeBookSaver.save(source, document, document.currentEdits, output, safeMode = false)
            assertTrue(output.isFile)
            assertEquals(document.title, BookParser().parse(FileSource(output)).title)
        } finally {
            output.parentFile.deleteRecursively()
        }
    }

    @Test
    fun whisperPrepReplacesAsinAndSetsEbok() {
        val root = Files.createTempDirectory("remeta-whisper-test").toFile()
        val input = File(root, "input").apply { mkdirs() }
        val output = File(root, "output").apply { mkdirs() }
        val mobi = File(input, "sample.mobi")
        sampleBook().copyTo(mobi)
        try {
            val messages = mutableListOf<String>()
            val failures = WhisperPrepRunner(input, output, input = { "NEWASIN" }, output = messages::add).run()
            val saved = BookParser().parse(FileSource(File(output, mobi.name)))

            assertEquals(0, failures)
            assertEquals(listOf("NEWASIN"), textValues(saved, 113))
            assertEquals(listOf("EBOK"), textValues(saved, 501))
            assertTrue(messages.any { it.startsWith("Saved:") })
        } finally {
            root.deleteRecursively()
        }
    }

    private fun textValue(document: com.mobimeta.core.BookDocument, type: Int): String {
        val value = document.exthRecords.first { it.type == type }.metadataValue(document.characterEncoding)
        return (value as MetadataValue.Text).value
    }

    private fun textValues(document: com.mobimeta.core.BookDocument, type: Int): List<String> =
        document.exthRecords.filter { it.type == type }.map {
            (it.metadataValue(document.characterEncoding) as MetadataValue.Text).value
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
        org.junit.jupiter.api.Assumptions.assumeTrue(
            sample != null,
            "Sample AZW3 was not found; set REMETA_SAMPLE_BOOKS_DIR to run sample integration tests",
        )
        return sample!!
    }
}
