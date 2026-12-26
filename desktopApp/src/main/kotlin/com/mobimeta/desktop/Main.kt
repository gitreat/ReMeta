package com.mobimeta.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.mobimeta.core.KNOWN_EXTH_TYPES
import java.awt.EventQueue
import java.awt.FileDialog
import java.io.File
import java.net.URI
import java.nio.file.Paths
import javax.swing.JOptionPane

fun main(args: Array<String>) {
    val safeMode = args.any { it == "-s" }
    if (args.any { it == "-d" }) System.setProperty("remeta.debug", "true")
    val fileArguments = args.filterNot { it.startsWith("-") }
    val coordinator = SingleInstanceCoordinator()
    // Forward absolute paths: the running instance has a different working
    // directory, so a relative path would resolve against the wrong folder.
    val forwardArguments = fileArguments.map {
        SingleInstanceCoordinator.encodeOpenMessage(File(it).absolutePath, safeMode)
    }
    if (coordinator.forwardIfRunning(forwardArguments)) {
        coordinator.close()
        return
    }

    application {
        val settings = remember { AppSettings() }
        val strings = remember { Strings { settings.language } }
        val controller = remember { DesktopController(strings, safeModeDefault = safeMode) }
        val appIcon = painterResource("logo.png")

        // Start listening as soon as the controller exists, not when the
        // window's LaunchedEffect runs, so a second launch during startup
        // can hand its files over instead of losing them.
        DisposableEffect(Unit) {
            coordinator.start { message ->
                EventQueue.invokeLater {
                    if (message == SingleInstanceCoordinator.FOCUS_MESSAGE) {
                        controller.homeFocusRequest++
                    } else {
                        val open = SingleInstanceCoordinator.decodeOpenMessage(message)
                        controller.requestOpen(File(open.path), open.safeMode)
                    }
                }
            }
            onDispose { coordinator.close() }
        }

        Window(
            title = strings["appName"],
            icon = appIcon,
            onCloseRequest = { controller.requestExit(::exitApplication) },
        ) {
            val settingsState = remember { WindowSettingsState() }
            ApplyWindowTheme(window, settings)
            LaunchedEffect(Unit) {
                fileArguments.forEach { controller.requestOpen(File(it)) }
            }
            LaunchedEffect(controller.homeFocusRequest) {
                window.isVisible = true
                window.toFront()
            }
            ReMetaTheme(settings) {
                Column(Modifier.fillMaxSize().bookFileDropTarget(controller::requestOpen)) {
                    CompactMenuBar(
                        strings,
                        settings,
                        settingsState,
                        CompactMenuActions(
                            onOpen = { chooseOpen(window, strings).forEach(controller::requestOpen) },
                            onExit = { controller.requestExit(::exitApplication) },
                            recentFiles = controller.recentFiles,
                            onRecent = controller::requestOpen,
                            onRemoveRecent = controller::removeRecent,
                            onClearRecent = controller::clearRecent,
                        ),
                    )
                    HomeView(window, strings, controller, Modifier.weight(1f))
                }
                GlobalDialogs(window, strings, controller, ::exitApplication)
                SettingsDialogs(strings, settings, settingsState)
            }
        }

        controller.sessions.toList().forEach { session ->
            key(session.id) {
                Window(
                    title = "${session.sourceFile.name}${if (session.dirty) " *" else ""} - ${strings["appName"]}",
                    icon = appIcon,
                    onCloseRequest = { controller.requestClose(session) },
                ) {
                    val settingsState = remember { WindowSettingsState() }
                    ApplyWindowTheme(window, settings)
                    LaunchedEffect(session.focusRequest) {
                        window.isVisible = true
                        window.toFront()
                    }
                    ReMetaTheme(settings) {
                        Column(Modifier.fillMaxSize().bookFileDropTarget(controller::requestOpen)) {
                            CompactMenuBar(
                                strings,
                                settings,
                                settingsState,
                                CompactMenuActions(
                                    onOpen = { chooseOpen(window, strings).forEach(controller::requestOpen) },
                                    onSave = {
                                        requestSaveWithOverwrite(window, strings, controller, session, session.outputFile)
                                    },
                                    onSaveAs = {
                                        chooseSave(window, session.outputFile, strings)?.let {
                                            requestSaveWithOverwrite(window, strings, controller, session, it)
                                        }
                                    },
                                    onClose = { controller.requestClose(session) },
                                    onExit = { controller.requestExit(::exitApplication) },
                                    recentFiles = controller.recentFiles,
                                    onRecent = controller::requestOpen,
                                    onRemoveRecent = controller::removeRecent,
                                    onClearRecent = controller::clearRecent,
                                    saveEnabled = session.document.capability.canSave,
                                ),
                            )
                            EditorView(window, strings, settings, controller, session, Modifier.weight(1f))
                        }
                        SettingsDialogs(strings, settings, settingsState)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeView(window: ComposeWindow, strings: Strings, controller: DesktopController, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(onClick = { chooseOpen(window, strings).forEach(controller::requestOpen) }) { Text(strings["open"]) }
                Text(strings["dropHint"], color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (controller.recentFiles.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(strings["openRecent"], style = MaterialTheme.typography.titleMedium)
                    controller.recentFiles.take(10).forEach { file ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { controller.requestOpen(file) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(file.absolutePath, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TextButton(
                                onClick = { controller.removeRecent(file) },
                                modifier = Modifier.widthIn(min = RECENT_REMOVE_BUTTON_WIDTH),
                            ) { Text(strings["removeRecent"], maxLines = 1) }
                        }
                    }
                    TextButton(onClick = controller::clearRecent) { Text(strings["clearRecent"]) }
                }
            }
        }
    }
}

@Composable
private fun EditorView(
    window: ComposeWindow,
    strings: Strings,
    settings: AppSettings,
    controller: DesktopController,
    session: DocumentSession,
    modifier: Modifier = Modifier,
) {
    Surface(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LabeledValue(strings["inputFilename"], session.sourceFile.absolutePath)
            LabeledValue(
                strings["outputFilename"],
                session.outputFile.absolutePath,
                Modifier.clickable { chooseSave(window, session.outputFile, strings)?.let { session.outputFile = it } },
            )
            HorizontalDivider()
            val canEdit = session.document.capability.canEdit && !session.safeMode
            LabeledField(strings["fullName"], session.title, { session.title = it }, canEdit)
            Row {
                Spacer(Modifier.width(LABEL_COLUMN_WIDTH))
                CompactActionButton(onClick = { session.showHeaderInfo = true }) { Text(strings["headerInfo"]) }
            }
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.Top) {
                Text(
                    strings["records"],
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.width(LABEL_COLUMN_WIDTH).padding(top = 2.dp),
                )
                Column(Modifier.weight(1f)) {
                    CompactMetadataTable(strings, settings, session, Modifier.fillMaxWidth().weight(1f))
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompactActionButton(onClick = { session.showAddDialog = true }, enabled = canEdit) {
                            Text(strings["add"])
                        }
                        Spacer(Modifier.width(5.dp))
                        CompactActionButton(
                            onClick = {
                                session.selectedRecord?.let {
                                    session.records.removeAt(it)
                                    session.selectedRecord = null
                                }
                            },
                            enabled = canEdit && session.selectedRecord != null,
                        ) { Text(strings["remove"]) }
                    }
                }
            }
            HorizontalDivider()
            CompactActionButton(
                onClick = { requestSaveWithOverwrite(window, strings, controller, session, session.outputFile) },
                enabled = session.document.capability.canSave,
            ) { Text(strings["save"]) }
            session.document.warnings.forEach {
                Text(strings.localizeMessage(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    SessionDialogs(window, strings, controller, session)
}

@Composable
private fun CompactActionButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        content = { content() },
    )
}

@Composable
private fun LabeledValue(label: String, value: String, modifier: Modifier = Modifier) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(LABEL_COLUMN_WIDTH))
        Text(value, modifier = modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LabeledField(label: String, value: String, onValueChange: (String) -> Unit, enabled: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(LABEL_COLUMN_WIDTH))
        MetadataCellEditor(value, onValueChange, enabled = enabled, modifier = Modifier.weight(1f))
    }
}

private val LABEL_COLUMN_WIDTH = 150.dp

@Composable
private fun SessionDialogs(
    window: ComposeWindow,
    strings: Strings,
    controller: DesktopController,
    session: DocumentSession,
) {
    if (session.showClosePrompt) {
        AlertDialog(
            onDismissRequest = { session.showClosePrompt = false },
            title = { Text(strings["unsavedTitle"]) },
            text = { Text(strings["unsavedBody"]) },
            confirmButton = {
                TextButton(onClick = {
                    // Same overwrite confirmation as the normal save path.
                    val snapshot = SafeBookSaver.snapshot(session.outputFile)
                    if (!snapshot.existed || confirmOverwrite(window, strings, listOf(session.outputFile))) {
                        controller.saveAndClose(session, snapshot)
                    }
                }) { Text(strings["save"]) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { controller.discardAndClose(session) }) { Text(strings["discard"]) }
                    TextButton(onClick = { session.showClosePrompt = false }) { Text(strings["cancel"]) }
                }
            },
        )
    }
    if (session.showRiskPrompt) {
        AlertDialog(
            onDismissRequest = { controller.cancelRiskySave(session) },
            title = { Text(strings["riskTitle"]) },
            text = { Text(strings["riskBody"]) },
            confirmButton = { TextButton(onClick = { controller.confirmRiskySave(session) }) { Text(strings["continueSave"]) } },
            dismissButton = { TextButton(onClick = { controller.cancelRiskySave(session) }) { Text(strings["cancel"]) } },
        )
    }
    if (session.showHeaderInfo) HeaderInfoDialog(strings, session)
    if (session.showAddDialog) AddRecordDialog(strings, session)
    session.rawRecordIndex?.let { RawBytesDialog(strings, session, it) }
    session.errorMessage?.let {
        MessageDialog(strings, strings["error"], strings.localizeMessage(it)) { session.errorMessage = null }
    }
    session.infoMessage?.let {
        MessageDialog(strings, strings["appName"], strings.localizeMessage(it)) { session.infoMessage = null }
    }
}

@Composable
private fun HeaderInfoDialog(strings: Strings, session: DocumentSession) {
    AlertDialog(
        onDismissRequest = { session.showHeaderInfo = false },
        title = { Text(strings["headerInfo"]) },
        text = {
            BasicTextField(
                value = session.document.formatHeaderInfo(),
                onValueChange = {},
                readOnly = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxHeight(0.75f).verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = { TextButton(onClick = { session.showHeaderInfo = false }) { Text(strings["close"]) } },
    )
}

@Composable
private fun AddRecordDialog(strings: Strings, session: DocumentSession) {
    var selected by remember { mutableStateOf(KNOWN_EXTH_TYPES.entries.first()) }
    var value by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { session.showAddDialog = false },
        title = { Text(strings["add"]) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    Button(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("${strings["type"]}: ${selected.key} (${selected.value})")
                    }
                    DropdownMenu(expanded, { expanded = false }, modifier = Modifier.height(360.dp)) {
                        KNOWN_EXTH_TYPES.forEach { (type, description) ->
                            DropdownMenuItem(
                                { Text("$type ($description)") },
                                onClick = { selected = KNOWN_EXTH_TYPES.entries.first { it.key == type }; expanded = false },
                            )
                        }
                    }
                }
                OutlinedTextField(value, { value = it }, label = { Text(strings["value"]) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (value.isNotEmpty()) {
                        session.records += EditableExthRecord.newText(selected.key, selected.value, value)
                        session.showAddDialog = false
                    }
                },
                enabled = value.isNotEmpty(),
            ) { Text(strings["add"]) }
        },
        dismissButton = { TextButton(onClick = { session.showAddDialog = false }) { Text(strings["cancel"]) } },
    )
}

@Composable
private fun RawBytesDialog(strings: Strings, session: DocumentSession, index: Int) {
    val record = session.records.getOrNull(index) ?: return
    val pageSize = 512
    val pageCount = maxOf(1, (record.rawValue.size + pageSize - 1) / pageSize)
    var page by remember(index) { mutableStateOf(0) }
    val pageStart = page * pageSize
    val bytes = record.rawValue.copyOfRange(pageStart, minOf(record.rawValue.size, pageStart + pageSize))
    AlertDialog(
        onDismissRequest = { session.rawRecordIndex = null },
        title = { Text("${strings["rawBytes"]}: ${record.typeLabel}") },
        text = {
            Column {
                Text("${strings["page"]} ${page + 1}/$pageCount")
                Text(
                    "{ ${bytes.joinToString(", ") { (it.toInt() and 0xff).toString() }} }",
                    modifier = Modifier.fillMaxHeight(0.65f).verticalScroll(rememberScrollState()),
                )
            }
        },
        confirmButton = { TextButton(onClick = { session.rawRecordIndex = null }) { Text(strings["close"]) } },
        dismissButton = {
            Row {
                TextButton(onClick = { page-- }, enabled = page > 0) { Text(strings["previous"]) }
                TextButton(onClick = { page++ }, enabled = page + 1 < pageCount) { Text(strings["next"]) }
            }
        },
    )
}

@Composable
private fun GlobalDialogs(
    window: ComposeWindow,
    strings: Strings,
    controller: DesktopController,
    exit: () -> Unit,
) {
    controller.errorMessage?.let {
        MessageDialog(strings, strings["error"], strings.localizeMessage(it), controller::clearMessages)
    }
    controller.infoMessage?.let {
        MessageDialog(strings, strings["appName"], strings.localizeMessage(it), controller::clearMessages)
    }
    if (controller.showExitPrompt) {
        AlertDialog(
            onDismissRequest = { controller.showExitPrompt = false },
            title = { Text(strings["unsavedTitle"]) },
            text = { Text(strings["exitUnsavedBody"]) },
            confirmButton = {
                TextButton(onClick = {
                    // Same overwrite confirmation as the normal save path,
                    // with snapshots taken at confirmation time.
                    val dirty = controller.sessions.filter { it.dirty }
                    val snapshots = dirty.associateWith { SafeBookSaver.snapshot(it.outputFile) }
                    val existing = dirty.filter { snapshots[it]?.existed == true }.map { it.outputFile }
                    if (existing.isEmpty() || confirmOverwrite(window, strings, existing)) {
                        controller.saveAllAndExit(exit, snapshots)
                    }
                }) { Text(strings["saveAll"]) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { controller.discardAllAndExit(exit) }) { Text(strings["discardAll"]) }
                    TextButton(onClick = { controller.showExitPrompt = false }) { Text(strings["cancel"]) }
                }
            },
        )
    }
}

@Composable
private fun MessageDialog(strings: Strings, title: String, message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(strings["ok"]) } },
    )
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.bookFileDropTarget(onFile: (File) -> Unit): Modifier {
    val currentOnFile by rememberUpdatedState(onFile)
    val target = remember {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                val paths = (event.dragData() as? DragData.FilesList)?.readFiles().orEmpty()
                return dispatchDroppedFiles(paths, currentOnFile)
            }
        }
    }
    return dragAndDropTarget(
        shouldStartDragAndDrop = { it.dragData() is DragData.FilesList },
        target = target,
    )
}

