package com.mobimeta.desktop

import com.mobimeta.core.BinarySink
import com.mobimeta.core.BookDocument
import com.mobimeta.core.BookEdits
import com.mobimeta.core.BookFormatException
import com.mobimeta.core.BookParser
import com.mobimeta.core.BookValidator
import com.mobimeta.core.BookWriter
import com.mobimeta.core.RandomAccessSource
import com.mobimeta.core.recordOffsetsForPlatform
import com.mobimeta.core.sourceSizeForPlatform
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

class FileSource(val file: File) : RandomAccessSource {
    override val size: Long get() = file.length()

    override fun read(offset: Long, length: Int): ByteArray {
        val output = ByteArray(length)
        RandomAccessFile(file, "r").use { input ->
            input.seek(offset)
            input.readFully(output)
        }
        return output
    }

    override fun readMany(offsets: List<Long>, length: Int): List<ByteArray> =
        RandomAccessFile(file, "r").use { input ->
            offsets.map { offset ->
                ByteArray(length).also {
                    input.seek(offset)
                    input.readFully(it)
                }
            }
        }
}

object SafeBookSaver {
    data class TargetSnapshot(
        val canonicalPath: String,
        val existed: Boolean,
        val length: Long,
        val lastModified: Long,
    )

    fun snapshot(target: File): TargetSnapshot = TargetSnapshot(
        canonicalPath = target.canonicalPath,
        existed = target.exists(),
        length = if (target.exists()) target.length() else -1,
        lastModified = if (target.exists()) target.lastModified() else -1,
    )

    fun defaultTarget(source: File): File {
        val dot = source.name.lastIndexOf('.')
        val base = if (dot > 0) source.name.substring(0, dot) else source.name
        val extension = if (dot > 0) source.name.substring(dot) else ""
        var index = 1
        while (true) {
            val suffix = if (index == 1) "_new" else "_new_$index"
            val candidate = File(source.parentFile, "$base$suffix$extension")
            if (!candidate.exists()) return candidate
            index++
        }
    }

    fun save(
        sourceFile: File,
        document: BookDocument,
        edits: BookEdits,
        target: File,
        safeMode: Boolean,
        targetSnapshot: TargetSnapshot = snapshot(target),
    ) {
        debugLog("Saving metadata copy: ${sourceFile.absolutePath} -> ${target.absolutePath}")
        if (sourceFile.canonicalFile == target.canonicalFile) {
            throw BookFormatException("Overwriting the source file is disabled in this release.")
        }
        if (target.canonicalPath != targetSnapshot.canonicalPath) throw BookFormatException("Target path changed")
        val parent = target.absoluteFile.parentFile ?: throw BookFormatException("Target folder is invalid")
        if (!parent.exists() || !parent.isDirectory) throw BookFormatException("Target folder does not exist")
        val temp = Files.createTempFile(parent.toPath(), ".remeta-", ".tmp").toFile()
        val source = FileSource(sourceFile)
        try {
            FileOutputStream(temp).use { output ->
                BookWriter().write(source, document, edits, object : BinarySink {
                    override fun write(bytes: ByteArray, offset: Int, length: Int) {
                        output.write(bytes, offset, length)
                    }
                }, safeMode)
                output.fd.sync()
            }
            val validation = BookValidator(BookParser()).validateSavedCopy(FileSource(temp), edits)
            if (!validation.valid) throw BookFormatException(validation.errors.joinToString("; "))
            verifyTailUnchanged(sourceFile, temp, document)
            verifyTargetUnchanged(target, targetSnapshot)
            try {
                val options = if (targetSnapshot.existed) {
                    arrayOf(StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } else {
                    arrayOf(StandardCopyOption.ATOMIC_MOVE)
                }
                Files.move(temp.toPath(), target.toPath(), *options)
            } catch (_: AtomicMoveNotSupportedException) {
                verifyTargetUnchanged(target, targetSnapshot)
                if (targetSnapshot.existed) {
                    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                } else {
                    Files.move(temp.toPath(), target.toPath())
                }
            }
            debugLog("Validated and saved metadata copy: ${target.absolutePath}")
        } finally {
            Files.deleteIfExists(temp.toPath())
        }
    }

    private fun verifyTargetUnchanged(target: File, snapshot: TargetSnapshot) {
        val exists = target.exists()
        if (exists != snapshot.existed ||
            (exists && (target.length() != snapshot.length || target.lastModified() != snapshot.lastModified))
        ) {
            throw BookFormatException("Target file changed after overwrite confirmation")
        }
    }

    private fun verifyTailUnchanged(source: File, saved: File, original: BookDocument) {
        val savedDocument = BookParser().parse(FileSource(saved))
        val oldTail = original.headerInfo.recordCount.let { originalRecord1Offset(original) }
        val newTail = originalRecord1Offset(savedDocument)
        if (sha256(source, oldTail) != sha256(saved, newTail)) {
            throw BookFormatException("Content records changed during save validation")
        }
    }

    private fun originalRecord1Offset(document: BookDocument): Long =
        document.recordOffsetsForPlatform().getOrElse(1) { document.sourceSizeForPlatform() }

    private fun sha256(file: File, offset: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        RandomAccessFile(file, "r").use { input ->
            input.seek(offset)
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

internal fun debugLog(message: String) {
    if (java.lang.Boolean.getBoolean("remeta.debug")) println("[ReMeta] $message")
}
