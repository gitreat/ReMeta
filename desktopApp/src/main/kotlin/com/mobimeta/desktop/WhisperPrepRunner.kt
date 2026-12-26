package com.mobimeta.desktop

import com.mobimeta.core.BookEdits
import com.mobimeta.core.BookParser
import com.mobimeta.core.ExthRecord
import com.mobimeta.core.MetadataValue
import com.mobimeta.core.encodeMetadata
import java.io.File

class WhisperPrepRunner(
    private val inputDirectory: File,
    private val outputDirectory: File,
    /** Returns the entered line, or null on end-of-input. */
    private val input: (String) -> String?,
    private val output: (String) -> Unit,
) {
    fun run(): Int {
        val listed = inputDirectory.listFiles()
        if (listed == null) {
            output("Error: cannot read input directory ${inputDirectory.absolutePath}")
            return 1
        }
        val files = listed
            .filter { it.isFile && it.extension.lowercase() in SUPPORTED_EXTENSIONS }
            .sortedBy { it.name.lowercase() }
        var failures = 0
        for ((index, file) in files.withIndex()) {
            output("********************")
            output("File ${index + 1}/${files.size}")
            output("Filename: ${file.name}")
            try {
                process(file)
            } catch (_: EndOfInputException) {
                // Stop instead of treating EOF as "keep the old ASIN" for
                // every remaining file and writing them all out.
                failures++
                output("Error: input ended; stopping without writing this or later files.")
                output("")
                break
            } catch (error: Exception) {
                failures++
                output("Error: ${error.message ?: error::class.simpleName}")
            }
            output("")
        }
        return failures
    }

    private class EndOfInputException : Exception()

    private companion object {
        val SUPPORTED_EXTENSIONS = setOf("mobi", "azw", "azw3")
    }

    private fun process(file: File) {
        val target = File(outputDirectory, file.name)
        // Snapshot before prompting so a target replaced while the user is
        // typing is detected rather than silently overwritten.
        val targetSnapshot = SafeBookSaver.snapshot(target)
        val document = BookParser().parse(FileSource(file))
        output("Fullname: ${document.title}")
        document.warnings.forEach { output("Warning: $it") }
        val textRecords = document.exthRecords.mapNotNull { record ->
            val value = record.metadataValue(document.characterEncoding)
            if (value is MetadataValue.Text) record.type to value.value else null
        }
        textRecords.firstOrNull { it.first == 100 }?.let { output("Author: ${it.second}") }
        textRecords.firstOrNull { it.first == 104 }?.let { output("ISBN: ${it.second}") }
        val oldAsin = textRecords.firstOrNull { it.first == 113 }?.second
        val entered = (input(if (oldAsin == null) "ASIN: " else "ASIN [$oldAsin]: ")
            ?: throw EndOfInputException()).trim()
        val asin = entered.ifEmpty { oldAsin }

        val records = document.exthRecords
            .filterNot { it.type == 501 || (asin != null && it.type == 113) }
            .map(ExthRecord::copyRecord)
            .toMutableList()
        if (asin != null) records += ExthRecord(113, document.characterEncoding.encodeMetadata(asin))
        records += ExthRecord(501, document.characterEncoding.encodeMetadata("EBOK"))
        val edits = BookEdits(
            document.title,
            document.locale,
            document.inputLanguage,
            document.outputLanguage,
            records,
        )
        SafeBookSaver.save(file, document, edits, target, safeMode = false, targetSnapshot)
        output("Saved: ${target.absolutePath}")
    }
}
