package com.example.tsuki.ui.screens.recognition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.data.local.RecognitionEntry
import com.example.tsuki.ui.components.TsukiConfirmSheet
import com.example.tsuki.ui.components.rememberHiResImageModel
import com.example.tsuki.ui.theme.tabularNums
import java.util.Calendar

internal data class HistoryBucket(val labelRes: Int, val entries: List<RecognitionEntry>)

internal fun bucketHistory(entries: List<RecognitionEntry>): List<HistoryBucket> {
    val today = startOfToday()
    val yesterday = today - DayMs
    val week = today - 6 * DayMs
    val todayItems = entries.filter { it.createdAt >= today }
    val yesterdayItems = entries.filter { it.createdAt in yesterday until today }
    val weekItems = entries.filter { it.createdAt in week until yesterday }
    val olderItems = entries.filter { it.createdAt < week }
    return listOfNotNull(
        if (todayItems.isNotEmpty()) HistoryBucket(R.string.rec_bucket_today, todayItems) else null,
        if (yesterdayItems.isNotEmpty()) HistoryBucket(R.string.rec_bucket_yesterday, yesterdayItems) else null,
        if (weekItems.isNotEmpty()) HistoryBucket(R.string.rec_bucket_week, weekItems) else null,
        if (olderItems.isNotEmpty()) HistoryBucket(R.string.rec_bucket_older, olderItems) else null
    )
}

private const val DayMs = 24 * 60 * 60 * 1000L

private fun startOfToday(): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

internal fun LazyListScope.recognitionHistorySection(
    entries: List<RecognitionEntry>,
    onOpen: (RecognitionEntry) -> Unit,
    onPlay: (RecognitionEntry) -> Unit,
    onRemove: (RecognitionEntry) -> Unit,
    onClear: () -> Unit
) {
    item(key = "history_header") {
        HistoryHeader(count = entries.size, onClear = onClear)
    }
    bucketHistory(entries).forEach { bucket ->
        item(key = "bucket_${bucket.labelRes}") {
            Text(
                stringResource(bucket.labelRes),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)
                    .semantics { heading() }
            )
        }
        itemsIndexed(bucket.entries, key = { _, entry -> "hist_${entry.createdAt}_${entry.title}" }) { index, entry ->
            HistoryRow(
                entry = entry,
                index = index,
                count = bucket.entries.size,
                onOpen = { onOpen(entry) },
                onPlay = { onPlay(entry) },
                onRemove = { onRemove(entry) }
            )
        }
    }
}

@Composable
private fun HistoryHeader(count: Int, onClear: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 12.dp, top = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            stringResource(R.string.rec_history_count, count),
            style = MaterialTheme.typography.titleLarge.tabularNums(),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        IconButton(onClick = { confirm = true }, shapes = IconButtonDefaults.shapes()) {
            Icon(
                Icons.Rounded.DeleteSweep,
                contentDescription = stringResource(R.string.rec_clear_history),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (confirm) {
        TsukiConfirmSheet(
            title = stringResource(R.string.rec_clear_history),
            message = stringResource(R.string.rec_clear_history_body),
            confirmLabel = stringResource(R.string.common_delete),
            cancelLabel = stringResource(R.string.common_cancel),
            destructive = true,
            onDismiss = { confirm = false },
            onConfirm = {
                confirm = false
                onClear()
            }
        )
    }
}

@Composable
private fun HistoryRow(
    entry: RecognitionEntry,
    index: Int,
    count: Int,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val shapes = ListItemDefaults.segmentedShapes(index = index, count = count)
    val deleteLabel = stringResource(R.string.common_delete)
    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) onRemove()
    }
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shapes.shape)
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            }
        },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = ListItemDefaults.SegmentedGap / 2)
    ) {
        SegmentedListItem(
            onClick = onOpen,
            shapes = shapes,
            colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.semantics {
                customActions = listOf(
                    CustomAccessibilityAction(deleteLabel) {
                        onRemove()
                        true
                    }
                )
            },
            leadingContent = { HistoryCover(entry.coverUrl) },
            supportingContent = {
                Row {
                    Text(
                        entry.artist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        " • ${relativeTime(context, entry.createdAt)}",
                        style = MaterialTheme.typography.bodyMedium.tabularNums(),
                        maxLines = 1
                    )
                }
            },
            trailingContent = {
                IconButton(onClick = onPlay, shapes = IconButtonDefaults.shapes()) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.common_play),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        ) {
            Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HistoryCover(coverUrl: String?) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        if (coverUrl != null) {
            AsyncImage(
                model = rememberHiResImageModel(coverUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
