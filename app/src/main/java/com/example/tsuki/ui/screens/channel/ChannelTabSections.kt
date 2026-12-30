package com.example.tsuki.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.ui.theme.tabularNums
import com.example.tsuki.ui.viewmodels.ChannelUiState

private const val SHORTS_COLUMNS = 3
private const val PLAYLIST_COLUMNS = 2

internal fun LazyListScope.channelHomeSection(
    state: ChannelUiState,
    onPlayVideo: (MediaTrack, List<MediaTrack>) -> Unit
) {
    val shelves = state.metadata?.homeShelves.orEmpty().filter { it.tracks.isNotEmpty() }
    val featuredShelf = shelves.firstOrNull { !it.isShortsShelf }
    val queue = featuredShelf?.tracks ?: state.videos
    val featured = queue.firstOrNull()

    if (featured != null) {
        item(key = "home_featured", contentType = "featured") {
            ChannelFeaturedVideo(video = featured, onClick = { onPlayVideo(featured, queue) })
        }
    }
    if (shelves.isNotEmpty()) {
        shelves.forEachIndexed { shelfIdx, shelf ->
            val tracks = if (shelf === featuredShelf) shelf.tracks.drop(1) else shelf.tracks
            if (tracks.isEmpty()) return@forEachIndexed
            item(key = "shelf_hdr_$shelfIdx", contentType = "section_title") { ChannelSectionTitle(shelf.title) }
            if (shelf.isShortsShelf) {
                item(key = "shelf_shorts_$shelfIdx", contentType = "short_shelf") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            tracks,
                            key = { i, t -> "hs_${shelfIdx}_${t.id}_$i" },
                            contentType = { _, _ -> "short" }
                        ) { _, short ->
                            ChannelShortCard(
                                short = short,
                                onClick = { onPlayVideo(short, shelf.tracks) },
                                modifier = Modifier.width(120.dp)
                            )
                        }
                    }
                }
            } else {
                channelVideoRows("hs_v_$shelfIdx", tracks.take(4), shelf.tracks, onPlayVideo)
            }
        }
    } else if (state.videos.size > 1) {
        item(key = "recent_title", contentType = "section_title") {
            ChannelSectionTitle(stringResource(R.string.chan_recent_videos))
        }
        channelVideoRows("home", state.videos.drop(1).take(9), state.videos, onPlayVideo)
    } else if (featured == null) {
        if (state.isLoadingVideos) channelLoadingItem("home_loading")
        else channelEmptyItem("home_empty", Icons.Rounded.SmartDisplay, R.string.chan_empty)
    }
}

