package com.mobimeta.core

class BookWriter {
    fun write(
        source: RandomAccessSource,
        document: BookDocument,
        edits: BookEdits,
        sink: BinarySink,
        safeMode: Boolean = false,
    ) {
        if (!document.capability.canSave) {
            throw BookFormatException(document.capability.readOnlyReason ?: "This file is read-only")
        }
        requireSourceMatches(source, document.layout)

        if ('\u0000' in edits.title) {
            throw BookFormatException("Full name cannot contain a NUL character")
        }
        val original = document.layout.record0
        val titleBytes = edits.title.encodeBook(document.characterEncoding)
        if (titleBytes.size > BookParser.MAX_METADATA_FIELD_SIZE) throw BookFormatException("Full name is too large")
        val exthBytes = buildExth(edits.exthRecords)
        val betweenExthAndTitleStart = document.layout.exthEnd
        val betweenExthAndTitleEnd = document.layout.fullNameOffset
        if (betweenExthAndTitleEnd < betweenExthAndTitleStart) {
            throw BookFormatException("Full name overlaps the EXTH header")
        }

        val newRecord0SizeWithoutSuffix = document.layout.exthStart + exthBytes.size +
            (betweenExthAndTitleEnd - betweenExthAndTitleStart) + titleBytes.size
        val oldRecord0SizeWithoutSuffix = document.layout.fullNameOffset + document.layout.fullNameLength
        if (safeMode && newRecord0SizeWithoutSuffix != oldRecord0SizeWithoutSuffix) {
            throw BookFormatException("Safe mode forbids changes that alter Record 0 length")
        }

        val prefix = original.copyOfRange(0, document.layout.exthStart)
        prefix.putU32(92, edits.locale.toLong() and 0xffff_ffffL)
        prefix.putU32(96, edits.inputLanguage.toLong() and 0xffff_ffffL)
        prefix.putU32(100, edits.outputLanguage.toLong() and 0xffff_ffffL)
        val hasExth = edits.exthRecords.isNotEmpty()
        val flags = prefix.u32(128)
        prefix.putU32(128, if (hasExth) flags or 0x40 else flags and 0xffff_ffbfL)

        val gap = original.copyOfRange(betweenExthAndTitleStart, betweenExthAndTitleEnd)
        val suffixStart = document.layout.fullNameOffset + document.layout.fullNameLength
        val suffix = original.copyOfRange(suffixStart, original.size)
        val newTitleOffset = prefix.size + exthBytes.size + gap.size
        prefix.putU32(84, newTitleOffset.toLong())
        prefix.putU32(88, titleBytes.size.toLong())
        val newRecord0Size = listOf(prefix.size, exthBytes.size, gap.size, titleBytes.size, suffix.size)
            .fold(0) { total, size -> checkedAdd(total, size, "Record 0") }
        if (newRecord0Size > BookParser.MAX_RECORD0_SIZE) throw BookFormatException("Record 0 is too large")
        val newRecord0 = prefix + exthBytes + gap + titleBytes + suffix

        val delta = newRecord0.size.toLong() - original.size
        val record0Start = document.layout.recordOffsets.first()
        val pdbPrefix = source.readChecked(0, checkedInt(record0Start, "PDB header"), "PDB header").copyOf()
        document.layout.recordOffsets.forEachIndexed { index, offset ->
            if (index > 0) {
                val updatedOffset = offset + delta
                if (updatedOffset !in 0..0xffff_ffffL) {
                    throw BookFormatException("Updated PDB record offset exceeds 32-bit limit")
                }
                pdbPrefix.putU32(78 + index * 8, updatedOffset)
            }
        }

        sink.write(pdbPrefix)
        sink.write(newRecord0)
        val tailStart = document.layout.recordOffsets.getOrElse(1) { document.layout.fileSize }
        copyRange(source, tailStart, document.layout.fileSize - tailStart, sink)
    }

    private fun buildExth(records: List<ExthRecord>): ByteArray {
        if (records.isEmpty()) return ByteArray(0)
        if (records.size > BookParser.MAX_EXTH_RECORD_COUNT) throw BookFormatException("Too many EXTH records")
        var dataSize = 0
        records.forEach {
            val recordSize = checkedAdd(it.data.size, 8, "EXTH record")
            if (recordSize > BookParser.MAX_EXTH_RECORD_SIZE) throw BookFormatException("EXTH record is too large")
            dataSize = checkedAdd(dataSize, recordSize, "EXTH header")
            if (dataSize > BookParser.MAX_RECORD0_SIZE) throw BookFormatException("EXTH header is too large")
        }
        val padding = (4 - dataSize % 4) % 4
        val outputSize = checkedAdd(checkedAdd(12, dataSize, "EXTH header"), padding, "EXTH header")
        if (outputSize > BookParser.MAX_RECORD0_SIZE) throw BookFormatException("EXTH header is too large")
        val output = ByteArray(outputSize)
        "EXTH".encodeToByteArray().copyInto(output)
        output.putU32(4, output.size.toLong())
        output.putU32(8, records.size.toLong())
        var cursor = 12
        records.forEach {
            output.putU32(cursor, it.type.toLong() and 0xffff_ffffL)
            output.putU32(cursor + 4, (it.data.size + 8).toLong())
            it.data.copyInto(output, cursor + 8)
            cursor += it.data.size + 8
        }
        return output
    }

    private fun requireSourceMatches(source: RandomAccessSource, layout: BookLayout) {
        if (source.size != layout.fileSize) throw BookFormatException("The source file changed after it was opened")
        val currentRecord0 = source.readChecked(
            layout.recordOffsets.first(),
            layout.record0.size,
            "Record 0",
        )
        if (!currentRecord0.contentEquals(layout.record0)) {
            throw BookFormatException("The source file changed after it was opened")
        }
    }

    private fun copyRange(source: RandomAccessSource, start: Long, length: Long, sink: BinarySink) {
        var offset = start
        var remaining = length
        while (remaining > 0) {
            val chunkSize = minOf(COPY_BUFFER_SIZE.toLong(), remaining).toInt()
            sink.write(source.readChecked(offset, chunkSize, "File data"))
            offset += chunkSize
            remaining -= chunkSize
        }
    }

    companion object {
        private const val COPY_BUFFER_SIZE = 64 * 1024
    }
}
