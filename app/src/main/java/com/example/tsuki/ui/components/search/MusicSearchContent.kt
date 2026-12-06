package com.example.tsuki.ui.components.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.MusicPlaylistItem
import com.example.tsuki.network.MusicSearchFilter
import com.example.tsuki.search.SearchQueryPolicy
import com.example.tsuki.ui.components.AlbumSearchRow
import com.example.tsuki.ui.components.ArtistSearchRow
import com.example.tsuki.ui.components.PlaylistSearchRow
import com.example.tsuki.ui.components.TrackListItem
import com.example.tsuki.ui.components.m3ExpressiveClickable
import com.example.tsuki.ui.viewmodels.MusicSearchUiState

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
    modifier: Modifier = Modifier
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
        SearchChipItem(MusicSearchFilter.ALBUMS, stringResource(R.string.search_section_albums)),
        SearchChipItem(MusicSearchFilter.ARTISTS, stringResource(R.string.search_section_artists)),
        SearchChipItem(MusicSearchFilter.PLAYLISTS, stringResource(R.string.search_section_playlists))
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
            MusicSearchFilter.ALBUMS -> state.albums.isEmpty()
            MusicSearchFilter.ARTISTS -> state.artists.isEmpty()
            MusicSearchFilter.PLAYLISTS -> state.playlists.isEmpty()
        }

        when {
            state.showSuggestions && state.suggestions.isNotEmpty() -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)
                ) {
                    item(key = "music_suggestions") {
                        SearchSuggestions(
                            visible = true,
                            query = state.query,
                            suggestions = state.suggestions,
                            onSuggestionClick = onSuggestionClick
                        )
                    }
                }
            }

            !state.isOnline && (!state.hasSearched || visibleEmpty) -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)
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
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)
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
                }
            }

            (state.isSearching || activeChipLoading) && visibleEmpty -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)
                ) {
                    item(key = "music_loading") {
                        SearchLoadingSkeleton(isVideoStyle = false)
                    }
                }
            }

            state.error && visibleEmpty -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)
                ) {
                    item(key = "music_error") {
                        SearchErrorState(onRetry = onRetry)
                    }
                }
            }

            visibleEmpty -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)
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
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.partialError) {
                        item(key = "music_partial_error") {
                            SearchPartialErrorBanner()
                        }
                    }

                    when (activeChip) {
                        null -> {
                            val topSong = if (state.songs.size >= 2) state.songs.first() else null
                            val listSongs = if (topSong != null) state.songs.drop(1) else state.songs

                            if (topSong != null) {
                                item(key = "music_top_result_header") {
                                    SearchSectionHeader(
                                        title = stringResource(R.string.search_top_result),
                                        count = 1
                                    )
                                }
                                item(key = "music_top_result_${topSong.id}") {
                                    MusicTopResultHero(
                                        track = topSong,
                                        highlightQuery = state.submittedQuery,
                                        onPlayClick = { onSongClick(topSong) },
                                        onMoreClick = { onSongMoreClick(topSong) },
                                        modifier = Modifier.animateItem()
                                    )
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
                                            count = state.artists.size
                                        )
                                        ArtistSearchRow(
                                            artists = state.artists,
                                            onArtistClick = onArtistClick
                                        )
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
                                            count = state.albums.size
                                        )
                                        AlbumSearchRow(
                                            albums = state.albums,
                                            onAlbumClick = onAlbumClick
                                        )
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
                                            count = state.playlists.size
                                        )
                                        PlaylistSearchRow(
                                            playlists = state.playlists,
                                            onPlaylistClick = onPlaylistClick
                                        )
                                    }
                                }
                            }

                            if (listSongs.isNotEmpty()) {
                                item(key = "music_songs_header") {
                                    SearchSectionHeader(
                                        title = stringResource(R.string.search_section_songs),
                                        count = listSongs.size
                                    )
                                }
                                itemsIndexed(
                                    items = listSongs,
                                    key = { _, track -> "song_${track.videoId ?: track.id}" },
                                    contentType = { _, _ -> "music_song" }
                                ) { index, track ->
                                    val posA11y = stringResource(
                                        R.string.search_result_position_a11y,
                                        index + 1,
                                        listSongs.size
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
                        }

                        MusicSearchFilter.SONGS -> {
                            item(key = "music_only_songs_header") {
                                SearchSectionHeader(
                                    title = stringResource(R.string.search_section_songs),
                                    count = state.songs.size
                                )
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

                        MusicSearchFilter.ALBUMS -> {
                            item(key = "music_only_albums_header") {
                                SearchSectionHeader(
                                    title = stringResource(R.string.search_section_albums),
                                    count = state.albums.size
                                )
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
                                SearchSectionHeader(
                                    title = stringResource(R.string.search_section_artists),
                                    count = state.artists.size
                                )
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
                                SearchSectionHeader(
                                    title = stringResource(R.string.search_section_playlists),
                                    count = state.playlists.size
                                )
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
private fun MusicTopResultHero(
    track: MediaTrack,
    highlightQuery: String,
    onPlayClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .m3ExpressiveClickable(pressedScale = 0.98f, onClick = onPlayClick),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 92.dp)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AsyncImage(
                model = com.example.tsuki.ui.components.rememberListImageModel(track.artworkUrl),
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HighlightedText(
                    text = track.title,
                    query = highlightQuery,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                HighlightedText(
                    text = track.artist,
                    query = highlightQuery,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalIconButton(
                onClick = onPlayClick,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.common_play)
                )
            }
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.common_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MusicAlbumListRow(
    album: MusicAlbumItem,
    highlightQuery: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .m3ExpressiveClickable(pressedScale = 0.98f, onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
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
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(56.dp)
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
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .m3ExpressiveClickable(pressedScale = 0.98f, onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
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
                modifier = Modifier.size(54.dp)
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
                if (!artist.subscribers.isNullOrBlank()) {
                    Text(
                        text = artist.subscribers,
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
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .m3ExpressiveClickable(pressedScale = 0.98f, onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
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
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(56.dp)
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
                if (!playlist.author.isNullOrBlank()) {
                    HighlightedText(
                        text = playlist.author,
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
