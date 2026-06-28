package com.mobimeta.desktop

import com.mobimeta.core.BookDocument

fun BookDocument.formatHeaderInfo(): String {
    val h = headerInfo
    return buildString {
        appendLine("PDB Header")
        appendLine("----------")
        appendLine("Name: ${h.pdbName}")
        pdbAttributeDescriptions(h.pdbAttributes).takeIf { it.isNotEmpty() }?.let {
            appendLine("Attributes: ${it.joinToString()}")
        }
        appendLine("Version: ${h.pdbVersion}")
        appendLine("Creation Date: ${h.creationDate}")
        appendLine("Modification Date: ${h.modificationDate}")
        appendLine("Last Backup Date: ${h.lastBackupDate}")
        appendLine("Modification Number: ${h.modificationNumber}")
        appendLine("App Info ID: ${h.appInfoId}")
        appendLine("Sort Info ID: ${h.sortInfoId}")
        appendLine("Type: ${h.pdbType}")
        appendLine("Creator: ${h.pdbCreator}")
        appendLine("Unique ID Seed: ${h.uniqueIdSeed}")
        appendLine()
        appendLine("PalmDOC Header")
        appendLine("--------------")
        appendLine("Compression: ${compressionDescription(h.compression)}")
        appendLine("Text Length: ${h.textLength}")
        appendLine("Record Count: ${h.textRecordCount}")
        appendLine("Record Size: ${h.recordSize}")
        appendLine("Encryption Type: ${encryptionDescription(h.encryptionType)}")
        appendLine()
        appendLine("MOBI Header")
        appendLine("-----------")
        appendLine("Header Length: ${h.mobiHeaderLength}")
        appendLine("Mobi Type: ${mobiTypeDescription(h.mobiType)}")
        appendLine("Unique ID: ${h.uniqueId}")
        appendLine("File Version: ${h.fileVersion}")
        appendLine("Orthographic Index: ${h.orthographicIndex}")
        appendLine("Inflection Index: ${h.inflectionIndex}")
        appendLine("Index Names: ${h.indexNames}")
        appendLine("Index Keys: ${h.indexKeys}")
        h.extraIndexes.forEachIndexed { index, value -> appendLine("Extra Index $index: $value") }
        appendLine("First Non-Book Index: ${h.firstNonBookIndex}")
        appendLine("Full Name Offset: ${h.fullNameOffset}")
        appendLine("Full Name Length: ${h.fullNameLength}")
        appendLine("Min Version: ${h.minVersion}")
        appendLine("Huffman Record Offset: ${h.huffmanRecordOffset}")
        appendLine("Huffman Record Count: ${h.huffmanRecordCount}")
        appendLine("Huffman Table Offset: ${h.huffmanTableOffset}")
        appendLine("Huffman Table Length: ${h.huffmanTableLength}")
        appendLine()
        appendLine("ReMeta")
        appendLine("------")
        appendLine("Format: $format")
        appendLine("Character Encoding: $characterEncoding")
        appendLine("PDB Record Count: ${h.recordCount}")
        appendLine("Text Encoding Code: ${h.textEncoding}")
        appendLine("EXTH Flags: ${h.exthFlags}")
        h.secondHeader?.let { appendLine("Second MOBI Header: record ${it.recordIndex}, version ${it.fileVersion}") }
        warnings.forEach { appendLine("Warning: $it") }
    }
}

private fun pdbAttributeDescriptions(value: Int): List<String> = buildList {
    if (value and 0x02 != 0) add("Read-Only")
    if (value and 0x04 != 0) add("Dirty AppInfoArea")
    if (value and 0x08 != 0) add("Backup This Database")
    if (value and 0x10 != 0) add("OK To Install Newer Over Existing Copy")
    if (value and 0x20 != 0) add("Force The PalmPilot To Reset After This Database Is Installed")
    if (value and 0x40 != 0) add("Don't Allow Copy Of File To Be Beamed To Other Pilot")
}

private fun compressionDescription(value: Int): String = when (value) {
    1 -> "None"
    2 -> "PalmDOC"
    17480 -> "HUFF/CDIC"
    else -> "Unknown ($value)"
}

private fun encryptionDescription(value: Int): String = when (value) {
    0 -> "None"
    1 -> "Old Mobipocket"
    2 -> "Mobipocket"
    else -> "Unknown ($value)"
}

private fun mobiTypeDescription(value: Long): String = when (value) {
    2L -> "Mobipocket Book"
    3L -> "PalmDoc Book"
    4L -> "Audio"
    257L -> "News"
    258L -> "News Feed"
    259L -> "News Magazine"
    513L -> "PICS"
    514L -> "WORD"
    515L -> "XLS"
    516L -> "PPT"
    517L -> "TEXT"
    518L -> "HTML"
    else -> "Unknown ($value)"
}
