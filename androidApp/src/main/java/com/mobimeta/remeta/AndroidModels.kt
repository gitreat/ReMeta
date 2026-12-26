package com.mobimeta.remeta

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mobimeta.core.BOOLEAN_EXTH_TYPE
import com.mobimeta.core.BinarySink
import com.mobimeta.core.BookDocument
import com.mobimeta.core.BookEdits
import com.mobimeta.core.BookFormatException
import com.mobimeta.core.BookParser
import com.mobimeta.core.BookValidator
import com.mobimeta.core.BookWriter
import com.mobimeta.core.ExthRecord
import com.mobimeta.core.MetadataValue
import com.mobimeta.core.RandomAccessSource
import com.mobimeta.core.currentEdits
import com.mobimeta.core.encodeMetadata
import com.mobimeta.core.recordOffsetsForPlatform
import com.mobimeta.core.sourceSizeForPlatform
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

data class AndroidBookRef(val uri: String, val name: String)

data class OpenedAndroidBook(
    val ref: AndroidBookRef,
    val cacheFile: File,
    val document: BookDocument,
)

class AndroidFileSource(val file: File) : RandomAccessSource {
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

class AndroidBookRepository(private val context: Context) {
    private val resolver = context.contentResolver
    private val recentStore = AndroidRecentBooks(context)

    fun recentBooks(): List<AndroidBookRef> = recentStore.load()

    fun removeRecent(ref: AndroidBookRef): List<AndroidBookRef> = recentStore.remove(ref)

    fun clearRecent(): List<AndroidBookRef> = recentStore.clear()

    fun open(uri: Uri): OpenedAndroidBook {
        val name = displayName(uri)
        requireSupportedBookName(name)
        runCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val directory = File(context.cacheDir, "opened-books").apply { mkdirs() }
        val cacheFile = File(directory, internalBookFilename(name))
        try {
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(cacheFile).use(input::copyTo)
            } ?: throw BookFormatException("File does not exist")
            val document = BookParser().parse(AndroidFileSource(cacheFile))
            val ref = AndroidBookRef(uri.toString(), name)
            recentStore.add(ref)
            return OpenedAndroidBook(ref, cacheFile, document)
        } catch (error: Exception) {
            cacheFile.delete()
            throw error
        }
    }

    fun saveCopy(session: AndroidDocumentSession, destination: Uri) {
        val edits = session.editsOrNull() ?: throw BookFormatException("Invalid metadata values")
        val directory = File(context.cacheDir, "saved-books").apply { mkdirs() }
        val output = File(directory, internalBookFilename(session.source.name))
        try {
            AndroidSafeBookSaver.save(session.cacheFile, session.document, edits, output, session.safeMode)
            resolver.openOutputStream(destination, "wt")?.use { sink ->
                output.inputStream().use { it.copyTo(sink) }
            } ?: throw BookFormatException("Target folder is invalid")
            session.savedBaseline = edits
            session.infoMessage = "File saved:\n${displayName(destination)}"
        } finally {
            output.delete()
        }
    }

    fun suggestedCopyName(name: String): String = suggestedCopyNameFor(name)

    private fun displayName(uri: Uri): String {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) return cursor.getString(index)
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "book.azw3"
    }
}

class AndroidRecentBooks(context: Context) {
    private val preferences = context.getSharedPreferences("recent-books", Context.MODE_PRIVATE)

    fun load(): List<AndroidBookRef> {
        val raw = preferences.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                repeat(array.length()) { index ->
                    val item = array.getJSONObject(index)
                    add(AndroidBookRef(item.getString("uri"), item.getString("name")))
                }
            }.distinctBy { it.uri }.take(MAX_RECENT)
        }.getOrDefault(emptyList())
    }

    fun add(ref: AndroidBookRef): List<AndroidBookRef> =
        save((listOf(ref) + load()).distinctBy { it.uri }.take(MAX_RECENT))

    fun remove(ref: AndroidBookRef): List<AndroidBookRef> = save(load().filterNot { it.uri == ref.uri })

    fun clear(): List<AndroidBookRef> = save(emptyList())

    private fun save(items: List<AndroidBookRef>): List<AndroidBookRef> {
        val array = JSONArray()
        items.forEach { array.put(JSONObject().put("uri", it.uri).put("name", it.name)) }
        preferences.edit().putString(KEY, array.toString()).apply()
        return items
    }

    companion object {
        private const val KEY = "recent.books"
        private const val MAX_RECENT = 10
    }
}

