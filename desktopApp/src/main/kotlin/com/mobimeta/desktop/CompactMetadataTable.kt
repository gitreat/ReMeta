package com.mobimeta.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val TYPE_COLUMN_WEIGHT = 0.38f
private const val VALUE_COLUMN_WEIGHT = 0.62f

@Composable
fun CompactMetadataTable(
    strings: Strings,
    settings: AppSettings,
    session: DocumentSession,
    modifier: Modifier = Modifier,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    androidx.compose.foundation.layout.Column(
        modifier.border(BorderStroke(1.dp, gridColor)),
    ) {
        Row(
            Modifier.fillMaxWidth().metadataGridRow(gridColor, MaterialTheme.colorScheme.surfaceVariant),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MetadataHeaderCell(strings["recordType"], Modifier.weight(TYPE_COLUMN_WEIGHT))
            MetadataHeaderCell(strings["value"], Modifier.weight(VALUE_COLUMN_WEIGHT))
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            itemsIndexed(session.records) { index, record ->
                MetadataRow(settings, session, index, record, gridColor)
            }
        }
    }
}

@Composable
private fun MetadataRow(
    settings: AppSettings,
    session: DocumentSession,
    index: Int,
    record: EditableExthRecord,
    gridColor: Color,
) {
    val selected = session.selectedRecord == index
    val asin = isAsinType(record.type)
    val accent = Color(settings.accentArgb)
    val background = when {
        selected -> MaterialTheme.colorScheme.secondaryContainer
        asin -> accent.copy(alpha = 0.10f)
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = if (asin) accent else MaterialTheme.colorScheme.onSurface

    val canEdit = session.document.capability.canEdit && !session.safeMode
    Row(
        Modifier.fillMaxWidth().metadataGridRow(gridColor, background),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MetadataTextCell(
            text = record.typeLabel,
            modifier = Modifier.weight(TYPE_COLUMN_WEIGHT).combinedClickable(
                onClick = { session.selectedRecord = index },
                onDoubleClick = {},
            ),
            textColor = textColor,
        )
        when (record.kind) {
            EditableExthRecord.Kind.TEXT -> MetadataCellEditor(
                value = record.textValue,
                onValueChange = { record.textValue = it },
                enabled = canEdit,
                modifier = Modifier.weight(VALUE_COLUMN_WEIGHT)
                    .onFocusChanged { if (it.isFocused) session.selectedRecord = index },
                showBorder = false,
                textColor = textColor,
                accent = if (asin) accent else MaterialTheme.colorScheme.primary,
            )
            EditableExthRecord.Kind.BOOLEAN -> MetadataBooleanCell(
                checked = record.booleanValue,
                onCheckedChange = {
                    session.selectedRecord = index
                    record.booleanValue = it
                },
                enabled = canEdit,
                modifier = Modifier.weight(VALUE_COLUMN_WEIGHT),
            )
            EditableExthRecord.Kind.RAW -> MetadataTextCell(
                text = record.rawPreview,
                modifier = Modifier.weight(VALUE_COLUMN_WEIGHT).combinedClickable(
                    onClick = { session.selectedRecord = index },
                    onDoubleClick = {
                        session.selectedRecord = index
                        session.rawRecordIndex = index
                    },
                ),
                textColor = textColor,
            )
        }
    }
}

@Composable
fun MetadataCellEditor(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.surface,
    gridColor: Color = MaterialTheme.colorScheme.outlineVariant,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    accent: Color = MaterialTheme.colorScheme.primary,
    showBorder: Boolean = true,
) {
    val decoration = if (showBorder) {
        Modifier.background(background)
            .border(BorderStroke(1.dp, gridColor))
            .defaultMinSize(minHeight = compactRowMinHeightDp(LocalTextScale.current).dp)
    } else {
        Modifier
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall.copy(color = textColor),
        cursorBrush = SolidColor(accent),
        modifier = modifier.then(decoration)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
private fun RowScope.MetadataHeaderCell(text: String, modifier: Modifier) {
    Box(
        modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun MetadataTextCell(
    text: String,
    modifier: Modifier,
    textColor: Color,
) {
    Box(
        modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun MetadataBooleanCell(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean,
    modifier: Modifier,
) {
    Box(
        modifier.padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun Modifier.metadataGridRow(gridColor: Color, background: Color): Modifier =
    background(background)
        .defaultMinSize(minHeight = compactRowMinHeightDp(LocalTextScale.current).dp)
        .drawBehind {
            val stroke = 1.dp.toPx()
            val verticalX = size.width * TYPE_COLUMN_WEIGHT
            val bottomY = size.height - stroke / 2f
            drawLine(gridColor, start = androidx.compose.ui.geometry.Offset(verticalX, 0f), end = androidx.compose.ui.geometry.Offset(verticalX, size.height), strokeWidth = stroke)
            drawLine(gridColor, start = androidx.compose.ui.geometry.Offset(0f, bottomY), end = androidx.compose.ui.geometry.Offset(size.width, bottomY), strokeWidth = stroke)
        }

internal fun compactTextLineHeightDp(textScale: Float): Float = 12f * textScale * 1.18f

internal fun compactRowMinHeightDp(textScale: Float): Float = compactTextLineHeightDp(textScale) + 4f

internal fun supportsRawDetails(record: EditableExthRecord): Boolean = record.kind == EditableExthRecord.Kind.RAW
