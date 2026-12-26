package com.example.tsuki.ui.components.search

import com.example.tsuki.ui.components.tsukiSharedBounds
import androidx.compose.foundation.background
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.example.tsuki.ui.components.tsukiSharedArtwork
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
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
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.MusicMoodGenreItem
import com.example.tsuki.network.MusicPlaylistItem
import com.example.tsuki.network.MusicSearchFilter
import com.example.tsuki.network.MusicSearchResult
import com.example.tsuki.search.SearchQueryPolicy
import com.example.tsuki.search.SearchSuggestion
import com.example.tsuki.ui.components.AlbumSearchRow
import com.example.tsuki.ui.components.ArtistSearchRow
import com.example.tsuki.ui.components.PlaylistSearchRow
import com.example.tsuki.ui.components.TrackListItem
import com.example.tsuki.ui.components.m3ExpressiveClickable
import com.example.tsuki.ui.viewmodels.MusicSearchUiState

private const val TOP_SONGS_COUNT = 4

@Composable
fun MusicSearchContent(
    state: MusicSearchUiState,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    onSuggestionClick: (String) -> Unit,
    onHistoryClick: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onChipSelected: (MusicSearchFilter?) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onSongClick: (MediaTrack) -> Unit,
    onSongMoreClick: (MediaTrack) -> Unit,
    onAlbumClick: (MusicAlbumItem) -> Unit,
    onArtistClick: (MusicArtistItem) -> Unit,
    onPlaylistClick: (MusicPlaylistItem) -> Unit,
    modifier: Modifier = Modifier,
    onSuggestionItemClick: ((SearchSuggestion) -> Unit)? = null,
    onMoodClick: ((MusicMoodGenreItem) -> Unit)? = null,
    onLoadMoodArtwork: ((String) -> Unit)? = null,
    onFillQuery: ((String) -> Unit)? = null,
    currentTrackId: String? = null,
    isPlaying: Boolean = false
) {
    val listState = rememberLazyListState()

    LaunchedEffect(state.submittedQuery, state.selectedChip) {
        if (listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
    }

    val shouldLoadMore by remember(
        state.continuations,
        state.selectedChip,
        state.isLoadingMore,
        state.isSearching,
        state.isOnline
    ) {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 &&
                lastVisible >= total - 5 &&
                state.canLoadMore &&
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

    val chipItems: List<SearchChipItem<MusicSearchFilter?>> = listOf(
        SearchChipItem(null, stringResource(R.string.common_all)),
        SearchChipItem(MusicSearchFilter.SONGS, stringResource(R.string.search_section_songs)),
        SearchChipItem(MusicSearchFilter.VIDEOS, stringResource(R.string.search_section_videos)),
        SearchChipItem(MusicSearchFilter.ALBUMS, stringResource(R.string.search_section_albums)),
        SearchChipItem(MusicSearchFilter.ARTISTS, stringResource(R.string.search_section_artists)),
        SearchChipItem(MusicSearchFilter.PLAYLISTS, stringResource(R.string.search_section_playlists)),
        SearchChipItem(MusicSearchFilter.FEATURED_PLAYLISTS, stringResource(R.string.search_section_featured_playlists)),
        SearchChipItem(MusicSearchFilter.PODCASTS, stringResource(R.string.search_section_podcasts))
    )

    val activeChip = state.selectedChip
    val activeChipLoading = activeChip != null && activeChip in state.loadingFilters

    SearchScaffold(
        query = state.query,
        placeholder = stringResource(R.string.music_search_placeholder),
        isLoadingField = state.isLoadingSuggestions || state.isSearching || activeChipLoading,
        onQueryChange = onQueryChange,
        onSubmit = onSubmit,
        onClear = onClear,
        onBack = onBack,
        modifier = modifier,
        fieldModifier = Modifier.tsukiSharedBounds("music_search_field", CircleShape),
        filterChips = if (state.hasSearched) {
            {
                SearchFilterChipsRow(
                    items = chipItems,
                    selectedId = state.selectedChip,
                    onSelect = onChipSelected
                )
            }
        } else {
            null
        }
    ) {
        val visibleEmpty = when (activeChip) {
            null -> !state.hasAnyResults
            MusicSearchFilter.SONGS -> state.songs.isEmpty()
            MusicSearchFilter.VIDEOS -> state.videos.isEmpty()
            MusicSearchFilter.ALBUMS -> state.albums.isEmpty()
            MusicSearchFilter.ARTISTS -> state.artists.isEmpty()
            MusicSearchFilter.PLAYLISTS -> state.playlists.isEmpty()
            MusicSearchFilter.FEATURED_PLAYLISTS -> state.featuredPlaylists.isEmpty()
            MusicSearchFilter.PODCASTS -> state.podcasts.isEmpty()
        }

        when {
            state.showSuggestions && state.suggestions.isNotEmpty() -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 160.dp)
                ) {
                    item(key = "music_suggestions") {
                        SearchSuggestions(
                            visible = true,
                            query = state.query,
                            suggestions = state.suggestions,
                            onSuggestionClick = onSuggestionClick,
                            onSuggestionItemClick = onSuggestionItemClick,
                            onFillQuery = onFillQuery
                        )
                    }
                }
            }

            !state.isOnline && (!state.hasSearched || visibleEmpty) -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 160.dp)
                ) {
                    item(key = "music_offline") {
                        SearchOfflineState(
                            history = state.history,
                            emptyHint = stringResource(R.string.music_search_hint),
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
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 160.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "music_history") {
                        SearchHistoryList(
                            history = state.history,
                            emptyHint = stringResource(R.string.music_search_hint),
                            showMinCharsHint = state.query.isNotEmpty() && !SearchQueryPolicy.canSearch(state.query),
                            onHistoryClick = onHistoryClick,
                            onRemoveHistory = onRemoveHistory,
                            onClearHistory = onClearHistory
                        )
                    }
                    if (state.moodsAndGenres.isNotEmpty()) {
                        item(key = "music_moods_header") {
                            SearchSectionHeader(
                                title = stringResource(R.string.search_moods_and_genres)
                            )
                        }
                        val rows = state.moodsAndGenres.chunked(2)
                        itemsIndexed(
                            items = rows,
                            key = { idx, pair -> "mood_row_${idx}_${pair.first().params}" },
                            contentType = { _, _ -> "music_mood_row" }
                        ) { rowIndex, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEachIndexed { column, mood ->
                                    LaunchedEffect(mood.params) {
                                        onLoadMoodArtwork?.invoke(mood.params)
                                    }
                                    MoodGenreTile(
                                        item = mood,
                                        artworkUrl = state.moodArtworks[mood.params],
                                        colorIndex = rowIndex * 2 + column,
                                        onClick = {
                                            if (onMoodClick != null) {
                                                onMoodClick(mood)
                                            } else {
                                                onSuggestionClick(mood.title)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            (state.isSearching || activeChipLoading) && visibleEmpty -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 160.dp)
                ) {
                    item(key = "music_loading") {
                        SearchLoadingSkeleton(isVideoStyle = false)
                    }
                }
            }

            state.error && visibleEmpty -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 160.dp)
                ) {
                    item(key = "music_error") {
                        SearchErrorState(onRetry = onRetry)
                    }
                }
            }

            visibleEmpty -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 160.dp)
                ) {
                    item(key = "music_empty") {
                        SearchEmptyState(
                            title = stringResource(R.string.music_no_results, state.submittedQuery),
                            subtitle = null,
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
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 160.dp),
                    verticalArrangement = Arrangement.spacedBy(if (activeChip == null) 12.dp else ListItemDefaults.SegmentedGap)
                ) {
                    val correction = state.didYouMean
                    if (!correction.isNullOrBlank()) {
                        item(key = "music_did_you_mean") {
                            DidYouMeanLine(correction = correction, onClick = { onSuggestionClick(correction) })
                        }
                    }

                    if (state.partialError) {
                        item(key = "music_partial_error") {
                            SearchPartialErrorBanner()
                        }
                    }

                    when (activeChip) {
                        null -> {
                            val cardTop = state.topResult
                            val listSongs = state.songs
                                .filter { cardTop !is MusicSearchResult.Song || it.id != cardTop.track.id }
                                .take(TOP_SONGS_COUNT)

                            if (cardTop != null) {
                                item(key = "music_top_result_header") {
                                    SearchSectionHeader(title = stringResource(R.string.search_top_result))
                                }
                                item(key = "music_card_top_result") {
                                    SearchTopResultCard(
                                        result = cardTop,
                                        highlightQuery = state.submittedQuery,
                                        onSongClick = onSongClick,
                                        onSongMoreClick = onSongMoreClick,
                                        onAlbumClick = onAlbumClick,
                                        onArtistClick = onArtistClick,
                                        onPlaylistClick = onPlaylistClick,
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }

                            if (listSongs.isNotEmpty()) {
                                item(key = "music_songs_header") {
                                    SearchSectionHeader(
                                        title = stringResource(R.string.search_section_songs),
                                        actionLabel = stringResource(R.string.search_see_all),
                                        onActionClick = { onChipSelected(MusicSearchFilter.SONGS) }
                                    )
                                }
                                item(key = "music_songs_section", contentType = "music_songs_section") {
                                    Column(
                                        modifier = Modifier.animateItem(),
                                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
                                    ) {
                                        listSongs.forEachIndexed { index, track ->
                                            val posA11y = stringResource(
                                                R.string.search_result_position_a11y,
                                                index + 1,
                                                listSongs.size
                                            )
                                            SearchSongRow(
                                                track = track,
                                                highlightQuery = state.submittedQuery,
                                                isCurrent = currentTrackId == (track.videoId ?: track.id),
                                                isPlaying = isPlaying,
                                                onClick = { onSongClick(track) },
                                                onMoreClick = { onSongMoreClick(track) },
                                                shape = ListItemDefaults.segmentedShapes(index, listSongs.size).shape,
                                                modifier = Modifier.semantics {
                                                    contentDescription = "${track.title}, ${track.artist}, $posA11y"
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.artists.isNotEmpty()) {
                                item(key = "music_artists_section") {
                                    Column(
                                        modifier = Modifier.animateItem(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SearchSectionHeader(
                                            title = stringResource(R.string.search_section_artists),
                                            actionLabel = stringResource(R.string.search_see_all),
                                            onActionClick = { onChipSelected(MusicSearchFilter.ARTISTS) }
                                        )
                                        ArtistSearchRow(artists = state.artists, onArtistClick = onArtistClick)
                                    }
                                }
                            }

                            if (state.albums.isNotEmpty()) {
                                item(key = "music_albums_section") {
                                    Column(
                                        modifier = Modifier.animateItem(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SearchSectionHeader(
                                            title = stringResource(R.string.search_section_albums),
                                            actionLabel = stringResource(R.string.search_see_all),
                                            onActionClick = { onChipSelected(MusicSearchFilter.ALBUMS) }
                                        )
                                        AlbumSearchRow(albums = state.albums, onAlbumClick = onAlbumClick)
                                    }
                                }
                            }

                            if (state.playlists.isNotEmpty()) {
                                item(key = "music_playlists_section") {
                                    Column(
                                        modifier = Modifier.animateItem(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SearchSectionHeader(
                                            title = stringResource(R.string.search_section_playlists),
                                            actionLabel = stringResource(R.string.search_see_all),
                                            onActionClick = { onChipSelected(MusicSearchFilter.PLAYLISTS) }
                                        )
                                        PlaylistSearchRow(playlists = state.playlists, onPlaylistClick = onPlaylistClick)
                                    }
                                }
                            }
                        }

                        MusicSearchFilter.SONGS -> {
                            item(key = "music_only_songs_header") {
                                SearchSectionHeader(title = stringResource(R.string.search_section_songs))
                            }
                            itemsIndexed(
                                items = state.songs,
                                key = { _, track -> "only_song_${track.videoId ?: track.id}" },
                                contentType = { _, _ -> "music_song" }
                            ) { index, track ->
                                val posA11y = stringResource(
                                    R.string.search_result_position_a11y,
                                    index + 1,
                                    state.songs.size
                                )
                                SearchSongRow(
                                    track = track,
                                    highlightQuery = state.submittedQuery,
                                    isCurrent = currentTrackId == (track.videoId ?: track.id),
                                    isPlaying = isPlaying,
                                    onClick = { onSongClick(track) },
                                    onMoreClick = { onSongMoreClick(track) },
                                    shape = ListItemDefaults.segmentedShapes(index, state.songs.size).shape,
                                    modifier = Modifier
                                        .animateItem()
                                        .semantics {
                                            contentDescription = "${track.title}, ${track.artist}, $posA11y"
                                        }
                                )
                            }
                        }

                        MusicSearchFilter.ALBUMS -> {
                            item(key = "music_only_albums_header") {
                                SearchSectionHeader(title = stringResource(R.string.search_section_albums))
                            }
                            itemsIndexed(
                                items = state.albums,
                                key = { _, album -> "only_album_${album.browseId}" },
                                contentType = { _, _ -> "music_album" }
                            ) { index, album ->
                                val posA11y = stringResource(
                                    R.string.search_result_position_a11y,
                                    index + 1,
                                    state.albums.size
                                )
                                MusicAlbumListRow(
                                    album = album,
                                    highlightQuery = state.submittedQuery,
                                    onClick = { onAlbumClick(album) },
                                    shape = ListItemDefaults.segmentedShapes(index, state.albums.size).shape,
                                    modifier = Modifier
                                        .animateItem()
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "${album.title}, ${album.artist}, $posA11y"
                                        }
                                )
                            }
                        }

                        MusicSearchFilter.ARTISTS -> {
                            item(key = "music_only_artists_header") {
                                SearchSectionHeader(title = stringResource(R.string.search_section_artists))
                            }
                            itemsIndexed(
                                items = state.artists,
                                key = { _, artist -> "only_artist_${artist.browseId}" },
                                contentType = { _, _ -> "music_artist" }
                            ) { index, artist ->
                                val posA11y = stringResource(
                                    R.string.search_result_position_a11y,
                                    index + 1,
                                    state.artists.size
                                )
                                MusicArtistListRow(
                                    artist = artist,
                                    highlightQuery = state.submittedQuery,
                                    onClick = { onArtistClick(artist) },
                                    shape = ListItemDefaults.segmentedShapes(index, state.artists.size).shape,
                                    modifier = Modifier
                                        .animateItem()
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "${artist.name}, $posA11y"
                                        }
                                )
                            }
                        }

                        MusicSearchFilter.PLAYLISTS -> {
                            item(key = "music_only_playlists_header") {
                                SearchSectionHeader(title = stringResource(R.string.search_section_playlists))
                            }
                            itemsIndexed(
                                items = state.playlists,
                                key = { _, pl -> "only_playlist_${pl.playlistId}" },
                                contentType = { _, _ -> "music_playlist" }
                            ) { index, pl ->
                                val posA11y = stringResource(
                                    R.string.search_result_position_a11y,
                                    index + 1,
                                    state.playlists.size
                                )
                                MusicPlaylistListRow(
                                    playlist = pl,
                                    highlightQuery = state.submittedQuery,
                                    onClick = { onPlaylistClick(pl) },
                                    shape = ListItemDefaults.segmentedShapes(index, state.playlists.size).shape,
                                    modifier = Modifier
                                        .animateItem()
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "${pl.title}, $posA11y"
                                        }
                                )
                            }
                        }

                        MusicSearchFilter.VIDEOS -> {
                            item(key = "music_only_videos_header") {
                                SearchSectionHeader(title = stringResource(R.string.search_section_videos))
                            }
                            itemsIndexed(
                                items = state.videos,
                                key = { _, track -> "only_video_${track.videoId ?: track.id}" },
                                contentType = { _, _ -> "music_video" }
                            ) { index, track ->
                                val posA11y = stringResource(
                                    R.string.search_result_position_a11y,
                                    index + 1,
                                    state.videos.size
                                )
                                TrackListItem(
                                    track = track,
                                    highlightQuery = state.submittedQuery,
                                    onClick = { onSongClick(track) },
                                    onMoreClick = { onSongMoreClick(track) },
                                    modifier = Modifier
                                        .animateItem()
                                        .semantics {
                                            contentDescription = "${track.title}, ${track.artist}, $posA11y"
                                        }
                                )
                            }
                        }

                        MusicSearchFilter.FEATURED_PLAYLISTS -> {
                            item(key = "music_only_featured_header") {
                                SearchSectionHeader(title = stringResource(R.string.search_section_featured_playlists))
                            }
                            itemsIndexed(
                                items = state.featuredPlaylists,
                                key = { _, pl -> "only_featured_${pl.playlistId}" },
                                contentType = { _, _ -> "music_featured_playlist" }
                            ) { index, pl ->
                                val posA11y = stringResource(
                                    R.string.search_result_position_a11y,
                                    index + 1,
                                    state.featuredPlaylists.size
                                )
                                MusicPlaylistListRow(
                                    playlist = pl,
                                    highlightQuery = state.submittedQuery,
                                    onClick = { onPlaylistClick(pl) },
                                    shape = ListItemDefaults.segmentedShapes(index, state.featuredPlaylists.size).shape,
                                    modifier = Modifier
                                        .animateItem()
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "${pl.title}, $posA11y"
                                        }
                                )
                            }
                        }

                        MusicSearchFilter.PODCASTS -> {
                            item(key = "music_only_podcasts_header") {
                                SearchSectionHeader(title = stringResource(R.string.search_section_podcasts))
                            }
                            itemsIndexed(
                                items = state.podcasts,
                                key = { _, pl -> "only_podcast_${pl.playlistId}" },
                                contentType = { _, _ -> "music_podcast" }
                            ) { index, pl ->
                                val posA11y = stringResource(
                                    R.string.search_result_position_a11y,
                                    index + 1,
                                    state.podcasts.size
                                )
                                MusicPlaylistListRow(
                                    playlist = pl,
                                    highlightQuery = state.submittedQuery,
                                    onClick = { onPlaylistClick(pl) },
                                    shape = ListItemDefaults.segmentedShapes(index, state.podcasts.size).shape,
                                    modifier = Modifier
                                        .animateItem()
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "${pl.title}, $posA11y"
                                        }
                                )
                            }
                        }
                    }

                    if (state.isLoadingMore || state.loadMoreError) {
                        item(key = "music_pagination_footer") {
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
}

@Composable
private fun DidYouMeanLine(correction: String, onClick: () -> Unit) {
    val text = stringResource(R.string.search_did_you_mean, correction)
    val accent = MaterialTheme.colorScheme.primary
    val styled = buildAnnotatedString {
        append(text)
        val start = text.indexOf(correction)
        if (start >= 0) {
            addStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold), start, start + correction.length)
        }
    }
    AssistChip(
        onClick = onClick,
        label = { Text(text = styled, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(AssistChipDefaults.IconSize)
            )
        }
    )
}

@Composable
private fun MusicAlbumListRow(
    album: MusicAlbumItem,
    highlightQuery: String,
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .m3ExpressiveClickable(pressedScale = 0.98f, onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(56.dp).tsukiSharedArtwork(album.browseId)
            ) {
                val thumb = album.thumbnails.lastOrNull()
                if (!thumb.isNullOrBlank()) {
                    AsyncImage(
                        model = com.example.tsuki.ui.components.rememberListImageModel(thumb),
                        contentDescription = album.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                HighlightedText(
                    text = album.title,
                    query = highlightQuery,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = listOfNotNull(album.artist.takeIf { it.isNotBlank() }, album.year).joinToString(" • ")
                if (sub.isNotBlank()) {
                    HighlightedText(
                        text = sub,
                        query = highlightQuery,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicArtistListRow(
    artist: MusicArtistItem,
    highlightQuery: String,
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .m3ExpressiveClickable(pressedScale = 0.98f, onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(54.dp).tsukiSharedArtwork(artist.browseId)
            ) {
                val thumb = artist.thumbnails.lastOrNull()
                if (!thumb.isNullOrBlank()) {
                    AsyncImage(
                        model = com.example.tsuki.ui.components.rememberAvatarImageModel(thumb),
                        contentDescription = artist.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = artist.name.trim().firstOrNull()?.uppercase() ?: "A",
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
                    text = artist.name,
                    query = highlightQuery,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subscribersText = artist.subscribers
                if (!subscribersText.isNullOrBlank()) {
                    Text(
                        text = subscribersText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicPlaylistListRow(
    playlist: MusicPlaylistItem,
    highlightQuery: String,
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .m3ExpressiveClickable(pressedScale = 0.98f, onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(56.dp).tsukiSharedArtwork(playlist.playlistId)
            ) {
                val thumb = playlist.thumbnails.lastOrNull()
                if (!thumb.isNullOrBlank()) {
                    AsyncImage(
                        model = com.example.tsuki.ui.components.rememberListImageModel(thumb),
                        contentDescription = playlist.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(2.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                HighlightedText(
                    text = playlist.title,
                    query = highlightQuery,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val authorText = playlist.author
                if (!authorText.isNullOrBlank()) {
                    HighlightedText(
                        text = authorText,
                        query = highlightQuery,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MoodGenreTile(
    item: MusicMoodGenreItem,
    artworkUrl: String?,
    colorIndex: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (colorIndex % 3) {
        0 -> scheme.primaryContainer to scheme.onPrimaryContainer
        1 -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        else -> scheme.secondaryContainer to scheme.onSecondaryContainer
    }
    Surface(
        modifier = modifier
            .height(96.dp)
            .clip(MaterialTheme.shapes.large)
            .m3ExpressiveClickable(pressedScale = 0.97f, onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = container,
        contentColor = content
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmallEmphasized,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 14.dp, top = 12.dp, end = 64.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(64.dp)
                    .clip(MaterialShapes.Cookie9Sided.toShape())
                    .background(content.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                if (artworkUrl.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    AsyncImage(
                        model = com.example.tsuki.ui.components.rememberListImageModel(artworkUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
