package com.mobimeta.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mobimeta.core.BOOLEAN_EXTH_TYPE
import com.mobimeta.core.BookDocument
import com.mobimeta.core.BookEdits
import com.mobimeta.core.BookFormatException
import com.mobimeta.core.ExthRecord
import com.mobimeta.core.MetadataValue
import com.mobimeta.core.currentEdits
import com.mobimeta.core.encodeMetadata
import java.io.File
import java.util.UUID

class DocumentSession(
    val sourceFile: File,
    val document: BookDocument,
    safeModeDefault: Boolean = false,
) {
    val id: String = UUID.randomUUID().toString()

    // Fingerprint of the source file as opened. Saving re-reads the source,
    // so refuse to save if another program replaced it in the meantime;
    // combining the old parsed header with new content could corrupt the copy.
    private val sourceLengthAtOpen: Long = sourceFile.length()
    private val sourceModifiedAtOpen: Long = sourceFile.lastModified()

    fun sourceChangedSinceOpen(): Boolean =
        !sourceFile.isFile ||
            sourceFile.length() != sourceLengthAtOpen ||
            sourceFile.lastModified() != sourceModifiedAtOpen
    var title by mutableStateOf(document.title)
    var locale by mutableStateOf(document.locale)
    var inputLanguage by mutableStateOf(document.inputLanguage)
    var outputLanguage by mutableStateOf(document.outputLanguage)
    val records = mutableStateListOf<EditableExthRecord>().apply {
        addAll(document.exthRecords.map { EditableExthRecord.from(it, document) })
    }
    var safeMode by mutableStateOf(safeModeDefault)
    var outputFile by mutableStateOf(SafeBookSaver.defaultTarget(sourceFile))
    var lastSavedCopy by mutableStateOf<File?>(null)
    var savedBaseline by mutableStateOf(document.currentEdits)
    var selectedRecord by mutableStateOf<Int?>(null)
    var showHeaderInfo by mutableStateOf(false)
    var showAddDialog by mutableStateOf(false)
    var rawRecordIndex by mutableStateOf<Int?>(null)
    var showClosePrompt by mutableStateOf(false)
    var showRiskPrompt by mutableStateOf(false)
    var pendingSave by mutableStateOf<PendingSave?>(null)
    var closeAfterSave by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var infoMessage by mutableStateOf<String?>(null)
    var focusRequest by mutableStateOf(0)

    val riskySave: Boolean
        get() = document.format.name == "HYBRID" || document.headerInfo.encryptionType != 0

    val dirty: Boolean
        get() = if (!document.capability.canSave) false else editsOrNull()?.let { it != savedBaseline } ?: true

    fun editsOrNull(): BookEdits? = try {
        BookEdits(
            title = title,
            locale = locale,
            inputLanguage = inputLanguage,
            outputLanguage = outputLanguage,
            exthRecords = records.map { it.toRecord(document) },
        )
    } catch (_: BookFormatException) {
        null
    }
}

data class PendingSave(
    val target: File,
    val snapshot: SafeBookSaver.TargetSnapshot,
)

class EditableExthRecord private constructor(
    val type: Int,
    val description: String?,
    val kind: Kind,
    textValue: String = "",
    booleanValue: Boolean = false,
    private val booleanWidth: Int = 1,
    val rawValue: ByteArray = byteArrayOf(),
) {
    enum class Kind { TEXT, BOOLEAN, RAW }

    var textValue by mutableStateOf(textValue)
    var booleanValue by mutableStateOf(booleanValue)

    val typeLabel: String
        get() = description?.let { "$type ($it)" } ?: type.toString()

    val rawPreview: String
        get() {
            val shown = rawValue.take(RAW_PREVIEW_BYTES).joinToString(", ") { (it.toInt() and 0xff).toString() }
            return if (rawValue.size <= RAW_PREVIEW_BYTES) "{ $shown }" else "{ $shown, ... } (${rawValue.size} bytes)"
        }

    fun toRecord(document: BookDocument): ExthRecord = when (kind) {
        Kind.TEXT -> ExthRecord(type, document.characterEncoding.encodeMetadata(textValue))
        Kind.BOOLEAN -> ExthRecord(type, encodeBoolean(booleanValue, booleanWidth))
        Kind.RAW -> ExthRecord(type, rawValue.copyOf())
    }

    companion object {
        private const val RAW_PREVIEW_BYTES = 96

        fun from(record: ExthRecord, document: BookDocument): EditableExthRecord =
            when (val value = record.metadataValue(document.characterEncoding)) {
                is MetadataValue.Text -> EditableExthRecord(
                    record.type,
                    record.description,
                    Kind.TEXT,
                    textValue = value.value,
                )
                is MetadataValue.BooleanValue -> EditableExthRecord(
                    BOOLEAN_EXTH_TYPE,
                    record.description,
                    Kind.BOOLEAN,
                    booleanValue = value.value,
                    booleanWidth = record.data.size.coerceAtLeast(1),
                )
                is MetadataValue.RawBytes -> EditableExthRecord(
                    record.type,
                    null,
                    Kind.RAW,
                    rawValue = value.value,
                )
            }

        fun newText(type: Int, description: String, value: String): EditableExthRecord =
            if (type == BOOLEAN_EXTH_TYPE) {
                EditableExthRecord(type, description, Kind.BOOLEAN, booleanValue = parseBoolean(value))
            } else {
                EditableExthRecord(type, description, Kind.TEXT, textValue = value)
            }

        private fun encodeBoolean(value: Boolean, width: Int): ByteArray =
            ByteArray(width.coerceAtLeast(1)).also {
                if (value) it[it.lastIndex] = 1
            }

        private fun parseBoolean(value: String): Boolean =
            value.trim().lowercase() in setOf("1", "true", "on", "yes")
    }
}