internal fun LazyListScope.channelVideosSection(
    state: ChannelUiState,
    videos: List<MediaTrack>,
    query: String,
    onSelectSort: (TSukiInnerTubeClient.ChannelSortChip) -> Unit,
    onLoadMore: () -> Unit,
    onPlayVideo: (MediaTrack, List<MediaTrack>) -> Unit
) {
    val isSearching = query.isNotBlank()
    if (isSearching && state.videos.isNotEmpty()) {
        item(key = "channel_search_count", contentType = "section_title") {
            Text(
                text = pluralStringResource(R.plurals.search_channel_results_count, videos.size, videos.size),
                style = MaterialTheme.typography.labelLarge.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    } else if (state.videoSortChips.isNotEmpty()) {
        item(key = "video_sort", contentType = "sort") {
            ChannelSortHeader(state.videoSortChips, state.selectedVideoSort, onSelectSort)
        }
    }
    if (state.videos.isEmpty()) {
        if (state.isLoadingVideos) channelLoadingItem("loading")
        else channelEmptyItem("empty", Icons.Rounded.SmartDisplay, R.string.chan_empty)
    } else if (videos.isEmpty()) {
        if (state.isLoadingMoreVideos) channelLoadingItem("searching")
        else channelEmptyItem("no_results", Icons.Rounded.SearchOff, R.string.search_channel_empty)
    } else {
        channelVideoRows("vid", videos, videos, onPlayVideo, query)
        channelLoadMoreItem("videos_more", state.isLoadingMoreVideos, state.videosContinuation != null && !isSearching, onLoadMore)
    }
}

internal fun LazyListScope.channelLiveSection(
    state: ChannelUiState,
    onLoadMore: () -> Unit,
    onPlayVideo: (MediaTrack, List<MediaTrack>) -> Unit
) {
    if (state.liveVideos.isEmpty()) {
        if (state.isLoadingLive || !state.liveLoaded) channelLoadingItem("live_loading")
        else channelEmptyItem("live_empty", Icons.Rounded.Sensors, R.string.chan_no_live)
    } else {
        channelVideoRows("live", state.liveVideos, state.liveVideos, onPlayVideo)
        channelLoadMoreItem("live_more", state.isLoadingMoreLive, state.liveContinuation != null, onLoadMore)
    }
}

internal fun LazyListScope.channelShortsSection(
    state: ChannelUiState,
    onLoadMore: () -> Unit,
    onPlayVideo: (MediaTrack, List<MediaTrack>) -> Unit
) {
    if (state.shorts.isEmpty()) {
        if (state.isLoadingShorts || !state.shortsLoaded) channelLoadingItem("shorts_loading")
        else channelEmptyItem("shorts_empty", Icons.Rounded.Bolt, R.string.chan_no_shorts)
    } else {
        itemsIndexed(
            state.shorts.chunked(SHORTS_COLUMNS),
            key = { index, row -> "shorts_row_${index}_${row.first().id}" },
            contentType = { _, _ -> "short_row" }
        ) { _, row ->
            ChannelGridRow(row, SHORTS_COLUMNS, 8.dp) { short, itemModifier ->
                ChannelShortCard(short = short, onClick = { onPlayVideo(short, state.shorts) }, modifier = itemModifier)
            }
        }
        channelLoadMoreItem("shorts_more", state.isLoadingMoreShorts, state.shortsContinuation != null, onLoadMore)
    }
}

internal fun LazyListScope.channelPlaylistsSection(
    state: ChannelUiState,
    onLoadMore: () -> Unit,
    onOpenPlaylist: (TSukiInnerTubeClient.ChannelPlaylist) -> Unit
) {
    if (state.playlists.isEmpty()) {
        if (state.isLoadingPlaylists || !state.playlistsLoaded) channelLoadingItem("playlists_loading")
        else channelEmptyItem("playlists_empty", Icons.AutoMirrored.Rounded.PlaylistPlay, R.string.chan_no_lists)
    } else {
        itemsIndexed(
            state.playlists.chunked(PLAYLIST_COLUMNS),
            key = { index, row -> "pl_row_${index}_${row.first().id}" },
            contentType = { _, _ -> "playlist" }
        ) { _, row ->
            ChannelGridRow(row, PLAYLIST_COLUMNS, 16.dp) { playlist, itemModifier ->
                ChannelPlaylistCard(playlist = playlist, onClick = { onOpenPlaylist(playlist) }, modifier = itemModifier)
            }
        }
        channelLoadMoreItem("playlists_more", state.isLoadingMorePlaylists, state.playlistsContinuation != null, onLoadMore)
    }
}

private fun LazyListScope.channelVideoRows(
    keyPrefix: String,
    videos: List<MediaTrack>,
    queue: List<MediaTrack>,
    onPlayVideo: (MediaTrack, List<MediaTrack>) -> Unit,
    query: String = ""
) {
    itemsIndexed(
        videos,
        key = { index, video -> "${keyPrefix}_${video.id}_$index" },
        contentType = { _, _ -> "video" }
    ) { _, video ->
        ChannelVideoRow(video = video, highlightQuery = query, onClick = { onPlayVideo(video, queue) })
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun LazyListScope.channelLoadingItem(key: String) {
    item(key = key, contentType = "loading") {
        Box(Modifier.fillMaxWidth().heightIn(min = 200.dp), contentAlignment = Alignment.Center) {
            ContainedLoadingIndicator()
        }
    }
}

private fun LazyListScope.channelEmptyItem(key: String, icon: ImageVector, messageRes: Int) {
    item(key = key, contentType = "empty") {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun LazyListScope.channelLoadMoreItem(key: String, isLoading: Boolean, hasMore: Boolean, onLoadMore: () -> Unit) {
    if (!isLoading && !hasMore) return
    item(key = key, contentType = "load_more") {
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            if (isLoading) {
                LoadingIndicator()
            } else {
                FilledTonalButton(onClick = onLoadMore, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.chan_load_more))
                }
            }
        }
    }
}

@Composable
private fun <T> ChannelGridRow(
    items: List<T>,
    columns: Int,
    spacing: Dp,
    content: @Composable (T, Modifier) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = spacing / 2)
    ) {
        items.forEach { content(it, Modifier.weight(1f)) }
        repeat(columns - items.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun ChannelSectionTitle(title: String, modifier: Modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLargeEmphasized,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
private fun ChannelSortHeader(
    chips: List<TSukiInnerTubeClient.ChannelSortChip>,
    selected: String?,
    onSelect: (TSukiInnerTubeClient.ChannelSortChip) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val current = selected ?: chips.first().title
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp)
    ) {
        ChannelSectionTitle(stringResource(R.string.chan_videos), Modifier.weight(1f))
        Box {
            TextButton(onClick = { expanded = true }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = stringResource(R.string.common_sort),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(current, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                chips.forEach { chip ->
                    DropdownMenuItem(
                        text = { Text(chip.title) },
                        onClick = {
                            expanded = false
                            onSelect(chip)
                        },
                        trailingIcon = if (chip.title == current) {
                            { Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.chan_sort_selected)) }
                        } else null
                    )
                }
            }
        }
    }
}
