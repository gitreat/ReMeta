package com.mobimeta.core

interface RandomAccessSource {
    val size: Long
    fun read(offset: Long, length: Int): ByteArray
    fun readMany(offsets: List<Long>, length: Int): List<ByteArray> = offsets.map { read(it, length) }
}

interface BinarySink {
    fun write(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size)
}

class BookFormatException(message: String) : Exception(message)

internal fun RandomAccessSource.readChecked(offset: Long, length: Int, label: String): ByteArray {
    if (offset < 0 || length < 0 || offset > size || length.toLong() > size - offset) {
        throw BookFormatException("$label is outside the file")
    }
    return read(offset, length).also {
        if (it.size != length) throw BookFormatException("$label is truncated")
    }
}

internal fun ByteArray.u16(offset: Int): Int {
    requireRange(offset, 2)
    return ((this[offset].toInt() and 0xff) shl 8) or (this[offset + 1].toInt() and 0xff)
}

internal fun ByteArray.u32(offset: Int): Long {
    requireRange(offset, 4)
    return ((this[offset].toLong() and 0xff) shl 24) or
        ((this[offset + 1].toLong() and 0xff) shl 16) or
        ((this[offset + 2].toLong() and 0xff) shl 8) or
        (this[offset + 3].toLong() and 0xff)
}

internal fun ByteArray.putU32(offset: Int, value: Long) {
    require(value in 0..0xffff_ffffL)
    requireRange(offset, 4)
    this[offset] = (value ushr 24).toByte()
    this[offset + 1] = (value ushr 16).toByte()
    this[offset + 2] = (value ushr 8).toByte()
    this[offset + 3] = value.toByte()
}

internal fun ByteArray.requireRange(offset: Int, length: Int) {
    if (offset < 0 || length < 0 || offset > size || length > size - offset) {
        throw BookFormatException("Invalid binary range")
    }
}

internal fun ByteArray.ascii(offset: Int, length: Int): String {
    requireRange(offset, length)
    return buildString(length) {
        repeat(length) { append(this@ascii[offset + it].toInt().and(0xff).toChar()) }
    }
}

internal fun ByteArray.decodeCString(encoding: BookEncoding): String {
    val end = indexOf(0).let { if (it == -1) size else it }
    val data = copyOfRange(0, end)
    return when (encoding) {
        BookEncoding.UTF8 -> data.decodeToString()
        BookEncoding.CP1252 -> decodeCp1252(data)
        BookEncoding.UNSUPPORTED -> data.decodeToString()
    }
}

internal fun String.encodeBook(encoding: BookEncoding): ByteArray = when (encoding) {
    BookEncoding.UTF8 -> encodeToByteArray()
    BookEncoding.CP1252 -> encodeCp1252(this)
    BookEncoding.UNSUPPORTED -> throw BookFormatException("Unsupported character encoding")
}

fun BookEncoding.decodeMetadata(bytes: ByteArray): String = bytes.decodeCString(this)

/**
 * True when [bytes] (up to the first NUL, matching [decodeCString]) decode
 * without loss under this encoding. Saving a book whose title or text EXTH
 * records are not valid UTF-8 would silently rewrite those bytes with the
 * U+FFFD replacement character, so such books are opened read-only.
 */
internal fun BookEncoding.isLosslesslyDecodable(bytes: ByteArray): Boolean {
    if (this != BookEncoding.UTF8) return true
    val end = bytes.indexOf(0).let { if (it == -1) bytes.size else it }
    return try {
        bytes.decodeToString(0, end, throwOnInvalidSequence = true)
        true
    } catch (_: Exception) {
        false
    }
}

fun BookEncoding.encodeMetadata(value: String): ByteArray = value.encodeBook(this)

private fun decodeCp1252(bytes: ByteArray): String = buildString(bytes.size) {
    for (byte in bytes) {
        val value = byte.toInt() and 0xff
        append(CP1252_DECODE[value] ?: value.toChar())
    }
}

private fun encodeCp1252(value: String): ByteArray {
    val output = ByteArray(value.length)
    value.forEachIndexed { index, char ->
        val mapped = CP1252_ENCODE[char] ?: char.code.takeIf { it <= 0xff }
            ?: throw BookFormatException("Character '$char' cannot be encoded as CP1252")
        output[index] = mapped.toByte()
    }
    return output
}

private val CP1252_DECODE = mapOf(
    0x80 to '\u20ac', 0x82 to '\u201a', 0x83 to '\u0192', 0x84 to '\u201e',
    0x85 to '\u2026', 0x86 to '\u2020', 0x87 to '\u2021', 0x88 to '\u02c6',
    0x89 to '\u2030', 0x8a to '\u0160', 0x8b to '\u2039', 0x8c to '\u0152',
    0x8e to '\u017d', 0x91 to '\u2018', 0x92 to '\u2019', 0x93 to '\u201c',
    0x94 to '\u201d', 0x95 to '\u2022', 0x96 to '\u2013', 0x97 to '\u2014',
    0x98 to '\u02dc', 0x99 to '\u2122', 0x9a to '\u0161', 0x9b to '\u203a',
    0x9c to '\u0153', 0x9e to '\u017e', 0x9f to '\u0178',
)
private val CP1252_ENCODE = CP1252_DECODE.entries.associate { (key, value) -> value to key }
