package com.mobimeta.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BookCoreTest {
    private val parser = BookParser()

    @Test
    fun parsesEditableMobi7() {
        val document = parser.parse(ByteArraySource(buildBook()))

        assertEquals(FormatKind.MOBI7, document.format)
        assertEquals("Test Book", document.title)
        assertTrue(document.capability.canEdit)
        assertEquals("Author", document.exthRecords.single().data.decodeToString())
    }

    @Test
    fun classifiesAndAllowsSourceCompatibleWritesForKf8HybridAndDrm() {
        val kf8 = parser.parse(ByteArraySource(buildBook(fileVersion = 8)))
        val hybrid = parser.parse(ByteArraySource(buildBook(exth = listOf(ExthRecord(121, byteArrayOf(0, 0, 0, 1))))))
        val hybridWithoutBoundary = parser.parse(ByteArraySource(buildBook(secondKf8Header = true)))
        val drm = parser.parse(ByteArraySource(buildBook(encryption = 2)))

        assertEquals(FormatKind.KF8, kf8.format)
        assertEquals(FormatKind.HYBRID, hybrid.format)
        assertEquals(FormatKind.HYBRID, hybridWithoutBoundary.format)
        assertTrue(kf8.capability.canSave)
        assertTrue(hybrid.capability.canSave)
        assertTrue(drm.capability.canSave)
        assertTrue(hybrid.headerInfo.secondHeader == null)
        assertEquals(1, hybridWithoutBoundary.headerInfo.secondHeader?.recordIndex)
    }

    @Test
    fun exposesTextBooleanAndRawMetadataValues() {
        val document = parser.parse(ByteArraySource(buildBook(exth = listOf(
            ExthRecord(100, "Author".encodeToByteArray()),
            ExthRecord(404, byteArrayOf(0)),
            ExthRecord(999, byteArrayOf(1, 2, 3)),
        ))))

        assertEquals(MetadataValue.Text("Author"), document.exthRecords[0].metadataValue(document.characterEncoding))
        assertEquals(MetadataValue.BooleanValue(false), document.exthRecords[1].metadataValue(document.characterEncoding))
        assertEquals(MetadataValue.RawBytes(byteArrayOf(1, 2, 3)), document.exthRecords[2].metadataValue(document.characterEncoding))
    }

    @Test
    fun rejectsNonMonotonicOffsets() {
        val bytes = buildBook()
        bytes.putU32(78 + 8, 1)

        assertFailsWith<BookFormatException> { parser.parse(ByteArraySource(bytes)) }
    }

    @Test
    fun rejectsOversizedExthRecordBeforeAllocation() {
        val bytes = buildBook()
        val record0Start = bytes.u32(78).toInt()
        val exthStart = record0Start + 132
        bytes.putU32(exthStart + 16, (BookParser.MAX_EXTH_RECORD_SIZE + 1).toLong())

        assertFailsWith<BookFormatException> { parser.parse(ByteArraySource(bytes)) }
    }

    @Test
    fun writesAndReparsesMobi7WithoutChangingTail() {
        val original = buildBook()
        val source = ByteArraySource(original)
        val document = parser.parse(source)
        val edits = document.currentEdits.copy(
            title = "A Longer Test Book",
            locale = 9,
            exthRecords = listOf(
                ExthRecord(100, "New Author".encodeToByteArray()),
                ExthRecord(503, "Updated".encodeToByteArray()),
            ),
        )
        val sink = ByteArraySink()

        BookWriter().write(source, document, edits, sink)
        val saved = sink.toByteArray()
        val reparsed = parser.parse(ByteArraySource(saved))
        val oldTail = original.copyOfRange(document.layout.recordOffsets[1].toInt(), original.size)
        val newTail = saved.copyOfRange(reparsed.layout.recordOffsets[1].toInt(), saved.size)

        assertEquals(edits.title, reparsed.title)
        assertEquals(edits.locale, reparsed.locale)
        assertEquals(edits.exthRecords, reparsed.exthRecords)
        assertTrue(oldTail.contentEquals(newTail))
        assertTrue(BookValidator().validateSavedCopy(ByteArraySource(saved), edits).valid)
    }

    @Test
    fun writesKf8HybridAndDrmWithoutChangingTail() {
        listOf(
            buildBook(fileVersion = 8),
            buildBook(secondKf8Header = true),
            buildBook(encryption = 2),
        ).forEach { original ->
            val source = ByteArraySource(original)
            val document = parser.parse(source)
            val edits = document.currentEdits.copy(title = "Changed")
            val sink = ByteArraySink()

            BookWriter().write(source, document, edits, sink)

            val saved = sink.toByteArray()
            val reparsed = parser.parse(ByteArraySource(saved))
            val oldTail = original.copyOfRange(document.layout.recordOffsets[1].toInt(), original.size)
            val newTail = saved.copyOfRange(reparsed.layout.recordOffsets[1].toInt(), saved.size)
            assertEquals("Changed", reparsed.title)
            assertTrue(oldTail.contentEquals(newTail))
        }
    }

    @Test
    fun safeModeRejectsSizeChanges() {
        val source = ByteArraySource(buildBook())
        val document = parser.parse(source)
        val sink = ByteArraySink()

        assertFailsWith<BookFormatException> {
            BookWriter().write(source, document, document.currentEdits.copy(title = "different size"), sink, safeMode = true)
        }
    }

    @Test
    fun checkedArithmeticRejectsNegativeOrOverflowingSizes() {
        assertFailsWith<BookFormatException> { checkedAdd(1, -1, "test") }
        assertFailsWith<BookFormatException> { checkedAdd(Int.MAX_VALUE, 1, "test") }
    }

    @Test
    fun invalidUtf8MetadataOpensReadOnly() {
        val badTitle = parser.parse(ByteArraySource(buildBook(rawTitleBytes = byteArrayOf(0x54, 0xff.toByte()))))
        val badAuthor = parser.parse(
            ByteArraySource(buildBook(exth = listOf(ExthRecord(100, byteArrayOf(0xff.toByte()))))),
        )

        assertFalse(badTitle.capability.canEdit)
        assertFalse(badTitle.capability.canSave)
        assertFalse(badAuthor.capability.canSave)
        assertFailsWith<BookFormatException> {
            BookWriter().write(
                ByteArraySource(buildBook(rawTitleBytes = byteArrayOf(0x54, 0xff.toByte()))),
                badTitle,
                badTitle.currentEdits,
                ByteArraySink(),
            )
        }
    }

    @Test
    fun writerRejectsNulInTitle() {
        val source = ByteArraySource(buildBook())
        val document = parser.parse(source)

        assertFailsWith<BookFormatException> {
            BookWriter().write(source, document, document.currentEdits.copy(title = "Bad\u0000Title"), ByteArraySink())
        }
    }

    @Test
    fun booleanExthChecksAllBytesWithoutTruncation() {
        val wideTrue = ExthRecord(404, byteArrayOf(1, 0, 0, 0, 0, 0, 0, 0, 0))
        val wideFalse = ExthRecord(404, ByteArray(9))

        assertEquals(MetadataValue.BooleanValue(true), wideTrue.metadataValue(BookEncoding.UTF8))
        assertEquals(MetadataValue.BooleanValue(false), wideFalse.metadataValue(BookEncoding.UTF8))
    }
}

