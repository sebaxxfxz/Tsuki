package com.example.tsuki.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.playback.filterQueueEntries
import com.example.tsuki.ui.components.M3EqualizerLiveWave
import com.example.tsuki.ui.components.rememberListImageModel
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

internal fun upcomingItemToQueueIndex(itemIndex: Int, itemsBeforeUpcoming: Int, currentIndex: Int): Int? =
    (itemIndex - itemsBeforeUpcoming).takeIf { it >= 0 }?.let { it + currentIndex + 1 }

private data class QueueRow(val key: String, val index: Int, val track: MediaTrack)

private fun buildQueueRows(queue: List<MediaTrack>): List<QueueRow> {
    val occurrences = mutableMapOf<String, Int>()
    return queue.mapIndexed { index, track ->
        val count = occurrences.getOrDefault(track.id, 0)
        occurrences[track.id] = count + 1
        QueueRow("${track.id}_#$count", index, track)
    }
}

private fun formatQueueDuration(tracks: List<MediaTrack>): String? {
    val minutes = tracks.sumOf { it.effectiveDurationSeconds } / 60
    return when {
        minutes <= 0 -> null
        minutes >= 60 -> "${minutes / 60} h ${minutes % 60} min"
        else -> "$minutes min"
    }
}

@Composable
internal fun InlineQueueStageV9(
    playerController: PlayerController,
    mixLabel: String,
    onCloseStage: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null
) {
    val state by playerController.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var isSearching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val closeSearch = {
        isSearching = false
        searchQuery = ""
    }
    BackHandler(enabled = isSearching) { closeSearch() }

    val currentTrack = state.queue.getOrNull(state.queueIndex)

    val clearUpcoming: () -> Unit = {
        val firstUpcoming = playerController.uiState.value.queueIndex + 1
        val removed = (playerController.uiState.value.queue.lastIndex downTo firstUpcoming)
            .mapNotNull { playerController.removeQueueItem(it) }
            .asReversed()
        if (removed.isNotEmpty()) {
            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = context.getString(R.string.player_queue_cleared),
                    actionLabel = context.getString(R.string.common_undo),
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    removed.forEach { playerController.restoreQueueItem(playerController.uiState.value.queue.size, it) }
                }
            }
        }
    }
    val deduplicate: () -> Unit = {
        val removedCount = playerController.deduplicateQueue()
        scope.launch {
            snackbarHostState.showSnackbar(
                if (removedCount > 0) context.getString(R.string.player_queue_dedup_removed, removedCount)
                else context.getString(R.string.player_queue_dedup_none)
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (currentTrack == null) {
            QueueEmptyState(modifier = Modifier.align(Alignment.Center))
        } else {
            val upcoming = remember(state.queue, state.queueIndex) { state.queue.drop(state.queueIndex + 1) }
            Column(modifier = Modifier.fillMaxSize()) {
                QueueNowPlayingCard(
                    track = currentTrack,
                    mixLabel = mixLabel,
                    isPlaying = state.isPlaying,
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onPlayPause = if (isFullscreen) ({ playerController.togglePlayPause() }) else null,
                    onClick = onCloseStage,
                    modifier = Modifier.swipeDownToCloseStage(onCloseStage)
                )
                if (isSearching) {
                    QueueSearchField(query = searchQuery, onQueryChange = { searchQuery = it }, onClose = closeSearch)
                }
                if (searchQuery.isNotBlank()) {
                    QueueSearchResults(
                        queue = state.queue,
                        currentIndex = state.queueIndex,
                        query = searchQuery,
                        onPlay = { playerController.playQueueInternal(it, 0L) },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                } else {
                    ReorderableQueueList(
                        queue = state.queue,
                        currentIndex = state.queueIndex,
                        playerController = playerController,
                        snackbarHostState = snackbarHostState,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        QueueSectionHeader(
                            upcoming = upcoming,
                            isFullscreen = isFullscreen,
                            onToggleFullscreen = onToggleFullscreen,
                            onSearch = { isSearching = true },
                            onShuffle = { playerController.shuffleQueue() },
                            onDeduplicate = deduplicate,
                            onClear = clearUpcoming
                        )
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QueueNowPlayingCard(
    track: MediaTrack,
    mixLabel: String,
    isPlaying: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: (() -> Unit)?,
    onPlayPause: (() -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val handoff = LocalPlayerArtworkHandoff.current
    val publishedBounds = remember { arrayOfNulls<Rect>(1) }
    DisposableEffect(handoff) {
        onDispose { handoff?.clearMiniTarget(publishedBounds[0]) }
    }
    val landingAlpha = {
        if (handoff?.isCoverFlying == true) ((handoff.coverFlight.value - 0.75f) / 0.25f).coerceIn(0f, 1f) else 1f
    }
    val containerColor = MaterialTheme.colorScheme.primaryContainer
    val contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    val cookie = MaterialShapes.Cookie9Sided.toShape()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .clickable(onClickLabel = stringResource(R.string.player_show_artwork), onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { alpha = landingAlpha() }
                .background(containerColor)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = track.artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .onGloballyPositioned { coordinates ->
                        if (handoff != null && handoff.progressProvider() >= 0.92f) {
                            handoff.boundsInSheet(coordinates)?.let {
                                publishedBounds[0] = it
                                handoff.publishMiniTarget(it)
                            }
                        }
                    }
                    .graphicsLayer { alpha = if (handoff?.isOverlayActive == true) 0f else landingAlpha() }
                    .clip(cookie)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    M3EqualizerLiveWave(isPlaying = isPlaying, color = contentColor, maxHeight = 12.dp)
                    Text(
                        text = mixLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = contentColor.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onPlayPause != null) {
                FilledIconButton(onClick = onPlayPause) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) R.string.player_pause else R.string.common_play)
                    )
                }
            } else if (onToggleFavorite != null) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = stringResource(if (isFavorite) R.string.player_remove_fav else R.string.player_add_fav),
                        tint = contentColor
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QueueSectionHeader(
    upcoming: List<MediaTrack>,
    isFullscreen: Boolean,
    onToggleFullscreen: (() -> Unit)?,
    onSearch: () -> Unit,
    onShuffle: () -> Unit,
    onDeduplicate: () -> Unit,
    onClear: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val duration = remember(upcoming) { formatQueueDuration(upcoming) }
    val count = pluralStringResource(R.plurals.songs_count, upcoming.size, upcoming.size)

    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.player_queue_up_next),
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOfNotNull(count, duration).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        IconButton(onClick = onSearch) {
            Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.player_queue_search))
        }
        if (onToggleFullscreen != null) {
            IconButton(onClick = onToggleFullscreen) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                    contentDescription = stringResource(
                        if (isFullscreen) R.string.player_queue_exit_fullscreen else R.string.player_queue_fullscreen
                    )
                )
            }
        }
        Box {
            IconButton(onClick = { showMenu = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.common_more_options))
            }
            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                listOf(
                    R.string.player_queue_shuffle to onShuffle,
                    R.string.player_queue_dedup to onDeduplicate,
                    R.string.player_queue_clear to onClear
                ).forEach { (label, action) ->
                    DropdownMenuItem(
                        text = { Text(stringResource(label)) },
                        enabled = upcoming.isNotEmpty() || label == R.string.player_queue_dedup,
                        onClick = {
                            showMenu = false
                            action()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueSearchField(query: String, onQueryChange: (String) -> Unit, onClose: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        shape = CircleShape,
        placeholder = { Text(stringResource(R.string.player_queue_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.common_close))
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .focusRequester(focusRequester)
    )
}

@Composable
private fun QueueSearchResults(
    queue: List<MediaTrack>,
    currentIndex: Int,
    query: String,
    onPlay: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val results = remember(queue, query) { filterQueueEntries(queue, query) }
    if (results.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.player_queue_search_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = modifier.queueEdgeFade()
    ) {
        itemsIndexed(results, key = { _, entry -> "${entry.originalIndex}_${entry.track.id}" }) { position, entry ->
            QueueTrackItem(
                track = entry.track,
                position = position,
                count = results.size,
                isPlayed = entry.originalIndex < currentIndex,
                isDragging = false,
                onClick = { onPlay(entry.originalIndex) }
            )
        }
    }
}

@Composable
private fun ReorderableQueueList(
    queue: List<MediaTrack>,
    currentIndex: Int,
    playerController: PlayerController,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    upcomingHeader: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val rows = remember(queue) { buildQueueRows(queue) }
    val upcoming = remember(rows, currentIndex) { rows.drop(currentIndex + 1) }
    val played = remember(rows, currentIndex) { rows.take(currentIndex).asReversed() }
    var isPlayedExpanded by remember { mutableStateOf(false) }
    val playedItems = if (played.isEmpty()) 0 else if (isPlayedExpanded) played.size + 1 else 1
    val itemsBeforeUpcoming by rememberUpdatedState(playedItems + 1)
    val listState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        val liveIndex = playerController.uiState.value.queueIndex
        val fromIndex = upcomingItemToQueueIndex(from.index, itemsBeforeUpcoming, liveIndex)
        val toIndex = upcomingItemToQueueIndex(to.index, itemsBeforeUpcoming, liveIndex)
        if (fromIndex != null && toIndex != null) {
            playerController.moveQueueItem(fromIndex, toIndex)
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    val currentKey = queue.getOrNull(currentIndex)?.id
    LaunchedEffect(currentKey) {
        if (!isPlayedExpanded && !listState.isScrollInProgress && !reorderableState.isAnyItemDragging) {
            listState.animateScrollToItem(0)
        }
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        modifier = modifier.queueEdgeFade()
    ) {
        if (played.isNotEmpty()) {
            item(key = "played_toggle", contentType = "played_toggle") {
                PlayedToggleItem(
                    playedCount = played.size,
                    isExpanded = isPlayedExpanded,
                    onToggle = { isPlayedExpanded = !isPlayedExpanded },
                    modifier = Modifier.animateItem()
                )
            }
            if (isPlayedExpanded) {
                itemsIndexed(played, key = { _, row -> row.key }, contentType = { _, _ -> "played_row" }) { position, row ->
                    QueueTrackItem(
                        track = row.track,
                        position = position + 1,
                        count = played.size + 1,
                        isPlayed = true,
                        isDragging = false,
                        onClick = { playerController.playQueueInternal(row.index, 0L) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
        item(key = "upcoming_header", contentType = "upcoming_header") {
            Box(modifier = Modifier.animateItem()) { upcomingHeader() }
        }
        itemsIndexed(upcoming, key = { _, row -> row.key }, contentType = { _, _ -> "queue_row" }) { position, row ->
            ReorderableItem(reorderableState, key = row.key) { isDragging ->
                val liveRowIndex by rememberUpdatedState(row.index)
                val dismissState = rememberSwipeToDismissBoxState()
                LaunchedEffect(dismissState.currentValue) {
                    if (dismissState.currentValue != SwipeToDismissBoxValue.EndToStart) return@LaunchedEffect
                    val anchorId = playerController.uiState.value.queue.getOrNull(liveRowIndex - 1)?.id
                    val removedIndex = liveRowIndex
                    dismissState.snapTo(SwipeToDismissBoxValue.Settled)
                    val removed = playerController.removeQueueItem(removedIndex) ?: return@LaunchedEffect
                    scope.launch {
                        val result = snackbarHostState.showSnackbar(
                            message = context.getString(R.string.player_queue_removed, removed.title),
                            actionLabel = context.getString(R.string.common_undo),
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            val liveQueue = playerController.uiState.value.queue
                            val anchorIndex = liveQueue.indexOfFirst { it.id == anchorId }
                            val restoreIndex = when {
                                anchorId == null -> 0
                                anchorIndex == -1 -> removedIndex.coerceIn(0, liveQueue.size)
                                else -> anchorIndex + 1
                            }
                            playerController.restoreQueueItem(restoreIndex, removed)
                        }
                    }
                }
                SwipeToDismissBox(
                    state = dismissState,
                    enableDismissFromStartToEnd = false,
                    backgroundContent = {
                        if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(MaterialTheme.shapes.large)
                                    .background(MaterialTheme.colorScheme.errorContainer),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.common_delete),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                )
                            }
                        }
                    }
                ) {
                    QueueTrackItem(
                        track = row.track,
                        position = position,
                        count = upcoming.size,
                        isPlayed = false,
                        isDragging = isDragging,
                        onClick = { playerController.playQueueInternal(liveRowIndex, 0L) },
                        dragHandle = {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .draggableHandle(
                                        onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = stringResource(R.string.pld_drag_reorder)
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QueueTrackItem(
    track: MediaTrack,
    position: Int,
    count: Int,
    isPlayed: Boolean,
    isDragging: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dragHandle: (@Composable () -> Unit)? = null
) {
    val container = MaterialTheme.colorScheme.surfaceContainerHighest
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = position, count = count),
        colors = ListItemDefaults.segmentedColors(
            containerColor = if (isDragging) container else container.copy(alpha = 0.55f)
        ),
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (track.artworkUrl != null) {
                    AsyncImage(
                        model = rememberListImageModel(track.artworkUrl),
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
        },
        supportingContent = { Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = dragHandle ?: if (isPlayed) {
            { Icon(Icons.Rounded.History, contentDescription = stringResource(R.string.player_queue_played)) }
        } else null,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .graphicsLayer { alpha = if (isPlayed) 0.7f else 1f }
    ) {
        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlayedToggleItem(
    playedCount: Int,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "playedChevron"
    )
    SegmentedListItem(
        onClick = onToggle,
        shapes = ListItemDefaults.segmentedShapes(index = 0, count = if (isExpanded) playedCount + 1 else 1),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            leadingContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            trailingContentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ),
        leadingContent = { Icon(Icons.Rounded.History, contentDescription = null) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(playedCount.toString(), style = MaterialTheme.typography.labelLarge)
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(
                        if (isExpanded) R.string.player_queue_played_hide else R.string.player_queue_played_show
                    ),
                    modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                )
            }
        },
        modifier = modifier.fillMaxWidth()
    ) {
        Text(stringResource(R.string.player_queue_played), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QueueEmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(16.dp)
                .size(32.dp)
        )
        Text(
            text = stringResource(R.string.player_queue_hint),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.player_queue_hint_sub),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun Modifier.queueEdgeFade(): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(0.92f to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn
        )
    }
