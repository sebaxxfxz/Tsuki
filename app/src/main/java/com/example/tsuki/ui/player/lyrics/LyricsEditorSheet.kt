package com.example.tsuki.ui.player.lyrics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.lyrics.EditableLrcLine
import com.example.tsuki.lyrics.LrcEditorCore
import com.example.tsuki.lyrics.LyricsUtils
import kotlinx.coroutines.launch

enum class LyricsEditorTab {
    LINES,
    RAW,
    PREVIEW
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsEditorSheet(
    initialLyrics: List<LyricsEntry>,
    rawLyrics: String?,
    currentTimeMsProvider: () -> Long,
    onSeekTo: (Long) -> Unit,
    onSave: (lrcString: String, updatedEntries: List<LyricsEntry>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var lines by remember {
        mutableStateOf(
            if (initialLyrics.isNotEmpty()) {
                LrcEditorCore.fromLyricsEntries(initialLyrics)
            } else {
                LrcEditorCore.parseRawText(rawLyrics.orEmpty())
            }
        )
    }

    var selectedTab by remember { mutableStateOf(LyricsEditorTab.LINES) }
    var rawTextState by remember { mutableStateOf(LrcEditorCore.renderLinesToLrc(lines)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxHeight(0.92f)
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "Editor de letras",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                FilledTonalButton(
                    onClick = {
                        val finalLrc = if (selectedTab == LyricsEditorTab.RAW) {
                            rawTextState
                        } else {
                            LrcEditorCore.renderLinesToLrc(lines)
                        }
                        val parsed = LyricsUtils.parseLyrics(finalLrc)
                        onSave(finalLrc, parsed)
                        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Save",
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Guardar",
                        modifier = Modifier.padding(start = 6.dp),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedTab == LyricsEditorTab.LINES,
                    onClick = {
                        if (selectedTab == LyricsEditorTab.RAW) {
                            lines = LrcEditorCore.parseRawText(rawTextState)
                        }
                        selectedTab = LyricsEditorTab.LINES
                    },
                    label = { Text("Líneas (${lines.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )

                FilterChip(
                    selected = selectedTab == LyricsEditorTab.RAW,
                    onClick = {
                        rawTextState = LrcEditorCore.renderLinesToLrc(lines)
                        selectedTab = LyricsEditorTab.RAW
                    },
                    label = { Text("Texto LRC") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )

                FilterChip(
                    selected = selectedTab == LyricsEditorTab.PREVIEW,
                    onClick = {
                        if (selectedTab == LyricsEditorTab.RAW) {
                            lines = LrcEditorCore.parseRawText(rawTextState)
                        }
                        selectedTab = LyricsEditorTab.PREVIEW
                    },
                    label = { Text("Vista previa") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            when (selectedTab) {
                LyricsEditorTab.LINES -> {
                    LinesEditorContent(
                        lines = lines,
                        currentTimeMsProvider = currentTimeMsProvider,
                        onSeekTo = onSeekTo,
                        onLinesChanged = { updated -> lines = updated }
                    )
                }
                LyricsEditorTab.RAW -> {
                    RawEditorContent(
                        rawText = rawTextState,
                        onRawTextChanged = { rawTextState = it },
                        onApply = {
                            lines = LrcEditorCore.parseRawText(rawTextState)
                            selectedTab = LyricsEditorTab.LINES
                        }
                    )
                }
                LyricsEditorTab.PREVIEW -> {
                    PreviewEditorContent(
                        lines = lines,
                        currentTimeMsProvider = currentTimeMsProvider,
                        onSeekTo = onSeekTo
                    )
                }
            }
        }
    }
}

@Composable
private fun LinesEditorContent(
    lines: List<EditableLrcLine>,
    currentTimeMsProvider: () -> Long,
    onSeekTo: (Long) -> Unit,
    onLinesChanged: (List<EditableLrcLine>) -> Unit
) {
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Todo:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { onLinesChanged(LrcEditorCore.shiftAllLines(lines, -1000L)) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("-1s", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { onLinesChanged(LrcEditorCore.shiftAllLines(lines, -200L)) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("-0.2s", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { onLinesChanged(LrcEditorCore.shiftAllLines(lines, 200L)) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("+0.2s", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { onLinesChanged(LrcEditorCore.shiftAllLines(lines, 1000L)) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("+1s", style = MaterialTheme.typography.labelSmall)
                }
            }

            FilledTonalButton(
                onClick = {
                    val currentPos = currentTimeMsProvider()
                    onLinesChanged(LrcEditorCore.addLineAfter(lines, lines.lastIndex, currentPos))
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add", modifier = Modifier.size(16.dp))
                Text("Línea", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 4.dp))
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(
                items = lines,
                key = { _, line -> line.id }
            ) { index, line ->
                LineItemCard(
                    line = line,
                    onSetTimeToCurrent = {
                        val currentMs = currentTimeMsProvider()
                        onLinesChanged(
                            lines.mapIndexed { idx, it ->
                                if (idx == index) LrcEditorCore.setLineTimestamp(it, currentMs) else it
                            }
                        )
                    },
                    onShift = { deltaMs ->
                        onLinesChanged(
                            lines.mapIndexed { idx, it ->
                                if (idx == index) LrcEditorCore.shiftLine(it, deltaMs) else it
                            }
                        )
                    },
                    onTextChanged = { newText ->
                        onLinesChanged(
                            lines.mapIndexed { idx, it ->
                                if (idx == index) LrcEditorCore.updateLineText(it, newText) else it
                            }
                        )
                    },
                    onSeek = {
                        if (line.isTimed) onSeekTo(line.timeMs)
                    },
                    onDelete = {
                        onLinesChanged(LrcEditorCore.removeLine(lines, index))
                    }
                )
            }
        }
    }
}

@Composable
private fun LineItemCard(
    line: EditableLrcLine,
    onSetTimeToCurrent: () -> Unit,
    onShift: (Long) -> Unit,
    onTextChanged: (String) -> Unit,
    onSeek: () -> Unit,
    onDelete: () -> Unit
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onSetTimeToCurrent,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (line.isTimed) LrcEditorCore.formatLrcTimestamp(line.timeMs) else "[--:--.--]",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = { onShift(-200L) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("-0.2", style = MaterialTheme.typography.labelSmall)
                    }

                    OutlinedButton(
                        onClick = { onShift(200L) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("+0.2", style = MaterialTheme.typography.labelSmall)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (line.isTimed) {
                        IconButton(onClick = onSeek, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = line.text,
                onValueChange = onTextChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                placeholder = {
                    Text(
                        text = "Texto de la línea...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                },
                singleLine = false,
                maxLines = 3
            )
        }
    }
}

@Composable
private fun RawEditorContent(
    rawText: String,
    onRawTextChanged: (String) -> Unit,
    onApply: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp)
    ) {
        OutlinedTextField(
            value = rawText,
            onValueChange = onRawTextChanged,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            textStyle = MaterialTheme.typography.bodySmall.copy(
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface
            ),
            placeholder = { Text("Pega o escribe texto LRC aquí ([00:12.34] Letra...)") }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.End
        ) {
            FilledTonalButton(onClick = onApply) {
                Text("Actualizar líneas estructuradas")
            }
        }
    }
}

@Composable
private fun PreviewEditorContent(
    lines: List<EditableLrcLine>,
    currentTimeMsProvider: () -> Long,
    onSeekTo: (Long) -> Unit
) {
    val currentMs = currentTimeMsProvider()
    val activeIndex = remember(lines, currentMs) {
        lines.indexOfLast { it.isTimed && it.timeMs <= currentMs }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Posición actual: ${LrcEditorCore.formatLrcTimestamp(currentMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Toca una línea para saltar",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f),
                    shape = MaterialTheme.shapes.medium
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(lines, key = { _, line -> line.id }) { index, line ->
                val isActive = index == activeIndex
                val textColor = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                }
                val fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Normal

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = line.isTimed) { onSeekTo(line.timeMs) }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (line.isTimed) LrcEditorCore.formatLrcTimestamp(line.timeMs) else "[--:--]",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = line.text.ifEmpty { "..." },
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor,
                        fontWeight = fontWeight,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
