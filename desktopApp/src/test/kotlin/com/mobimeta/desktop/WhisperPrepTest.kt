package com.mobimeta.desktop

import com.mobimeta.core.BookParser
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WhisperPrepTest {
    @Test
    fun usageErrorsReturnExitCode2() {
        val errors = mutableListOf<String>()

        assertEquals(2, WhisperPrepMain.run(emptyArray(), { null }, {}, errors::add))
        assertEquals(
            2,
            WhisperPrepMain.run(arrayOf("/no/such/input", "/no/such/output"), { null }, {}, errors::add),
        )
        assertTrue(errors.isNotEmpty())
    }

    @Test
    fun endOfInputStopsWithoutWriting() {
        val input = Files.createTempDirectory("remeta-whisper-in").toFile()
        val output = Files.createTempDirectory("remeta-whisper-out").toFile()
        try {
            File(input, "a.mobi").writeBytes(buildBook())
            File(input, "b.mobi").writeBytes(buildBook())
            val messages = mutableListOf<String>()

            val failures = WhisperPrepRunner(input, output, input = { null }, output = messages::add).run()

            assertEquals(1, failures)
            assertFalse(File(output, "a.mobi").exists())
            assertFalse(File(output, "b.mobi").exists())
        } finally {
            input.deleteRecursively()
            output.deleteRecursively()
        }
    }

    @Test
    fun enteredAsinIsWrittenWithEbok() {
        val input = Files.createTempDirectory("remeta-whisper-in").toFile()
        val output = Files.createTempDirectory("remeta-whisper-out").toFile()
        try {
            File(input, "book.azw3").writeBytes(buildBook())
            val messages = mutableListOf<String>()

            val failures = WhisperPrepRunner(input, output, input = { "B012345678" }, output = messages::add).run()

            assertEquals(0, failures)
            val saved = File(output, "book.azw3")
            assertTrue(saved.isFile)
            val document = BookParser().parse(FileSource(saved))
            val records = document.exthRecords.associate { it.type to it.data.decodeToString() }
            assertEquals("B012345678", records[113])
            assertEquals("EBOK", records[501])
        } finally {
            input.deleteRecursively()
            output.deleteRecursively()
        }
    }

    @Test
    fun unreadableInputDirectoryIsAFailure() {
        val notADirectory = Files.createTempFile("remeta-whisper", ".tmp").toFile()
        val output = Files.createTempDirectory("remeta-whisper-out").toFile()
        try {
            val failures = WhisperPrepRunner(notADirectory, output, input = { "" }, output = {}).run()

            assertEquals(1, failures)
        } finally {
            notADirectory.delete()
            output.deleteRecursively()
        }
    }

    private fun buildBook(): ByteArray {
        val titleBytes = "Test".encodeToByteArray()
        val record0 = ByteArray(132 + titleBytes.size)
        "MOBI".encodeToByteArray().copyInto(record0, 16)
        putU32(record0, 20, 116)
        putU32(record0, 28, 65001)
        putU32(record0, 36, 6)
        putU32(record0, 84, 132)
        putU32(record0, 88, titleBytes.size.toLong())
        putU32(record0, 92, 9)
        titleBytes.copyInto(record0, 132)

        val record0Start = 78 + 2 * 8 + 2
        val tail = "TAIL".encodeToByteArray()
        val output = ByteArray(record0Start + record0.size + tail.size)
        "Test PDB".encodeToByteArray().copyInto(output, 0)
        output[77] = 2
        putU32(output, 78, record0Start.toLong())
        putU32(output, 86, (record0Start + record0.size).toLong())
        record0.copyInto(output, record0Start)
        tail.copyInto(output, record0Start + record0.size)
        return output
    }

    private fun putU32(target: ByteArray, offset: Int, value: Long) {
        target[offset] = (value ushr 24).toByte()
        target[offset + 1] = (value ushr 16).toByte()
        target[offset + 2] = (value ushr 8).toByte()
        target[offset + 3] = value.toByte()
    }
}
