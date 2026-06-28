package com.mobimeta.desktop

import java.io.File
import java.util.prefs.Preferences

class RecentFiles(
    private val preferences: Preferences = Preferences.userRoot().node("com.remeta.desktop"),
) {

    fun load(): List<File> = (0 until MAX_RECENT)
        .mapNotNull { preferences.get("recent.$it", null) }
        .map(::File)
        .filter { it.isFile }
        .distinctBy { it.absolutePath.lowercase() }
        .take(MAX_RECENT)

    fun add(file: File): List<File> {
        val files = (listOf(file.canonicalFile) + load())
            .distinctBy { it.absolutePath.lowercase() }
            .take(MAX_RECENT)
        return save(files)
    }

    fun remove(file: File): List<File> =
        save(load().filterNot { it.absolutePath.equals(file.absolutePath, ignoreCase = true) })

    fun clear(): List<File> = save(emptyList())

    private fun save(files: List<File>): List<File> {
        (0 until MAX_RECENT).forEach { preferences.remove("recent.$it") }
        files.forEachIndexed { index, recent -> preferences.put("recent.$index", recent.absolutePath) }
        return files
    }

    companion object {
        private const val MAX_RECENT = 10
    }
}