private class ByteArraySource(private val bytes: ByteArray) : RandomAccessSource {
    override val size: Long get() = bytes.size.toLong()
    override fun read(offset: Long, length: Int): ByteArray =
        bytes.copyOfRange(offset.toInt(), offset.toInt() + length)
}

private class ByteArraySink : BinarySink {
    private var bytes = ByteArray(0)
    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        this.bytes += bytes.copyOfRange(offset, offset + length)
    }
    fun toByteArray(): ByteArray = bytes
}

private fun buildBook(
    title: String = "Test Book",
    rawTitleBytes: ByteArray? = null,
    exth: List<ExthRecord> = listOf(ExthRecord(100, "Author".encodeToByteArray())),
    fileVersion: Int = 6,
    encryption: Int = 0,
    secondKf8Header: Boolean = false,
): ByteArray {
    val exthBytes = buildTestExth(exth)
    val titleBytes = rawTitleBytes ?: title.encodeToByteArray()
    val record0 = ByteArray(132 + exthBytes.size + titleBytes.size)
    record0[12] = (encryption ushr 8).toByte()
    record0[13] = encryption.toByte()
    "MOBI".encodeToByteArray().copyInto(record0, 16)
    record0.putU32(20, 116)
    record0.putU32(28, 65001)
    record0.putU32(36, fileVersion.toLong())
    record0.putU32(84, (132 + exthBytes.size).toLong())
    record0.putU32(88, titleBytes.size.toLong())
    record0.putU32(92, 9)
    record0.putU32(128, if (exth.isEmpty()) 0 else 0x40)
    exthBytes.copyInto(record0, 132)
    titleBytes.copyInto(record0, 132 + exthBytes.size)

    val record0Start = 78 + 2 * 8 + 2
    val tail = if (secondKf8Header) {
        ByteArray(64).also {
            "MOBI".encodeToByteArray().copyInto(it, 16)
            it.putU32(36, 8)
        }
    } else {
        "BOOK-CONTENT-MUST-NOT-CHANGE".encodeToByteArray()
    }
    val output = ByteArray(record0Start + record0.size + tail.size)
    "Test PDB".encodeToByteArray().copyInto(output, 0)
    output[76] = 0
    output[77] = 2
    output.putU32(78, record0Start.toLong())
    output.putU32(86, (record0Start + record0.size).toLong())
    record0.copyInto(output, record0Start)
    tail.copyInto(output, record0Start + record0.size)
    return output
}

private fun buildTestExth(records: List<ExthRecord>): ByteArray {
    if (records.isEmpty()) return ByteArray(0)
    val dataLength = records.sumOf { it.data.size + 8 }
    val padding = (4 - dataLength % 4) % 4
    val output = ByteArray(12 + dataLength + padding)
    "EXTH".encodeToByteArray().copyInto(output)
    output.putU32(4, output.size.toLong())
    output.putU32(8, records.size.toLong())
    var cursor = 12
    records.forEach {
        output.putU32(cursor, it.type.toLong())
        output.putU32(cursor + 4, (it.data.size + 8).toLong())
        it.data.copyInto(output, cursor + 8)
        cursor += it.data.size + 8
    }
    return output
}
