package com.mobimeta.remeta

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mobimeta.core.KNOWN_EXTH_TYPES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ReMetaAndroidApp(incomingUri: Uri?, onIncomingUriHandled: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val settings = remember { AndroidAppSettings(context) }
    val strings = remember { AndroidStrings { settings.language } }
    val repository = remember { AndroidBookRepository(context) }
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf<AndroidDocumentSession?>(null) }
    var recent by remember { mutableStateOf(repository.recentBooks()) }
    var loading by remember { mutableStateOf(false) }
    var globalError by remember { mutableStateOf<String?>(null) }
    var settingsDialog by remember { mutableStateOf<SettingsDialog?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showUnsavedPrompt by remember { mutableStateOf(false) }
    var showRiskPrompt by remember { mutableStateOf(false) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var pendingHome by remember { mutableStateOf(false) }

    fun openNow(uri: Uri) {
        loading = true
        scope.launch {
            try {
                val opened = withContext(Dispatchers.IO) { repository.open(uri) }
                session?.cacheFile?.delete()
                session = AndroidDocumentSession(opened)
                recent = repository.recentBooks()
            } catch (error: Exception) {
                recent.firstOrNull { it.uri == uri.toString() }?.let { recent = repository.removeRecent(it) }
                globalError = error.message ?: strings["error"]
            } finally {
                loading = false
            }
        }
    }

    fun executePending() {
        val uri = pendingUri
        val goHome = pendingHome
        pendingUri = null
        pendingHome = false
        if (uri != null) openNow(uri)
        else if (goHome) {
            session?.cacheFile?.delete()
            session = null
        }
    }

    fun cancelPending() {
        pendingUri = null
        pendingHome = false
    }

    fun requestOpen(uri: Uri) {
        if (session?.dirty == true) {
            pendingUri = uri
            pendingHome = false
            showUnsavedPrompt = true
        } else {
            openNow(uri)
        }
    }

    fun requestHome() {
        if (session?.dirty == true) {
            pendingUri = null
            pendingHome = true
            showUnsavedPrompt = true
        } else {
            session?.cacheFile?.delete()
            session = null
        }
    }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(::requestOpen)
    }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val active = session
        if (uri == null || active == null) {
            pendingUri = null
            pendingHome = false
            return@rememberLauncherForActivityResult
        }
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { repository.saveCopy(active, uri) }
                executePending()
            } catch (error: Exception) {
                active.errorMessage = error.message ?: strings["error"]
            } finally {
                loading = false
            }
        }
    }

    fun launchSave() {
        val active = session ?: return
        saveLauncher.launch(repository.suggestedCopyName(active.source.name))
    }

    fun requestSave() {
        if (session?.riskySave == true) showRiskPrompt = true else launchSave()
    }

    LaunchedEffect(incomingUri) {
        if (incomingUri != null) {
            requestOpen(incomingUri)
            onIncomingUriHandled()
        }
    }

    BackHandler(enabled = showSettings || session != null) {
        if (showSettings) showSettings = false else requestHome()
    }

    ReMetaAndroidTheme(settings) {
        when {
            showSettings -> SettingsScreen(
                strings = strings,
                settings = settings,
                onDialog = { settingsDialog = it },
                onBack = { showSettings = false },
            )
            session == null -> HomeScreen(
                strings = strings,
                recent = recent,
                onOpen = { openLauncher.launch(arrayOf("*/*")) },
                onRecent = { requestOpen(Uri.parse(it.uri)) },
                onRemoveRecent = { recent = repository.removeRecent(it) },
                onClearRecent = { recent = repository.clearRecent() },
                onSettings = { showSettings = true },
            )
            else -> EditorScreen(
                strings = strings,
                settings = settings,
                session = session!!,
                onBack = ::requestHome,
                onSave = ::requestSave,
                onSettings = { showSettings = true },
            )
        }

        AndroidSettingsDialogs(strings, settings, settingsDialog) { settingsDialog = null }
        globalError?.let {
            MessageDialog(strings["error"], strings.localizeMessage(it), strings["ok"]) { globalError = null }
        }
        session?.let { active ->
            SessionDialogs(strings, active)
            if (showRiskPrompt) {
                AlertDialog(
                    onDismissRequest = {
                        showRiskPrompt = false
                        cancelPending()
                    },
                    title = { Text(strings["riskTitle"]) },
                    text = { Text(strings["riskBody"]) },
                    confirmButton = {
                        TextButton(onClick = {
                            showRiskPrompt = false
                            launchSave()
                        }) { Text(strings["continueSave"]) }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            showRiskPrompt = false
                            cancelPending()
                        }) { Text(strings["cancel"]) }
                    },
                )
            }
        }
        if (showUnsavedPrompt) {
            AlertDialog(
                onDismissRequest = {
                    showUnsavedPrompt = false
                    pendingUri = null
                    pendingHome = false
                },
                title = { Text(strings["unsavedTitle"]) },
                text = { Text(strings["unsavedBody"]) },
                confirmButton = {
                    TextButton(onClick = {
                        showUnsavedPrompt = false
                        requestSave()
                    }) { Text(strings["save"]) }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            showUnsavedPrompt = false
                            executePending()
                        }) { Text(strings["discard"]) }
                        TextButton(onClick = {
                            showUnsavedPrompt = false
                            pendingUri = null
                            pendingHome = false
                        }) { Text(strings["cancel"]) }
                    }
                },
            )
        }
        if (loading) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(8.dp))
                    Text(strings["loading"], color = Color.White)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    strings: AndroidStrings,
    recent: List<AndroidBookRef>,
    onOpen: () -> Unit,
    onRecent: (AndroidBookRef) -> Unit,
    onRemoveRecent: (AndroidBookRef) -> Unit,
    onClearRecent: () -> Unit,
    onSettings: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings["appName"]) },
                actions = { TextButton(onClick = onSettings) { Text(strings["settings"]) } },
            )
        },
    ) { padding ->
        if (recent.isEmpty()) {
            Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Button(onClick = onOpen) { Text(strings["open"]) }
            }
        } else {
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = onOpen) { Text(strings["open"]) }
                    Spacer(Modifier.height(12.dp))
                    Text(strings["openRecent"], style = MaterialTheme.typography.titleMedium)
                }
                items(recent.size) { index ->
                    val ref = recent[index]
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onRecent(ref) }, modifier = Modifier.weight(1f)) {
                            Text(ref.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { onRemoveRecent(ref) }) { Text(strings["removeRecent"]) }
                    }
                }
                item { TextButton(onClick = onClearRecent) { Text(strings["clearRecent"]) } }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorScreen(
    strings: AndroidStrings,
    settings: AndroidAppSettings,
    session: AndroidDocumentSession,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onSettings: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(session.source.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    TextButton(onClick = onBack, modifier = Modifier.size(64.dp)) {
                        Text("<", style = MaterialTheme.typography.headlineMedium)
                    }
                },
                actions = {
                    TextButton(onClick = onSave, enabled = session.document.capability.canSave) { Text(strings["save"]) }
                    TextButton(onClick = onSettings) { Text(strings["settings"]) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(session.source.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = session.title,
                onValueChange = { session.title = it },
                enabled = session.document.capability.canEdit,
                label = { Text(strings["fullName"]) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { session.showHeaderInfo = true }) { Text(strings["headerInfo"]) }
                Spacer(Modifier.weight(1f))
                Text(strings["safeMode"], style = MaterialTheme.typography.labelMedium)
                Checkbox(session.safeMode, { session.safeMode = it })
            }
            Text(strings["records"], style = MaterialTheme.typography.titleSmall)
            AndroidMetadataTable(strings, settings, session, Modifier.fillMaxWidth().weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(
                    onClick = { session.showAddDialog = true },
                    enabled = session.document.capability.canEdit,
                    modifier = Modifier.height(56.dp).width(112.dp),
                ) {
                    Text(strings["add"])
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        session.selectedRecord?.let {
                            session.records.removeAt(it)
                            session.selectedRecord = null
                        }
                    },
                    enabled = session.document.capability.canEdit && session.selectedRecord != null,
                    modifier = Modifier.height(56.dp).width(112.dp),
                ) {
                    Text(strings["remove"])
                }
            }
            session.document.warnings.forEach {
                Text(strings.localizeMessage(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private enum class SettingsSection { LANGUAGE, THEME, APPEARANCE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    strings: AndroidStrings,
    settings: AndroidAppSettings,
    onDialog: (SettingsDialog) -> Unit,
    onBack: () -> Unit,
) {
    var expanded by remember { mutableStateOf<SettingsSection?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings["settings"]) },
                navigationIcon = {
                    TextButton(onClick = onBack, modifier = Modifier.size(64.dp)) {
                        Text("<", style = MaterialTheme.typography.headlineMedium)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SettingsSectionRow(
                label = strings["language"],
                expanded = expanded == SettingsSection.LANGUAGE,
                onClick = { expanded = expanded.toggle(SettingsSection.LANGUAGE) },
            ) {
                SettingChoice("中文", settings.language == UiLanguage.CHINESE) {
                    settings.updateLanguage(UiLanguage.CHINESE)
                }
                SettingChoice("English", settings.language == UiLanguage.ENGLISH) {
                    settings.updateLanguage(UiLanguage.ENGLISH)
                }
            }
            SettingsSectionRow(
                label = strings["theme"],
                expanded = expanded == SettingsSection.THEME,
                onClick = { expanded = expanded.toggle(SettingsSection.THEME) },
            ) {
                SettingAction(strings["textSize"]) { onDialog(SettingsDialog.TEXT_SIZE) }
                SettingAction(strings["buttonColor"]) { onDialog(SettingsDialog.THEME_COLOR) }
                SettingAction(strings["accentColor"]) { onDialog(SettingsDialog.ACCENT_COLOR) }
            }
            SettingsSectionRow(
                label = strings["appearance"],
                expanded = expanded == SettingsSection.APPEARANCE,
                onClick = { expanded = expanded.toggle(SettingsSection.APPEARANCE) },
            ) {
                ThemeMode.entries.forEach { mode ->
                    val label = when (mode) {
                        ThemeMode.SYSTEM -> strings["followSystem"]
                        ThemeMode.LIGHT -> strings["light"]
                        ThemeMode.DARK -> strings["dark"]
                    }
                    SettingChoice(label, settings.themeMode == mode) { settings.updateThemeMode(mode) }
                }
            }
        }
    }
}

private fun SettingsSection?.toggle(section: SettingsSection): SettingsSection? =
    if (this == section) null else section

@Composable
private fun SettingsSectionRow(
    label: String,
    expanded: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(if (expanded) "<" else ">")
        }
        if (expanded) {
            HorizontalDivider()
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun SettingAction(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SettingChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
        if (selected) Text("✓", color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SessionDialogs(strings: AndroidStrings, session: AndroidDocumentSession) {
    if (session.showHeaderInfo) {
        AlertDialog(
            onDismissRequest = { session.showHeaderInfo = false },
            title = { Text(strings["headerInfo"]) },
            text = {
                Text(
                    session.document.formatHeaderInfo(),
                    modifier = Modifier.fillMaxHeight(0.72f).verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = { TextButton(onClick = { session.showHeaderInfo = false }) { Text(strings["close"]) } },
        )
    }
    if (session.showAddDialog) AddRecordDialog(strings, session)
    session.rawRecordIndex?.let { RawBytesDialog(strings, session, it) }
    session.errorMessage?.let {
        MessageDialog(strings["error"], strings.localizeMessage(it), strings["ok"]) { session.errorMessage = null }
    }
    session.infoMessage?.let {
        MessageDialog(strings["saved"], it.substringAfter('\n', it), strings["ok"]) { session.infoMessage = null }
    }
}

@Composable
private fun AddRecordDialog(strings: AndroidStrings, session: AndroidDocumentSession) {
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
                    DropdownMenu(expanded, { expanded = false }, modifier = Modifier.fillMaxHeight(0.55f)) {
                        KNOWN_EXTH_TYPES.forEach { (type, description) ->
                            DropdownMenuItem(
                                { Text("$type ($description)") },
                                onClick = {
                                    selected = KNOWN_EXTH_TYPES.entries.first { it.key == type }
                                    expanded = false
                                },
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
                        session.records += AndroidEditableExthRecord.newText(selected.key, selected.value, value)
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
private fun RawBytesDialog(strings: AndroidStrings, session: AndroidDocumentSession, index: Int) {
    val record = session.records.getOrNull(index) ?: return
    val pageSize = 512
    val pageCount = maxOf(1, (record.rawValue.size + pageSize - 1) / pageSize)
    var page by remember(index) { mutableStateOf(0) }
    val start = page * pageSize
    val bytes = record.rawValue.copyOfRange(start, minOf(record.rawValue.size, start + pageSize))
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
private fun MessageDialog(title: String, message: String, confirmLabel: String, dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = dismiss) { Text(confirmLabel) } },
    )
}