object AndroidSafeBookSaver {
    fun save(sourceFile: File, document: BookDocument, edits: BookEdits, output: File, safeMode: Boolean) {
        val source = AndroidFileSource(sourceFile)
        FileOutputStream(output).use { sink ->
            BookWriter().write(source, document, edits, object : BinarySink {
                override fun write(bytes: ByteArray, offset: Int, length: Int) {
                    sink.write(bytes, offset, length)
                }
            }, safeMode)
            sink.fd.sync()
        }
        val validation = BookValidator(BookParser()).validateSavedCopy(AndroidFileSource(output), edits)
        if (!validation.valid) throw BookFormatException(validation.errors.joinToString("; "))
        verifyTailUnchanged(sourceFile, output, document)
    }

    private fun verifyTailUnchanged(source: File, saved: File, original: BookDocument) {
        val savedDocument = BookParser().parse(AndroidFileSource(saved))
        val oldTail = original.recordOffsetsForPlatform().getOrElse(1) { original.sourceSizeForPlatform() }
        val newTail = savedDocument.recordOffsetsForPlatform().getOrElse(1) { savedDocument.sourceSizeForPlatform() }
        if (!sha256(source, oldTail).contentEquals(sha256(saved, newTail))) {
            throw BookFormatException("Content records changed during save validation")
        }
    }

    private fun sha256(file: File, offset: Long): ByteArray {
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
        return digest.digest()
    }
}

class AndroidDocumentSession(opened: OpenedAndroidBook) {
    val source: AndroidBookRef = opened.ref
    val cacheFile: File = opened.cacheFile
    val document: BookDocument = opened.document
    var title by mutableStateOf(document.title)
    val records = mutableStateListOf<AndroidEditableExthRecord>().apply {
        addAll(document.exthRecords.map { AndroidEditableExthRecord.from(it, document) })
    }
    var safeMode by mutableStateOf(false)
    var savedBaseline by mutableStateOf(document.currentEdits)
    var selectedRecord by mutableStateOf<Int?>(null)
    var showHeaderInfo by mutableStateOf(false)
    var showAddDialog by mutableStateOf(false)
    var rawRecordIndex by mutableStateOf<Int?>(null)
    var errorMessage by mutableStateOf<String?>(null)
    var infoMessage by mutableStateOf<String?>(null)

    val riskySave: Boolean
        get() = document.format.name == "HYBRID" || document.headerInfo.encryptionType != 0

    val dirty: Boolean
        get() = if (!document.capability.canSave) false else editsOrNull()?.let { it != savedBaseline } ?: true

    fun editsOrNull(): BookEdits? = try {
        BookEdits(
            title = title,
            locale = document.locale,
            inputLanguage = document.inputLanguage,
            outputLanguage = document.outputLanguage,
            exthRecords = records.map { it.toRecord(document) },
        )
    } catch (_: BookFormatException) {
        null
    }
}

class AndroidEditableExthRecord private constructor(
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

    val typeLabel: String get() = description?.let { "$type ($it)" } ?: type.toString()

    val rawPreview: String
        get() {
            val shown = rawValue.take(48).joinToString(", ") { (it.toInt() and 0xff).toString() }
            return if (rawValue.size <= 48) "{ $shown }" else "{ $shown, ... } (${rawValue.size} bytes)"
        }

    fun toRecord(document: BookDocument): ExthRecord = when (kind) {
        Kind.TEXT -> ExthRecord(type, document.characterEncoding.encodeMetadata(textValue))
        Kind.BOOLEAN -> ExthRecord(type, encodeBoolean(booleanValue, booleanWidth))
        Kind.RAW -> ExthRecord(type, rawValue.copyOf())
    }

    companion object {
        fun from(record: ExthRecord, document: BookDocument): AndroidEditableExthRecord =
            when (val value = record.metadataValue(document.characterEncoding)) {
                is MetadataValue.Text -> AndroidEditableExthRecord(
                    record.type, record.description, Kind.TEXT, textValue = value.value,
                )
                is MetadataValue.BooleanValue -> AndroidEditableExthRecord(
                    BOOLEAN_EXTH_TYPE,
                    record.description,
                    Kind.BOOLEAN,
                    booleanValue = value.value,
                    booleanWidth = record.data.size.coerceAtLeast(1),
                )
                is MetadataValue.RawBytes -> AndroidEditableExthRecord(
                    record.type, null, Kind.RAW, rawValue = value.value,
                )
            }

        fun newText(type: Int, description: String, value: String): AndroidEditableExthRecord =
            if (type == BOOLEAN_EXTH_TYPE) {
                AndroidEditableExthRecord(
                    type, description, Kind.BOOLEAN,
                    booleanValue = value.trim().lowercase() in setOf("1", "true", "on", "yes"),
                )
            } else {
                AndroidEditableExthRecord(type, description, Kind.TEXT, textValue = value)
            }

        private fun encodeBoolean(value: Boolean, width: Int): ByteArray =
            ByteArray(width.coerceAtLeast(1)).also {
                if (value) it[it.lastIndex] = 1
            }
    }
}

