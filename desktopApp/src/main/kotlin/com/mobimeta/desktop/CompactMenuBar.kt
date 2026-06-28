package com.mobimeta.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import java.io.File

data class CompactMenuActions(
    val onOpen: () -> Unit,
    val onExit: () -> Unit,
    val recentFiles: List<File>,
    val onRecent: (File) -> Unit,
    val onRemoveRecent: (File) -> Unit,
    val onClearRecent: () -> Unit,
    val onSave: (() -> Unit)? = null,
    val onSaveAs: (() -> Unit)? = null,
    val onClose: (() -> Unit)? = null,
    val saveEnabled: Boolean = true,
)

@Composable
fun CompactMenuBar(
    strings: Strings,
    settings: AppSettings,
    state: WindowSettingsState,
    actions: CompactMenuActions,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CompactTopMenu(strings["file"]) { dismiss ->
                CompactMenuItem(strings["open"], onClick = { dismiss(); actions.onOpen() })
                actions.onSave?.let {
                    CompactMenuItem(strings["save"], enabled = actions.saveEnabled, onClick = { dismiss(); it() })
                }
                actions.onSaveAs?.let {
                    CompactMenuItem(strings["saveAs"], enabled = actions.saveEnabled, onClick = { dismiss(); it() })
                }
                if (actions.recentFiles.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CompactMenuSection(strings["openRecent"])
                    actions.recentFiles.forEach { file ->
                        CompactRecentItem(
                            file = file,
                            removeLabel = strings["removeRecent"],
                            onOpen = { dismiss(); actions.onRecent(file) },
                            onRemove = { actions.onRemoveRecent(file) },
                        )
                    }
                    CompactMenuItem(strings["clearRecent"], onClick = actions.onClearRecent)
                }
                actions.onClose?.let {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CompactMenuItem(strings["closeBook"], onClick = { dismiss(); it() })
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CompactMenuItem(strings["exit"], onClick = { dismiss(); actions.onExit() })
            }
            CompactTopMenu(strings["settings"]) { dismiss ->
                CompactSubMenu(strings["language"], dismiss) { dismissAll ->
                    CompactMenuItem("中文", settings.language == UiLanguage.CHINESE) {
                        dismissAll()
                        settings.updateLanguage(UiLanguage.CHINESE)
                    }
                    CompactMenuItem("English", settings.language == UiLanguage.ENGLISH) {
                        dismissAll()
                        settings.updateLanguage(UiLanguage.ENGLISH)
                    }
                }
                CompactSubMenu(strings["theme"], dismiss) { dismissAll ->
                    CompactMenuItem(strings["textSize"], onClick = {
                        dismissAll()
                        state.showTextSizeDialog = true
                    })
                    CompactMenuItem(strings["buttonColor"], onClick = {
                        dismissAll()
                        state.showThemeColorDialog = true
                    })
                    CompactMenuItem(strings["accentColor"], onClick = {
                        dismissAll()
                        state.showAccentColorDialog = true
                    })
                }
                CompactSubMenu(strings["appearance"], dismiss) { dismissAll ->
                    ThemeMode.entries.forEach { mode ->
                        CompactMenuItem(strings[mode.stringKey], settings.themeMode == mode) {
                            dismissAll()
                            settings.updateThemeMode(mode)
                        }
                    }
                }
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun CompactTopMenu(
    label: String,
    content: @Composable ColumnScope.(() -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(
            onClick = { expanded = true },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Text(label, maxLines = 1)
        }
        ThemedDropdownMenu(expanded, { expanded = false }) {
            content { expanded = false }
        }
    }
}

@Composable
private fun CompactSubMenu(
    label: String,
    dismissParent: () -> Unit,
    content: @Composable ColumnScope.(() -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth()
                .clickable { expanded = true }
                .padding(start = 12.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "›",
                modifier = Modifier.width(20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        ThemedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offset = DpOffset(180.dp, (-28).dp),
        ) {
            content {
                expanded = false
                dismissParent()
            }
        }
    }
}

@Composable
private fun ThemedDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    offset: DpOffset = DpOffset.Zero,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = offset,
        modifier = Modifier.widthIn(min = 190.dp, max = 430.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer),
        content = content,
    )
}

@Composable
private fun CompactMenuItem(
    text: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (selected) "✓  $text" else "   $text",
            modifier = Modifier.weight(1f),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun CompactRecentItem(file: File, removeLabel: String, onOpen: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            file.name,
            modifier = Modifier.weight(1f).clickable(onClick = onOpen).padding(vertical = 5.dp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            removeLabel,
            modifier = Modifier.widthIn(min = 56.dp)
                .clickable(onClick = onRemove)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun CompactMenuSection(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

internal val ThemeMode.stringKey: String
    get() = when (this) {
        ThemeMode.SYSTEM -> "followSystem"
        ThemeMode.LIGHT -> "light"
        ThemeMode.DARK -> "dark"
    }
