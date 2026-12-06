package com.example.tsuki.ui.components.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.search.SearchQueryPolicy
import com.example.tsuki.search.VideoSearchFilters
import com.example.tsuki.search.VideoSearchType
import com.example.tsuki.ui.components.VideoCardEnhanced
import com.example.tsuki.ui.components.m3ExpressiveClickable
import com.example.tsuki.ui.viewmodels.VideoSearchUiState

@Composable
fun VideoSearchContent(
    state: VideoSearchUiState,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    onSuggestionClick: (String) -> Unit,
    onHistoryClick: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onDidYouMeanClick: (String) -> Unit,
    onTypeChange: (VideoSearchType) -> Unit,
    onFiltersChange: (VideoSearchFilters) -> Unit,
    onClearFilters: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onVideoClick: (MediaTrack) -> Unit,
    onChannelClick: (YouTubeExtractor.ChannelResult) -> Unit,
    onPlaylistClick: (TSukiPlaylist) -> Unit,
    onAddToQueue: ((MediaTrack) -> Unit)? = null,
    onPlayNext: ((MediaTrack) -> Unit)? = null,
    onPlayRadio: ((MediaTrack) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showFiltersSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(state.submittedQuery, state.filters) {
        if (listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
    }

    val shouldLoadMore by remember(state.continuation, state.isLoadingMore, state.isSearching, state.isOnline) {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 &&
                lastVisible >= total - 5 &&
                !state.continuation.isNullOrBlank() &&
                !state.isLoadingMore &&
                !state.isSearching &&
                state.isOnline
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            onLoadMore()
        }
    }

    val typeChips = listOf(
        SearchChipItem(VideoSearchType.ALL, stringResource(R.string.common_all)),
        SearchChipItem(VideoSearchType.VIDEOS, stringResource(R.string.search_section_videos)),
        SearchChipItem(VideoSearchType.CHANNELS, stringResource(R.string.search_section_channels)),
        SearchChipItem(VideoSearchType.PLAYLISTS, stringResource(R.string.search_section_playlists))
    )

    SearchScaffold(
        query = state.query,
        placeholder = stringResource(R.string.search_video_placeholder),
        isLoadingField = state.isLoadingSuggestions || state.isSearching,
        onQueryChange = onQueryChange,
        onSubmit = onSubmit,
        onClear = onClear,
        onBack = onBack,
        modifier = modifier,
        filterChips = if (state.hasSearched || state.filters.type != VideoSearchType.ALL || state.filters.hasSecondaryFilters) {
            {
                SearchFilterChipsRow(
                    items = typeChips,
                    selectedId = state.filters.type,
                    onSelect = onTypeChange,
                    secondaryFilterCount = state.filters.activeSecondaryFilterCount,
                    onSecondaryFiltersClick = { showFiltersSheet = true }
                )
            }
        } else {
            null
        }
    ) {
        val channels = state.channels
        val videos = state.videos
        val playlists = state.playlists

        when {
            state.showSuggestions && state.suggestions.isNotEmpty() -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)
                ) {
                    item(key = "video_suggestions") {
                        SearchSuggestions(
                            visible = true,
                            query = state.query,
                            suggestions = state.suggestions,
                            onSuggestionClick = onSuggestionClick
                        )
                    }
                }
            }

            !state.isOnline && (!state.hasSearched || state.items.isEmpty()) -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)
                ) {
                    item(key = "video_offline") {
                        SearchOfflineState(
                            history = state.history,
                            emptyHint = stringResource(R.string.home_explore_sub),
                            onHistoryClick = onHistoryClick,
                            onRemoveHistory = onRemoveHistory,
                            onClearHistory = onClearHistory
                        )
                    }
                }
            }

            !state.hasSearched -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)
                ) {
                    item(key = "video_history") {
                        SearchHistoryList(
                            history = state.history,
                            emptyHint = stringResource(R.string.home_explore_sub),
                            showMinCharsHint = state.query.isNotEmpty() && !SearchQueryPolicy.canSearch(state.query),
                            onHistoryClick = onHistoryClick,
                            onRemoveHistory = onRemoveHistory,
                            onClearHistory = onClearHistory
                        )
                    }
                }
            }

            state.isSearching && state.items.isEmpty() -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)
                ) {
                    item(key = "video_loading") {
                        SearchLoadingSkeleton(isVideoStyle = true)
                    }
                }
            }

            state.error && state.items.isEmpty() -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)
                ) {
                    item(key = "video_error") {
                        SearchErrorState(onRetry = onRetry)
                    }
                }
            }

            state.items.isEmpty() -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)
                ) {
                    item(key = "video_empty") {
                        SearchEmptyState(
                            title = stringResource(R.string.home_no_results, state.submittedQuery),
                            subtitle = stringResource(R.string.home_no_results_hint),
                            onRetry = onRetry,
                            history = state.history,
                            onHistoryClick = onHistoryClick,
                            onRemoveHistory = onRemoveHistory,
                            onClearHistory = onClearHistory
                        )
                    }
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!state.didYouMean.isNullOrBlank()) {
                        item(key = "video_did_you_mean") {
                            DidYouMeanChip(
                                suggestion = state.didYouMean,
                                onClick = { onDidYouMeanClick(state.didYouMean) }
                            )
                        }
                    }

                    if (channels.isNotEmpty()) {
                        item(key = "video_channels_header") {
                            SearchSectionHeader(
                                title = stringResource(R.string.search_section_channels),
                                count = channels.size
                            )
                        }
                        itemsIndexed(
                            items = channels,
                            key = { _, item -> item.stableKey },
                            contentType = { _, _ -> "search_channel" }
                        ) { index, item ->
                            val posA11y = stringResource(
                                R.string.search_result_position_a11y,
                                index + 1,
                                channels.size
                            )
                            SearchChannelCard(
                                channel = item.channel,
                                highlightQuery = state.submittedQuery,
                                onClick = { onChannelClick(item.channel) },
                                modifier = Modifier
                                    .animateItem()
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = "${item.channel.name}, $posA11y"
                                    }
                            )
                        }
                    }

                    if (playlists.isNotEmpty()) {
                        item(key = "video_playlists_header") {
                            SearchSectionHeader(
                                title = stringResource(R.string.search_section_playlists),
                                count = playlists.size
                            )
                        }
                        itemsIndexed(
                            items = playlists,
                            key = { _, item -> item.stableKey },
                            contentType = { _, _ -> "search_playlist" }
                        ) { index, item ->
                            val posA11y = stringResource(
                                R.string.search_result_position_a11y,
                                index + 1,
                                playlists.size
                            )
                            SearchPlaylistCard(
                                playlist = item.playlist,
                                highlightQuery = state.submittedQuery,
                                onClick = { onPlaylistClick(item.playlist) },
                                modifier = Modifier
                                    .animateItem()
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = "${item.playlist.title}, $posA11y"
                                    }
                            )
                        }
                    }

                    if (videos.isNotEmpty()) {
                        item(key = "video_videos_header") {
                            SearchSectionHeader(
                                title = stringResource(R.string.search_section_videos),
                                count = videos.size
                            )
                        }
                        itemsIndexed(
                            items = videos,
                            key = { _, item -> item.stableKey },
                            contentType = { _, _ -> "search_video" }
                        ) { index, item ->
                            val posA11y = stringResource(
                                R.string.search_result_position_a11y,
                                index + 1,
                                videos.size
                            )
                            VideoCardEnhanced(
                                video = item.track,
                                highlightQuery = state.submittedQuery,
                                onClick = { onVideoClick(item.track) },
                                onChannelClick = { cid ->
                                    if (cid.isNotBlank()) {
                                        onChannelClick(
                                            YouTubeExtractor.ChannelResult(
                                                channelId = cid,
                                                name = item.track.artist,
                                                avatarUrl = item.track.channelThumbnailUrl,
                                                subscriberText = item.track.subscriberCountText,
                                                videoCountText = null,
                                                description = null
                                            )
                                        )
                                    }
                                },
                                onAddToQueue = onAddToQueue,
                                onPlayNext = onPlayNext,
                                onPlayRadio = onPlayRadio,
                                modifier = Modifier
                                    .animateItem()
                                    .semantics(mergeDescendants = false) {
                                        contentDescription = "${item.track.title}, $posA11y"
                                    }
                            )
                        }
                    }

                    if (state.isLoadingMore || state.loadMoreError) {
                        item(key = "video_pagination_footer") {
                            SearchPaginationFooter(
                                isLoadingMore = state.isLoadingMore,
                                error = state.loadMoreError,
                                onRetry = onLoadMore
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFiltersSheet) {
        VideoFiltersBottomSheet(
            currentFilters = state.filters,
            onApply = onFiltersChange,
            onClear = onClearFilters,
            onDismiss = { showFiltersSheet = false }
        )
    }
}

@Composable
private fun SearchChannelCard(
    channel: YouTubeExtractor.ChannelResult,
    highlightQuery: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .m3ExpressiveClickable(pressedScale = 0.98f, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    if (!channel.avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = com.example.tsuki.ui.components.rememberAvatarImageModel(channel.avatarUrl),
                            contentDescription = channel.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = channel.name.trim().firstOrNull()?.uppercase() ?: "C",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                HighlightedText(
                    text = channel.name,
                    query = highlightQuery,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(channel.subscriberText, channel.videoCountText).joinToString(" • ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!channel.description.isNullOrBlank()) {
                    Text(
                        text = channel.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchPlaylistCard(
    playlist: TSukiPlaylist,
    highlightQuery: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .m3ExpressiveClickable(pressedScale = 0.98f, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(108.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (!playlist.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = com.example.tsuki.ui.components.rememberListImageModel(playlist.thumbnailUrl),
                        contentDescription = playlist.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HighlightedText(
                    text = playlist.title,
                    query = highlightQuery,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (playlist.subtitle.isNotBlank()) {
                    Text(
                        text = playlist.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
