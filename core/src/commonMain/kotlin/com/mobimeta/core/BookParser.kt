package com.mobimeta.core

class BookParser {
    fun parse(source: RandomAccessSource): BookDocument {
        if (source.size < PDB_FIXED_HEADER_SIZE) throw BookFormatException("File is too short")

        val fixed = source.readChecked(0, PDB_FIXED_HEADER_SIZE, "PDB header")
        val recordCount = fixed.u16(76)
        if (recordCount !in 1..MAX_RECORD_COUNT) throw BookFormatException("Invalid PDB record count")

        val tableSize = checkedInt(recordCount.toLong() * RECORD_INFO_SIZE, "PDB record table")
        val table = source.readChecked(PDB_FIXED_HEADER_SIZE.toLong(), tableSize, "PDB record table")
        val offsets = List(recordCount) { index -> table.u32(index * RECORD_INFO_SIZE) }
        validateOffsets(offsets, source.size)

        val record0Start = offsets.first()
        val record0End = offsets.getOrElse(1) { source.size }
        val record0Length = record0End - record0Start
        if (record0Length !in MIN_RECORD0_SIZE.toLong()..MAX_RECORD0_SIZE.toLong()) {
            throw BookFormatException("Record 0 has an invalid size")
        }
        val record0 = source.readChecked(record0Start, record0Length.toInt(), "Record 0")
        if (record0.ascii(16, 4) != "MOBI") throw BookFormatException("Record 0 has no MOBI header")

        val mobiHeaderLength = checkedInt(record0.u32(20), "MOBI header")
        if (mobiHeaderLength < MIN_MOBI_HEADER_SIZE) throw BookFormatException("MOBI header is too short")
        val mobiEnd = checkedAdd(16, mobiHeaderLength, "MOBI header")
        if (mobiEnd > record0.size) throw BookFormatException("MOBI header exceeds Record 0")

        val encodingCode = record0.u32(28).toInt()
        val encoding = BookEncoding.entries.firstOrNull { it.mobiCode == encodingCode } ?: BookEncoding.UNSUPPORTED
        val encryption = record0.u16(12)
        val fileVersion = record0.u32(36)
        val exthExists = record0.u32(128).and(0x40) != 0L
        val exth = if (exthExists) parseExth(record0, mobiEnd) else ParsedExth(emptyList(), mobiEnd)
        val exthStart = mobiEnd
        val exthEnd = exth.endOffset

        val fullNameOffset = checkedInt(record0.u32(84), "Full name offset")
        val fullNameLength = checkedInt(record0.u32(88), "Full name length")
        if (fullNameLength > MAX_METADATA_FIELD_SIZE) throw BookFormatException("Full name is too large")
        validateRange(fullNameOffset, fullNameLength, record0.size, "Full name")
        val title = record0.copyOfRange(fullNameOffset, fullNameOffset + fullNameLength).decodeCString(encoding)

        val hasBoundary = exth.records.any { it.type == KF8_BOUNDARY_TYPE }
        val secondHeader = findSecondKf8Header(source, offsets)
        val format = when {
            hasBoundary || secondHeader != null -> FormatKind.HYBRID
            fileVersion >= 8 -> FormatKind.KF8
            else -> FormatKind.MOBI7
        }

        val titleBytes = record0.copyOfRange(fullNameOffset, fullNameOffset + fullNameLength)
        val metadataLossy = !encoding.isLosslesslyDecodable(titleBytes) ||
            exth.records.any { record ->
                record.type != BOOLEAN_EXTH_TYPE &&
                    record.description != null &&
                    !encoding.isLosslesslyDecodable(record.data)
            }
        val warnings = buildList {
            if (format == FormatKind.KF8) add("KF8/AZW3 save updates the first MOBI header.")
            if (format == FormatKind.HYBRID) add("Hybrid save updates only the first MOBI header.")
            if (encryption != 0) add("Encrypted/DRM-protected content is not decrypted; save changes metadata only.")
            if (encoding == BookEncoding.UNSUPPORTED) add("This file uses an unsupported character encoding.")
            if (metadataLossy) {
                add("Metadata contains invalid UTF-8; the file is read-only so saving cannot alter it.")
            }
        }
        val readOnlyReason = when {
            encoding == BookEncoding.UNSUPPORTED ->
                "This file uses an unsupported character encoding."
            metadataLossy ->
                "Metadata contains invalid UTF-8; the file is read-only so saving cannot alter it."
            else -> null
        }
        val canEdit = readOnlyReason == null

        return BookDocument(
            format = format,
            capability = EditCapability(canEdit, canEdit, readOnlyReason),
            title = title,
            characterEncoding = encoding,
            locale = record0.u32(92).toInt(),
            inputLanguage = record0.u32(96).toInt(),
            outputLanguage = record0.u32(100).toInt(),
            exthRecords = exth.records,
            headerInfo = HeaderInfo(
                pdbName = fixed.copyOfRange(0, 32).decodeCString(BookEncoding.CP1252),
                pdbAttributes = fixed.u16(32),
                pdbVersion = fixed.u16(34),
                creationDate = fixed.u32(36),
                modificationDate = fixed.u32(40),
                lastBackupDate = fixed.u32(44),
                modificationNumber = fixed.u32(48),
                appInfoId = fixed.u32(52),
                sortInfoId = fixed.u32(56),
                pdbType = fixed.u32(60),
                pdbCreator = fixed.u32(64),
                uniqueIdSeed = fixed.u32(68),
                recordCount = recordCount,
                compression = record0.u16(0),
                textLength = record0.u32(4),
                textRecordCount = record0.u16(8),
                recordSize = record0.u16(10),
                encryptionType = encryption,
                mobiHeaderLength = mobiHeaderLength,
                mobiType = record0.u32(24),
                textEncoding = encodingCode,
                uniqueId = record0.u32(32),
                fileVersion = fileVersion,
                orthographicIndex = record0.u32(40),
                inflectionIndex = record0.u32(44),
                indexNames = record0.u32(48),
                indexKeys = record0.u32(52),
                extraIndexes = (0 until 6).map { record0.u32(56 + it * 4) },
                firstNonBookIndex = record0.u32(80),
                fullNameOffset = record0.u32(84),
                fullNameLength = record0.u32(88),
                minVersion = record0.u32(104),
                firstImageIndex = record0.u32(108),
                huffmanRecordOffset = record0.u32(112),
                huffmanRecordCount = record0.u32(116),
                huffmanTableOffset = record0.u32(120),
                huffmanTableLength = record0.u32(124),
                exthFlags = record0.u32(128),
                secondHeader = secondHeader,
            ),
            warnings = warnings,
            layout = BookLayout(
                fileSize = source.size,
                recordOffsets = offsets,
                record0 = record0,
                mobiEnd = mobiEnd,
                exthStart = exthStart,
                exthEnd = exthEnd,
                fullNameOffset = fullNameOffset,
                fullNameLength = fullNameLength,
            ),
        )
    }

