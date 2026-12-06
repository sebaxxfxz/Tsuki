package com.example.tsuki.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.playback.filterQueueEntries
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun ReorderableQueueList(
    queue: List<MediaTrack>,
    queueIndex: Int,
    playerController: PlayerController,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    searchQuery: String = "",
    translucentStyle: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    verticalFade: Boolean = false
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lazyListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (queueIndex - 1).coerceAtLeast(0)
    )
    val fadeModifier = if (verticalFade) {
        Modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.05f to Color.Black,
                        0.90f to Color.Black,
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    } else {
        Modifier
    }

    val rowShape = remember { RoundedCornerShape(18.dp) }
    val thumbShape = remember { RoundedCornerShape(12.dp) }

    if (searchQuery.isNotBlank()) {
        val filtered = remember(queue, searchQuery) { filterQueueEntries(queue, searchQuery) }
        if (filtered.isEmpty()) {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .height(160.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.player_queue_search_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            modifier = modifier
                .fillMaxSize()
                .then(fadeModifier)
        ) {
            itemsIndexed(filtered, key = { _, entry -> "qsearch_${entry.originalIndex}_${entry.track.id}" }) { _, entry ->
                val isCurrent = entry.originalIndex == queueIndex
                val item = entry.track
                val containerColor = when {
                    translucentStyle && isCurrent -> accentColor.copy(alpha = 0.22f)
                    translucentStyle -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
                    isCurrent -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainer
                }
                val titleColor = if (translucentStyle || !isCurrent) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }
                val artistColor = if (translucentStyle || !isCurrent) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(rowShape)
                        .background(containerColor)
                        .then(
                            if (translucentStyle && isCurrent) {
                                Modifier.border(1.dp, accentColor.copy(alpha = 0.45f), rowShape)
                            } else Modifier
                        )
                        .clickable { playerController.playQueueInternal(entry.originalIndex, 0L) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(thumbShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.artworkUrl != null) {
                            AsyncImage(
                                model = com.example.tsuki.ui.components.rememberListImageModel(item.artworkUrl),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = artistColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isCurrent) {
                        com.example.tsuki.ui.components.M3EqualizerLiveWave(
                            isPlaying = isPlaying,
                            color = titleColor,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                }
            }
        }
        return
    }


    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        playerController.moveQueueItem(from.index, to.index)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    LaunchedEffect(queueIndex) {
        if (!lazyListState.isScrollInProgress && !reorderableState.isAnyItemDragging && queueIndex in queue.indices) {
            lazyListState.animateScrollToItem((queueIndex - 1).coerceAtLeast(0))
        }
    }

    val itemKeys = remember(queue) {
            val occurrenceMap = mutableMapOf<String, Int>()
            queue.map { item ->
                val count = occurrenceMap.getOrDefault(item.id, 0)
                occurrenceMap[item.id] = count + 1
                "${item.id}_#$count"
            }
        }

        LazyColumn(
            state = lazyListState,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            modifier = modifier
                .fillMaxSize()
                .then(fadeModifier)
        ) {
        itemsIndexed(queue, key = { index, _ -> itemKeys.getOrElse(index) { "${queue[index].id}_$index" } }, contentType = { _, _ -> "queue_row" }) { index, item ->
            val itemKey = itemKeys.getOrElse(index) { "${item.id}_$index" }
            ReorderableItem(reorderableState, key = itemKey) { isDragging ->
                val isCurrent = index == queueIndex
                val currentIndex by androidx.compose.runtime.rememberUpdatedState(index)
                val containerColor =
                    when {
                        translucentStyle && isCurrent -> accentColor.copy(alpha = 0.22f)
                        translucentStyle && isDragging -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                        translucentStyle -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
                        isCurrent -> MaterialTheme.colorScheme.primaryContainer
                        isDragging -> MaterialTheme.colorScheme.surfaceContainerHighest
                        else -> MaterialTheme.colorScheme.surfaceContainer
                    }
                val rowTitleColor = if (translucentStyle || !isCurrent) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }
                val rowArtistColor = if (translucentStyle || !isCurrent) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                }
                val dismissState = key(itemKey) { rememberSwipeToDismissBoxState() }
                LaunchedEffect(dismissState.currentValue) {
                    if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart || dismissState.currentValue == SwipeToDismissBoxValue.StartToEnd) {
                        val removed = playerController.removeQueueItem(currentIndex)
                        if (removed != null) {
                            scope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = context.getString(R.string.player_queue_removed, removed.title),
                                    actionLabel = context.getString(R.string.common_undo),
                                    duration = SnackbarDuration.Short
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    val liveQueue = playerController.uiState.value.queue
                                    val anchorId = queue.getOrNull(currentIndex - 1)?.id
                                    val restoreIndex = when {
                                        anchorId == null -> 0
                                        else -> {
                                            val pos = liveQueue.indexOfFirst { it.id == anchorId }
                                            if (pos == -1) currentIndex.coerceIn(0, liveQueue.size) else pos + 1
                                        }
                                    }
                                    playerController.restoreQueueItem(restoreIndex, removed)
                                }
                            }
                        }
                    }
                }
                SwipeToDismissBox(
                    state = dismissState,
                    enableDismissFromStartToEnd = false,
                    enableDismissFromEndToStart = true,
                    backgroundContent = {
                        val revealDelete = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart ||
                            dismissState.targetValue != SwipeToDismissBoxValue.Settled ||
                            dismissState.currentValue != SwipeToDismissBoxValue.Settled
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(rowShape)
                                .background(
                                    if (revealDelete) MaterialTheme.colorScheme.errorContainer
                                    else Color.Transparent
                                ),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            if (revealDelete) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.common_delete),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                )
                            }
                        }
                    },
                    modifier = Modifier.animateItem()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                shadowElevation = if (isDragging) 16f else 0f
                                shape = rowShape
                                clip = true
                            }
                            .background(containerColor)
                            .then(
                                if (translucentStyle && isCurrent) {
                                    Modifier.border(1.dp, accentColor.copy(alpha = 0.45f), rowShape)
                                } else Modifier
                            )
                            .clickable { playerController.playQueueInternal(currentIndex, 0L) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(thumbShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.artworkUrl != null) {
                                AsyncImage(
                                    model = com.example.tsuki.ui.components.rememberListImageModel(item.artworkUrl),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                color = rowTitleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = rowArtistColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isCurrent) {
                            com.example.tsuki.ui.components.M3EqualizerLiveWave(
                                isPlaying = isPlaying,
                                color = rowTitleColor,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(thumbShape)
                                .draggableHandle(
                                    onDragStarted = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = stringResource(R.string.pld_drag_reorder),
                                tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