internal fun requireSupportedBookName(name: String) {
    if (name.substringAfterLast('.', "").lowercase() !in SUPPORTED_BOOK_EXTENSIONS) {
        throw BookFormatException("Only .mobi, .azw, and .azw3 files are supported")
    }
}

internal fun internalBookFilename(name: String): String =
    "${UUID.randomUUID().toString().replace("-", "").take(16)}.${bookExtension(name)}"

internal fun suggestedCopyNameFor(name: String, maxBytes: Int = MAX_SUGGESTED_FILENAME_BYTES): String {
    val dot = name.lastIndexOf('.')
    val base = if (dot > 0) name.substring(0, dot) else name
    val extension = if (dot > 0) name.substring(dot) else ""
    val suffix = "_new$extension"
    val suffixBytes = suffix.toByteArray(Charsets.UTF_8).size
    val available = (maxBytes - suffixBytes).coerceAtLeast(0)
    return truncateUtf8(base, available) + suffix
}

internal fun truncateUtf8(value: String, maxBytes: Int): String {
    if (maxBytes <= 0) return ""
    val output = StringBuilder()
    var bytes = 0
    var index = 0
    while (index < value.length) {
        val codePoint = value.codePointAt(index)
        val character = String(Character.toChars(codePoint))
        val characterBytes = character.toByteArray(Charsets.UTF_8).size
        if (bytes + characterBytes > maxBytes) break
        output.append(character)
        bytes += characterBytes
        index += Character.charCount(codePoint)
    }
    return output.toString()
}

private fun bookExtension(name: String): String =
    name.substringAfterLast('.', "").lowercase().takeIf { it in SUPPORTED_BOOK_EXTENSIONS } ?: "azw3"

private val SUPPORTED_BOOK_EXTENSIONS = setOf("mobi", "azw", "azw3")
private const val MAX_SUGGESTED_FILENAME_BYTES = 240

internal fun isAsinType(type: Int): Boolean = type == 113 || type == 504

enum class UiLanguage { CHINESE, ENGLISH }
enum class ThemeMode { SYSTEM, LIGHT, DARK }

class AndroidAppSettings(context: Context) {
    private val preferences = context.getSharedPreferences("app-settings", Context.MODE_PRIVATE)

    var language by mutableStateOf(
        enumValue(preferences.getString("language", null), defaultLanguage()),
    )
        private set
    var themeMode by mutableStateOf(enumValue(preferences.getString("themeMode", null), ThemeMode.SYSTEM))
        private set
    var buttonArgb by mutableStateOf(preferences.getInt("buttonArgb", DEFAULT_BUTTON_ARGB))
        private set
    var accentArgb by mutableStateOf(preferences.getInt("accentArgb", DEFAULT_ACCENT_ARGB))
        private set
    var textScale by mutableStateOf(preferences.getFloat("textScale", 1f).coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE))
        private set

    fun updateLanguage(value: UiLanguage) {
        language = value
        preferences.edit().putString("language", value.name).apply()
    }

    fun updateThemeMode(value: ThemeMode) {
        themeMode = value
        preferences.edit().putString("themeMode", value.name).apply()
    }

    fun updateButtonArgb(value: Int) {
        buttonArgb = value or 0xff000000.toInt()
        preferences.edit().putInt("buttonArgb", buttonArgb).apply()
    }

    fun updateAccentArgb(value: Int) {
        accentArgb = value or 0xff000000.toInt()
        preferences.edit().putInt("accentArgb", accentArgb).apply()
    }

    fun updateTextScale(value: Float) {
        textScale = value.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
        preferences.edit().putFloat("textScale", textScale).apply()
    }

    companion object {
        const val MIN_TEXT_SCALE = 0.8f
        const val MAX_TEXT_SCALE = 1.5f
        const val DEFAULT_BUTTON_ARGB = 0xff5f6368.toInt()
        const val DEFAULT_ACCENT_ARGB = 0xff1967d2.toInt()

        private fun defaultLanguage(): UiLanguage =
            if (Locale.getDefault().language.startsWith("zh")) UiLanguage.CHINESE else UiLanguage.ENGLISH

        private inline fun <reified T : Enum<T>> enumValue(value: String?, fallback: T): T =
            enumValues<T>().firstOrNull { it.name == value } ?: fallback
    }
}
