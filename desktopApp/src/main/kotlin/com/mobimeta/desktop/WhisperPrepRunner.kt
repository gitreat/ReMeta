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
    private val input: (String) -> String,
    private val output: (String) -> Unit,
) {
    fun run(): Int {
        val files = inputDirectory.listFiles()
            ?.filter { it.isFile && it.extension.equals("mobi", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()
        var failures = 0
        files.forEachIndexed { index, file ->
            output("********************")
            output("File ${index + 1}/${files.size}")
            output("Filename: ${file.name}")
            try {
                process(file)
            } catch (error: Exception) {
                failures++
                output("Error: ${error.message ?: error::class.simpleName}")
            }
            output("")
        }
        return failures
    }

    private fun process(file: File) {
        val document = BookParser().parse(FileSource(file))
        output("Fullname: ${document.title}")
        val textRecords = document.exthRecords.mapNotNull { record ->
            val value = record.metadataValue(document.characterEncoding)
            if (value is MetadataValue.Text) record.type to value.value else null
        }
        textRecords.firstOrNull { it.first == 100 }?.let { output("Author: ${it.second}") }
        textRecords.firstOrNull { it.first == 104 }?.let { output("ISBN: ${it.second}") }
        val oldAsin = textRecords.firstOrNull { it.first == 113 }?.second
        val entered = input(if (oldAsin == null) "ASIN: " else "ASIN [$oldAsin]: ").trim()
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
        val target = File(outputDirectory, file.name)
        SafeBookSaver.save(file, document, edits, target, safeMode = false, SafeBookSaver.snapshot(target))
        output("Saved: ${target.absolutePath}")
    }
}