internal fun dispatchDroppedFiles(paths: List<String>, onFile: (File) -> Unit): Boolean {
    paths.map(::parseDroppedFile).forEach(onFile)
    return paths.isNotEmpty()
}

internal fun parseDroppedFile(value: String): File {
    val uri = runCatching { URI(value) }.getOrNull()
    if (uri?.scheme.equals("file", ignoreCase = true)) {
        if (!uri?.authority.isNullOrBlank()) {
            return File("\\\\${uri.authority}${uri.path.orEmpty().replace('/', '\\')}")
        }
        return runCatching { Paths.get(uri).toFile() }
            .recoverCatching { File(uri) }
            .getOrElse { File(value) }
    }
    return File(value)
}

private val RECENT_REMOVE_BUTTON_WIDTH = 72.dp

private fun confirmOverwrite(window: ComposeWindow, strings: Strings, targets: List<File>): Boolean =
    JOptionPane.showConfirmDialog(
        window,
        strings["overwrite"] + "\n" + targets.joinToString("\n") { it.absolutePath },
        strings["saveAs"],
        JOptionPane.YES_NO_OPTION,
    ) == JOptionPane.YES_OPTION

private fun requestSaveWithOverwrite(
    window: ComposeWindow,
    strings: Strings,
    controller: DesktopController,
    session: DocumentSession,
    target: File,
) {
    val snapshot = SafeBookSaver.snapshot(target)
    if (!snapshot.existed || JOptionPane.showConfirmDialog(
            window,
            strings["overwrite"],
            strings["saveAs"],
            JOptionPane.YES_NO_OPTION,
        ) == JOptionPane.YES_OPTION
    ) {
        controller.requestSave(session, target, snapshot)
    }
}

private fun chooseOpen(window: ComposeWindow, strings: Strings): List<File> {
    val dialog = FileDialog(window, strings["openBookTitle"], FileDialog.LOAD).apply {
        isMultipleMode = true
        file = "*.mobi;*.azw;*.azw3"
        isVisible = true
    }
    return dialog.files.toList()
}

private fun chooseSave(window: ComposeWindow, suggested: File, strings: Strings): File? {
    val dialog = FileDialog(window, strings["saveCopyTitle"], FileDialog.SAVE).apply {
        directory = suggested.parent
        file = suggested.name
        isVisible = true
    }
    return dialog.file?.let { File(dialog.directory, it) }
}
