package com.mobimeta.desktop

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mobimeta.core.BookFormatException
import com.mobimeta.core.BookParser
import java.io.File

class DesktopController(
    private val strings: Strings,
    private val recentStore: RecentFiles = RecentFiles(),
    private val safeModeDefault: Boolean = false,
) {
    val sessions = mutableStateListOf<DocumentSession>()
    val recentFiles = mutableStateListOf<File>().apply { addAll(recentStore.load()) }
    var errorMessage by mutableStateOf<String?>(null)
    var infoMessage by mutableStateOf<String?>(null)
    var showExitPrompt by mutableStateOf(false)
    var homeFocusRequest by mutableStateOf(0)
    private val exitRiskQueue = ArrayDeque<DocumentSession>()
    private var pendingExit: (() -> Unit)? = null

    fun requestOpen(file: File) {
        try {
            if (!file.isFile) throw BookFormatException("File does not exist")
            if (file.extension.lowercase() !in setOf("mobi", "azw", "azw3")) {
                throw BookFormatException("Only .mobi, .azw, and .azw3 files are supported")
            }
            val canonical = file.canonicalFile
            sessions.firstOrNull { it.sourceFile == canonical }?.let {
                it.focusRequest++
                return
            }
            val document = BookParser().parse(FileSource(canonical))
            debugLog("Opened ${canonical.absolutePath}: ${document.format}, ${document.exthRecords.size} EXTH records")
            sessions += DocumentSession(canonical, document, safeModeDefault)
            recentFiles.clear()
            recentFiles.addAll(recentStore.add(canonical))
        } catch (error: Exception) {
            showError(error)
        }
    }

    fun removeRecent(file: File) {
        recentFiles.clear()
        recentFiles.addAll(recentStore.remove(file))
    }

    fun clearRecent() {
        recentFiles.clear()
        recentFiles.addAll(recentStore.clear())
    }

    fun requestClose(session: DocumentSession) {
        if (session.dirty) session.showClosePrompt = true else sessions.remove(session)
    }

    fun discardAndClose(session: DocumentSession) {
        session.showClosePrompt = false
        sessions.remove(session)
    }

    fun saveAndClose(session: DocumentSession) {
        session.showClosePrompt = false
        if (session.riskySave) {
            session.closeAfterSave = true
            session.pendingSave = PendingSave(session.outputFile, SafeBookSaver.snapshot(session.outputFile))
            session.showRiskPrompt = true
        } else if (save(session, session.outputFile)) {
            sessions.remove(session)
        }
    }

    fun requestSave(session: DocumentSession, target: File, snapshot: SafeBookSaver.TargetSnapshot = SafeBookSaver.snapshot(target)) {
        session.closeAfterSave = false
        if (session.riskySave) {
            session.pendingSave = PendingSave(target, snapshot)
            session.showRiskPrompt = true
        } else {
            save(session, target, snapshot)
        }
    }

    fun confirmRiskySave(session: DocumentSession) {
        val pending = session.pendingSave ?: return
        session.showRiskPrompt = false
        session.pendingSave = null
        val saved = save(session, pending.target, pending.snapshot)
        if (!saved) {
            cancelExitRiskSequence()
            return
        }
        if (session.closeAfterSave) {
            session.closeAfterSave = false
            sessions.remove(session)
        }
        if (exitRiskQueue.firstOrNull() == session) {
            exitRiskQueue.removeFirst()
            showNextExitRiskOrExit()
        }
    }

    fun cancelRiskySave(session: DocumentSession) {
        session.showRiskPrompt = false
        session.pendingSave = null
        session.closeAfterSave = false
        if (session in exitRiskQueue) cancelExitRiskSequence()
    }

    fun save(
        session: DocumentSession,
        target: File,
        snapshot: SafeBookSaver.TargetSnapshot = SafeBookSaver.snapshot(target),
    ): Boolean {
        val edits = try {
            session.editsOrNull() ?: throw BookFormatException("Invalid metadata values")
        } catch (error: Exception) {
            showSessionError(session, error)
            return false
        }
        return try {
            SafeBookSaver.save(session.sourceFile, session.document, edits, target, session.safeMode, snapshot)
            session.outputFile = target
            session.lastSavedCopy = target
            session.savedBaseline = edits
            session.infoMessage = "File saved:\n${target.absolutePath}"
            true
        } catch (error: Exception) {
            showSessionError(session, error)
            false
        }
    }

    fun requestExit(exit: () -> Unit) {
        if (sessions.any { it.dirty }) showExitPrompt = true else exit()
    }

    fun saveAllAndExit(exit: () -> Unit) {
        val dirty = sessions.filter { it.dirty }
        if (!dirty.filterNot { it.riskySave }.all { save(it, it.outputFile) }) return
        val risky = dirty.filter { it.riskySave && it.dirty }
        if (risky.isEmpty()) {
            showExitPrompt = false
            exit()
            return
        }
        showExitPrompt = false
        pendingExit = exit
        exitRiskQueue.clear()
        exitRiskQueue.addAll(risky)
        showNextExitRiskOrExit()
    }

    fun discardAllAndExit(exit: () -> Unit) {
        showExitPrompt = false
        exit()
    }

    fun clearMessages() {
        errorMessage = null
        infoMessage = null
    }

    fun showError(error: Exception) {
        errorMessage = error.message ?: error::class.simpleName ?: strings["error"]
    }

    private fun showSessionError(session: DocumentSession, error: Exception) {
        session.errorMessage = error.message ?: error::class.simpleName ?: strings["error"]
    }

    private fun showNextExitRiskOrExit() {
        val next = exitRiskQueue.firstOrNull()
        if (next == null) {
            pendingExit?.also { pendingExit = null }?.invoke()
            return
        }
        next.focusRequest++
        next.pendingSave = PendingSave(next.outputFile, SafeBookSaver.snapshot(next.outputFile))
        next.showRiskPrompt = true
    }

    private fun cancelExitRiskSequence() {
        exitRiskQueue.clear()
        pendingExit = null
    }
}