    private fun parseExth(record0: ByteArray, start: Int): ParsedExth {
        validateRange(start, 12, record0.size, "EXTH header")
        if (record0.ascii(start, 4) != "EXTH") throw BookFormatException("Invalid EXTH identifier")
        val totalLength = checkedInt(record0.u32(start + 4), "EXTH header")
        if (totalLength < 12) throw BookFormatException("EXTH header is too short")
        val end = checkedAdd(start, totalLength, "EXTH header")
        if (end > record0.size) throw BookFormatException("EXTH header exceeds Record 0")
        val count = checkedInt(record0.u32(start + 8), "EXTH record count")
        if (count > MAX_EXTH_RECORD_COUNT) throw BookFormatException("Too many EXTH records")

        var cursor = start + 12
        val records = ArrayList<ExthRecord>(count)
        repeat(count) {
            validateRange(cursor, 8, end, "EXTH record header")
            val type = record0.u32(cursor).toInt()
            val length = checkedInt(record0.u32(cursor + 4), "EXTH record")
            if (length !in 8..MAX_EXTH_RECORD_SIZE) throw BookFormatException("Invalid EXTH record length")
            val next = checkedAdd(cursor, length, "EXTH record")
            if (next > end) throw BookFormatException("EXTH record exceeds EXTH header")
            records += ExthRecord(type, record0.copyOfRange(cursor + 8, next))
            cursor = next
        }
        return ParsedExth(records, end)
    }

    private fun validateOffsets(offsets: List<Long>, fileSize: Long) {
        val minimumFirstOffset = PDB_FIXED_HEADER_SIZE.toLong() + offsets.size * RECORD_INFO_SIZE + 2
        if (offsets.first() < minimumFirstOffset) throw BookFormatException("Record 0 overlaps the PDB header")
        offsets.forEachIndexed { index, offset ->
            if (offset !in 0 until fileSize) throw BookFormatException("PDB record offset is outside the file")
            if (index > 0 && offset <= offsets[index - 1]) {
                throw BookFormatException("PDB record offsets are not strictly increasing")
            }
        }
    }

    private fun findSecondKf8Header(source: RandomAccessSource, offsets: List<Long>): SecondHeaderInfo? {
        val candidates = buildList {
            for (index in 1 until offsets.size) {
                val start = offsets[index]
                val end = offsets.getOrElse(index + 1) { source.size }
                if (end - start >= SECOND_HEADER_PROBE_SIZE) add(index to start)
            }
        }
        val probes = source.readMany(candidates.map { it.second }, SECOND_HEADER_PROBE_SIZE)
        if (probes.size != candidates.size) throw BookFormatException("PDB record probe failed")
        for ((candidateIndex, probe) in probes.withIndex()) {
            if (probe.size != SECOND_HEADER_PROBE_SIZE) throw BookFormatException("PDB record header is truncated")
            if (probe.ascii(16, 4) == "MOBI" && probe.u32(36) >= 8) {
                return SecondHeaderInfo(candidates[candidateIndex].first, probe.u32(36))
            }
        }
        return null
    }

    private data class ParsedExth(val records: List<ExthRecord>, val endOffset: Int)

    companion object {
        const val MAX_RECORD_COUNT = 65_535
        const val MAX_RECORD0_SIZE = 64 * 1024 * 1024
        const val MAX_EXTH_RECORD_COUNT = 10_000
        const val MAX_EXTH_RECORD_SIZE = 16 * 1024 * 1024
        const val MAX_METADATA_FIELD_SIZE = 16 * 1024 * 1024
        private const val PDB_FIXED_HEADER_SIZE = 78
        private const val RECORD_INFO_SIZE = 8
        private const val MIN_RECORD0_SIZE = 132
        private const val MIN_MOBI_HEADER_SIZE = 116
        private const val KF8_BOUNDARY_TYPE = 121
        private const val SECOND_HEADER_PROBE_SIZE = 40
    }
}

internal fun checkedInt(value: Long, label: String): Int {
    if (value !in 0..Int.MAX_VALUE.toLong()) throw BookFormatException("$label is too large")
    return value.toInt()
}

internal fun checkedAdd(left: Int, right: Int, label: String): Int {
    if (left < 0 || right < 0 || right > Int.MAX_VALUE - left) throw BookFormatException("$label overflows")
    return left + right
}

internal fun validateRange(offset: Int, length: Int, limit: Int, label: String) {
    if (offset < 0 || length < 0 || offset > limit || length > limit - offset) {
        throw BookFormatException("$label is outside its container")
    }
}
