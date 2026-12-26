package com.mobimeta.desktop

import com.mobimeta.core.BookEncoding
import com.mobimeta.core.BookParser
import com.mobimeta.core.ExthRecord
import com.mobimeta.core.RandomAccessSource
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DocumentSessionTest {
    @Test
    fun fourByteBooleanExthPreservesWidthAndStartsClean() {
        val bytes = buildTestBook(
            encoding = BookEncoding.UTF8.mobiCode,
            exth = listOf(ExthRecord(404, byteArrayOf(0, 0, 0, 0))),
        )
        val document = BookParser().parse(InMemorySource(bytes))
        val session = DocumentSession(File("sample.azw3"), document)

        assertFalse(session.dirty)
        assertContentEquals(byteArrayOf(0, 0, 0, 0), session.editsOrNull()!!.exthRecords.single().data)

        session.records.single().booleanValue = true
        assertTrue(session.dirty)
        assertContentEquals(byteArrayOf(0, 0, 0, 1), session.editsOrNull()!!.exthRecords.single().data)
    }

    @Test
    fun invalidCp1252TextDoesNotCrashDirtyCheck() {
        val bytes = buildTestBook(
            encoding = BookEncoding.CP1252.mobiCode,
            exth = listOf(ExthRecord(100, "Author".encodeToByteArray())),
        )
        val document = BookParser().parse(InMemorySource(bytes))
        val session = DocumentSession(File("sample.mobi"), document)

        assertFalse(session.dirty)
        session.records.single().textValue = "中文作者"
        assertNull(session.editsOrNull())
        assertTrue(session.dirty)
    }

    @Test
    fun unsupportedEncodingSessionIsNotDirtyAndDoesNotThrow() {
        val bytes = buildTestBook(
            encoding = 99999,
            exth = listOf(ExthRecord(100, "Author".encodeToByteArray())),
        )
        val document = BookParser().parse(InMemorySource(bytes))
        val session = DocumentSession(File("sample.mobi"), document)

        assertEquals(BookEncoding.UNSUPPORTED, document.characterEncoding)
        assertFalse(document.capability.canEdit)
        assertFalse(document.capability.canSave)
        assertNull(session.editsOrNull())
        assertFalse(session.dirty)
    }

    @Test
    fun sourceChangedSinceOpenDetectsReplacement() {
        val directory = java.nio.file.Files.createTempDirectory("remeta-session").toFile()
        try {
            val source = File(directory, "sample.mobi")
            source.writeBytes(buildTestBook(BookEncoding.UTF8.mobiCode, emptyList()))
            val document = BookParser().parse(InMemorySource(source.readBytes()))
            val session = DocumentSession(source, document)

            assertFalse(session.sourceChangedSinceOpen())

            source.appendBytes(byteArrayOf(1))
            assertTrue(session.sourceChangedSinceOpen())
        } finally {
            directory.deleteRecursively()
        }
    }

    private class InMemorySource(private val bytes: ByteArray) : RandomAccessSource {
        override val size: Long get() = bytes.size.toLong()
        override fun read(offset: Long, length: Int): ByteArray =
            bytes.copyOfRange(offset.toInt(), offset.toInt() + length)
    }

    private fun buildTestBook(encoding: Int, exth: List<ExthRecord>): ByteArray {
        val exthBytes = buildExth(exth)
        val titleBytes = "Test".encodeToByteArray()
        val record0 = ByteArray(132 + exthBytes.size + titleBytes.size)
        "MOBI".encodeToByteArray().copyInto(record0, 16)
        putU32(record0, 20, 116)
        putU32(record0, 28, encoding.toLong())
        putU32(record0, 36, 8)
        putU32(record0, 84, (132 + exthBytes.size).toLong())
        putU32(record0, 88, titleBytes.size.toLong())
        putU32(record0, 92, 9)
        putU32(record0, 128, if (exth.isEmpty()) 0 else 0x40)
        exthBytes.copyInto(record0, 132)
        titleBytes.copyInto(record0, 132 + exthBytes.size)

        val record0Start = 78 + 2 * 8 + 2
        val tail = "TAIL".encodeToByteArray()
        val output = ByteArray(record0Start + record0.size + tail.size)
        "Test PDB".encodeToByteArray().copyInto(output, 0)
        output[76] = 0
        output[77] = 2
        putU32(output, 78, record0Start.toLong())
        putU32(output, 86, (record0Start + record0.size).toLong())
        record0.copyInto(output, record0Start)
        tail.copyInto(output, record0Start + record0.size)
        return output
    }

    private fun buildExth(records: List<ExthRecord>): ByteArray {
        if (records.isEmpty()) return ByteArray(0)
        val dataLength = records.sumOf { it.data.size + 8 }
        val padding = (4 - dataLength % 4) % 4
        val output = ByteArray(12 + dataLength + padding)
        "EXTH".encodeToByteArray().copyInto(output)
        putU32(output, 4, output.size.toLong())
        putU32(output, 8, records.size.toLong())
        var cursor = 12
        records.forEach {
            putU32(output, cursor, it.type.toLong())
            putU32(output, cursor + 4, (it.data.size + 8).toLong())
            it.data.copyInto(output, cursor + 8)
            cursor += it.data.size + 8
        }
        return output
    }

    private fun putU32(target: ByteArray, offset: Int, value: Long) {
        target[offset] = (value ushr 24).toByte()
        target[offset + 1] = (value ushr 16).toByte()
        target[offset + 2] = (value ushr 8).toByte()
        target[offset + 3] = value.toByte()
    }
}
