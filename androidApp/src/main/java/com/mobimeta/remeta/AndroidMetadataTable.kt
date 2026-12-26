package com.mobimeta.remeta

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val TYPE_WEIGHT = 0.38f
private const val VALUE_WEIGHT = 0.62f

@Composable
fun AndroidMetadataTable(
    strings: AndroidStrings,
    settings: AndroidAppSettings,
    session: AndroidDocumentSession,
    modifier: Modifier = Modifier,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    androidx.compose.foundation.layout.Column(modifier.border(BorderStroke(1.dp, gridColor))) {
        Row(
            Modifier.fillMaxWidth().gridRow(gridColor, MaterialTheme.colorScheme.surfaceVariant),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeaderCell(strings["recordType"], Modifier.weight(TYPE_WEIGHT))
            HeaderCell(strings["value"], Modifier.weight(VALUE_WEIGHT))
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            itemsIndexed(session.records) { index, record ->
                val selected = session.selectedRecord == index
                val asin = isAsinType(record.type)
                val accent = visibleColorForMode(
                    settings.accentArgb,
                    MaterialTheme.colorScheme.background.luminance() < 0.5f,
                )
                val background = when {
                    selected -> MaterialTheme.colorScheme.secondaryContainer
                    asin -> accent.copy(alpha = 0.10f)
                    else -> MaterialTheme.colorScheme.surface
                }
                val textColor = if (asin) accent else MaterialTheme.colorScheme.onSurface
                val canEdit = session.document.capability.canEdit && !session.safeMode
                Row(
                    Modifier.fillMaxWidth().gridRow(gridColor, background),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextCell(
                        record.typeLabel,
                        Modifier.weight(TYPE_WEIGHT).clickable { session.selectedRecord = index },
                        textColor,
                    )
                    when (record.kind) {
                        AndroidEditableExthRecord.Kind.TEXT -> BasicTextField(
                            value = record.textValue,
                            onValueChange = { record.textValue = it },
                            enabled = canEdit,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = textColor),
                            cursorBrush = SolidColor(if (asin) accent else MaterialTheme.colorScheme.primary),
                            modifier = Modifier.weight(VALUE_WEIGHT)
                                .onFocusChanged { if (it.isFocused) session.selectedRecord = index }
                                .padding(horizontal = 4.dp, vertical = 5.dp),
                        )
                        AndroidEditableExthRecord.Kind.BOOLEAN -> Box(
                            Modifier.weight(VALUE_WEIGHT).clickable { session.selectedRecord = index },
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Checkbox(
                                checked = record.booleanValue,
                                onCheckedChange = {
                                    session.selectedRecord = index
                                    record.booleanValue = it
                                },
                                enabled = canEdit,
                            )
                        }
                        AndroidEditableExthRecord.Kind.RAW -> TextCell(
                            record.rawPreview,
                            Modifier.weight(VALUE_WEIGHT).clickable {
                                session.selectedRecord = index
                                session.rawRecordIndex = index
                            },
                            textColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderCell(text: String, modifier: Modifier) {
    Box(modifier.padding(horizontal = 4.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun TextCell(text: String, modifier: Modifier, color: Color) {
    Box(modifier.padding(horizontal = 4.dp, vertical = 5.dp), contentAlignment = Alignment.CenterStart) {
        Text(
            text,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun Modifier.gridRow(gridColor: Color, background: Color): Modifier =
    background(background)
        .defaultMinSize(minHeight = (20f * LocalTextScale.current + 8f).dp)
        .drawBehind {
            val stroke = 1.dp.toPx()
            val x = size.width * TYPE_WEIGHT
            val y = size.height - stroke / 2
            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), stroke)
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), stroke)
        }
