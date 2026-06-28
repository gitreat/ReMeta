package com.mobimeta.core

enum class FormatKind {
    MOBI7,
    KF8,
    HYBRID,
    UNKNOWN,
}

data class EditCapability(
    val canEdit: Boolean,
    val canSave: Boolean,
    val readOnlyReason: String? = null,
)

sealed interface MetadataValue {
    data class Text(val value: String) : MetadataValue
    data class BooleanValue(val value: Boolean) : MetadataValue
    data class RawBytes(val value: ByteArray) : MetadataValue {
        override fun equals(other: Any?): Boolean =
            other is RawBytes && value.contentEquals(other.value)

        override fun hashCode(): Int = value.contentHashCode()
    }
}

data class ExthRecord(
    val type: Int,
    val data: ByteArray,
) {
    val description: String?
        get() = KNOWN_EXTH_TYPES[type]

    fun copyRecord(): ExthRecord = copy(data = data.copyOf())

    override fun equals(other: Any?): Boolean =
        other is ExthRecord && type == other.type && data.contentEquals(other.data)

    override fun hashCode(): Int = 31 * type + data.contentHashCode()

    fun metadataValue(encoding: BookEncoding): MetadataValue = when {
        type == BOOLEAN_EXTH_TYPE -> MetadataValue.BooleanValue(data.toUnsignedInt() != 0L)
        description != null -> MetadataValue.Text(encoding.decodeMetadata(data))
        else -> MetadataValue.RawBytes(data.copyOf())
    }
}

data class HeaderInfo(
    val pdbName: String,
    val pdbAttributes: Int,
    val pdbVersion: Int,
    val creationDate: Long,
    val modificationDate: Long,
    val lastBackupDate: Long,
    val modificationNumber: Long,
    val appInfoId: Long,
    val sortInfoId: Long,
    val pdbType: Long,
    val pdbCreator: Long,
    val uniqueIdSeed: Long,
    val recordCount: Int,
    val compression: Int,
    val textLength: Long,
    val textRecordCount: Int,
    val recordSize: Int,
    val encryptionType: Int,
    val mobiHeaderLength: Int,
    val mobiType: Long,
    val textEncoding: Int,
    val uniqueId: Long,
    val fileVersion: Long,
    val orthographicIndex: Long,
    val inflectionIndex: Long,
    val indexNames: Long,
    val indexKeys: Long,
    val extraIndexes: List<Long>,
    val firstNonBookIndex: Long,
    val fullNameOffset: Long,
    val fullNameLength: Long,
    val minVersion: Long,
    val firstImageIndex: Long,
    val huffmanRecordOffset: Long,
    val huffmanRecordCount: Long,
    val huffmanTableOffset: Long,
    val huffmanTableLength: Long,
    val exthFlags: Long,
    val secondHeader: SecondHeaderInfo?,
)

data class SecondHeaderInfo(
    val recordIndex: Int,
    val fileVersion: Long,
)

@ConsistentCopyVisibility
data class BookDocument internal constructor(
    val format: FormatKind,
    val capability: EditCapability,
    val title: String,
    val characterEncoding: BookEncoding,
    val locale: Int,
    val inputLanguage: Int,
    val outputLanguage: Int,
    val exthRecords: List<ExthRecord>,
    val headerInfo: HeaderInfo,
    val warnings: List<String>,
    internal val layout: BookLayout,
)

data class BookEdits(
    val title: String,
    val locale: Int,
    val inputLanguage: Int,
    val outputLanguage: Int,
    val exthRecords: List<ExthRecord>,
)

enum class BookEncoding(val mobiCode: Int) {
    CP1252(1252),
    UTF8(65001),
    UNSUPPORTED(-1),
}

internal data class BookLayout(
    val fileSize: Long,
    val recordOffsets: List<Long>,
    val record0: ByteArray,
    val mobiEnd: Int,
    val exthStart: Int,
    val exthEnd: Int,
    val fullNameOffset: Int,
    val fullNameLength: Int,
)

data class ValidationResult(
    val valid: Boolean,
    val errors: List<String>,
)

val BookDocument.currentEdits: BookEdits
    get() = BookEdits(title, locale, inputLanguage, outputLanguage, exthRecords.map { it.copyRecord() })

val KNOWN_EXTH_TYPES = linkedMapOf(
    100 to "author",
    101 to "publisher",
    102 to "imprint",
    103 to "description",
    104 to "ISBN",
    105 to "subject",
    106 to "publishing date",
    107 to "review",
    108 to "contributor",
    109 to "rights",
    110 to "subject code",
    111 to "type",
    112 to "source",
    113 to "ASIN",
    114 to "version number",
    118 to "retail price",
    119 to "retail price currency",
    200 to "dictionary short name",
    404 to "TTS off",
    501 to "CDE type",
    503 to "updated title",
    504 to "ASIN",
)

const val BOOLEAN_EXTH_TYPE = 404

private fun ByteArray.toUnsignedInt(): Long {
    var result = 0L
    for (byte in this) result = (result shl 8) or (byte.toLong() and 0xff)
    return result
}
