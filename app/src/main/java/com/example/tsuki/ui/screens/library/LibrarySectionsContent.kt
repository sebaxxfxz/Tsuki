package com.example.tsuki.ui.screens

import android.content.Context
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.example.tsuki.R
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.ui.components.ShimmerTrackListRows
import com.example.tsuki.ui.components.TrackListItem
import com.example.tsuki.ui.components.TsukiSelectOption
import com.example.tsuki.ui.components.TsukiSelectSheet
import com.example.tsuki.ui.components.m3PressBounce
import com.example.tsuki.ui.viewmodels.LibraryPlaylistSort
import com.example.tsuki.ui.viewmodels.LibraryTrackSort

@Composable
internal fun LibraryPlaylistsSectionContent(
    playlistSummaries: List<LocalPlaylistManager.PlaylistSummary>,
    filteredPlaylists: List<LocalPlaylistManager.PlaylistSummary>,
    pagedPlaylists: LazyPagingItems<LocalPlaylistManager.PlaylistSummary>,
    moodGroups: List<Pair<String, List<MediaTrack>>>,
    searchQuery: String,
    isGridView: Boolean,
    playlistSort: LibraryPlaylistSort,
    context: Context,
    onPlaylistSortChange: (LibraryPlaylistSort) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenMood: (String, List<MediaTrack>) -> Unit,
    onOpenPlaylist: (TSukiPlaylist) -> Unit,
    onRenamePlaylist: (LocalPlaylistManager.PlaylistSummary) -> Unit,
    onDeletePlaylist: (LocalPlaylistManager.PlaylistSummary) -> Unit
) {
    if (playlistSummaries.isEmpty() && moodGroups.isEmpty()) {
        LibraryEmptyState(
            icon = Icons.Rounded.LibraryMusic,
            title = stringResource(R.string.lib_empty),
            description = stringResource(R.string.lib_empty_playlists_hint),
            actionLabel = stringResource(R.string.lib_create_playlist),
            actionIcon = Icons.Rounded.Add,
            onAction = onCreatePlaylist
        )
        return
    }

    var showPlaylistSortMenu by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(top = 4.dp, bottom = 128.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (moodGroups.isNotEmpty() && searchQuery.isBlank()) {
            item(key = "moods_section", contentType = "moods") {
                Column(modifier = Modifier.padding(bottom = 8.dp)) {
                    Text(
                        text = stringResource(R.string.lib_by_mood),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(moodGroups.size, key = { moodGroups[it].first }) { index ->
                            val (mood, tracks) = moodGroups[index]
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.m3PressBounce(targetScale = 0.94f) {
                                    onOpenMood(mood, tracks)
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Label,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = mood,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = tracks.size.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "playlists_toolbar", contentType = "toolbar") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.lib_local_playlists),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (filteredPlaylists.isNotEmpty()) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                text = filteredPlaylists.size.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Box {
                    FilledTonalIconButton(
                        onClick = { showPlaylistSortMenu = true },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = stringResource(R.string.common_sort),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (showPlaylistSortMenu) {
                        TsukiSelectSheet(
                            title = stringResource(R.string.common_sort),
                            options = listOf(
                                TsukiSelectOption(stringResource(R.string.pld_sort_recent), playlistSort == LibraryPlaylistSort.RECENT) { onPlaylistSortChange(LibraryPlaylistSort.RECENT) },
                                TsukiSelectOption(stringResource(R.string.pld_sort_title), playlistSort == LibraryPlaylistSort.NAME) { onPlaylistSortChange(LibraryPlaylistSort.NAME) },
                                TsukiSelectOption(stringResource(R.string.lib_sort_most_songs), playlistSort == LibraryPlaylistSort.COUNT) { onPlaylistSortChange(LibraryPlaylistSort.COUNT) }
                            ),
                            onDismiss = { showPlaylistSortMenu = false }
                        )
                    }
                }
            }
        }

        if (filteredPlaylists.isEmpty()) {
            item(key = "playlists_filtered_empty") {
                if (searchQuery.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.lib_search_empty, searchQuery.trim()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp)
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Text(
                                text = stringResource(R.string.lib_empty_playlists_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(12.dp))
                            FilledTonalButton(onClick = onCreatePlaylist) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.lib_create_playlist))
                            }
                        }
                    }
                }
            }
        } else if (isGridView) {
            val usePaging = pagedPlaylists.itemCount > 0
            if (usePaging) {
                val rowCount = (pagedPlaylists.itemCount + 1) / 2
                items(
                    count = rowCount,
                    key = { rowIndex ->
                        val firstId = pagedPlaylists.peek(rowIndex * 2)?.id ?: rowIndex
                        val secondId = if (rowIndex * 2 + 1 < pagedPlaylists.itemCount) pagedPlaylists.peek(rowIndex * 2 + 1)?.id else null
                        "paged_grid_${firstId}_${secondId ?: "none"}"
                    },
                    contentType = { "playlist_grid_row" }
                ) { rowIndex ->
                    val left = pagedPlaylists[rowIndex * 2]
                    val right = if (rowIndex * 2 + 1 < pagedPlaylists.itemCount) pagedPlaylists[rowIndex * 2 + 1] else null
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        if (left != null) {
                            LibraryPlaylistGridCard(
                                playlist = left,
                                onOpen = {
                                    onOpenPlaylist(TSukiPlaylist(left.id.toString(), left.name, context.getString(R.string.lib_local_subtitle, left.trackCount), left.firstTrackThumbnail))
                                },
                                onRename = { onRenamePlaylist(left) },
                                onDelete = { onDeletePlaylist(left) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (right != null) {
                            LibraryPlaylistGridCard(
                                playlist = right,
                                onOpen = {
                                    onOpenPlaylist(TSukiPlaylist(right.id.toString(), right.name, context.getString(R.string.lib_local_subtitle, right.trackCount), right.firstTrackThumbnail))
                                },
                                onRename = { onRenamePlaylist(right) },
                                onDelete = { onDeletePlaylist(right) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            } else {
                val rows = filteredPlaylists.chunked(2)
                items(items = rows, key = { row -> row.joinToString("_") { it.id.toString() } }, contentType = { "playlist_grid_row" }) { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        for (pl in row) {
                            LibraryPlaylistGridCard(
                                playlist = pl,
                                onOpen = {
                                    onOpenPlaylist(TSukiPlaylist(pl.id.toString(), pl.name, context.getString(R.string.lib_local_subtitle, pl.trackCount), pl.firstTrackThumbnail))
                                },
                                onRename = { onRenamePlaylist(pl) },
                                onDelete = { onDeletePlaylist(pl) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            if (pagedPlaylists.itemCount > 0) {
                items(
                    count = pagedPlaylists.itemCount,
                    key = pagedPlaylists.itemKey { it.id },
                    contentType = pagedPlaylists.itemContentType { "playlist_list_row" }
                ) { index ->
                    val pl = pagedPlaylists[index] ?: return@items
                    LibraryPlaylistListRow(
                        playlist = pl,
                        onOpen = {
                            onOpenPlaylist(TSukiPlaylist(pl.id.toString(), pl.name, context.getString(R.string.lib_local_subtitle, pl.trackCount), pl.firstTrackThumbnail))
                        },
                        onRename = { onRenamePlaylist(pl) },
                        onDelete = { onDeletePlaylist(pl) }
                    )
                }
            } else {
                items(items = filteredPlaylists, key = { it.id }, contentType = { "playlist_list_row" }) { pl ->
                    LibraryPlaylistListRow(
                        playlist = pl,
                        onOpen = {
                            onOpenPlaylist(TSukiPlaylist(pl.id.toString(), pl.name, context.getString(R.string.lib_local_subtitle, pl.trackCount), pl.firstTrackThumbnail))
                        },
                        onRename = { onRenamePlaylist(pl) },
                        onDelete = { onDeletePlaylist(pl) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun LibraryTracksSectionContent(
    section: LibrarySection,
    rawList: List<MediaTrack>,
    filteredTracks: List<MediaTrack>,
    pagedLocalTracks: LazyPagingItems<MediaTrack>? = null,
    isLoadingLiked: Boolean,
    isLoggedIn: Boolean,
    syncLikedEnabled: Boolean,
    downloadStorageMb: Int,
    searchQuery: String,
    trackSort: LibraryTrackSort,
    onTrackSortChange: (LibraryTrackSort) -> Unit,
    onSettingsClick: () -> Unit,
    onTrackClick: (MediaTrack, List<MediaTrack>) -> Unit,
    onTrackMoreClick: (MediaTrack) -> Unit,
    pendingDownloads: Int,
    onOpenDownloadManager: () -> Unit
) {
    if (section == LibrarySection.LIKED && isLoadingLiked && rawList.isEmpty()) {
        ShimmerTrackListRows(modifier = Modifier.padding(top = 12.dp), rowCount = 8)
        return
    }
    if (rawList.isEmpty()) {
        val emptyIcon = when (section) {
            LibrarySection.PLAYLISTS -> Icons.Rounded.LibraryMusic
            LibrarySection.LIKED -> Icons.Rounded.FavoriteBorder
            LibrarySection.DOWNLOADS -> Icons.Rounded.Download
            LibrarySection.LOCAL -> Icons.Rounded.Folder
        }
        val emptyTitle = when (section) {
            LibrarySection.PLAYLISTS -> stringResource(R.string.lib_empty)
            LibrarySection.LIKED -> stringResource(R.string.lib_empty_no_likes)
            LibrarySection.DOWNLOADS -> stringResource(R.string.lib_empty_no_downloads)
            LibrarySection.LOCAL -> stringResource(R.string.lib_empty_no_local)
        }
        val emptyDesc = when (section) {
            LibrarySection.PLAYLISTS -> stringResource(R.string.lib_empty_playlists_hint)
            LibrarySection.LIKED -> if (!isLoggedIn) stringResource(R.string.lib_login_likes) else stringResource(R.string.lib_likes_hint)
            LibrarySection.DOWNLOADS -> stringResource(R.string.lib_downloads_hint)
            LibrarySection.LOCAL -> stringResource(R.string.lib_local_hint)
        }
        LibraryEmptyState(
            icon = emptyIcon,
            title = emptyTitle,
            description = emptyDesc,
            actionLabel = when {
                section == LibrarySection.DOWNLOADS -> stringResource(R.string.dl_manager_title)
                section == LibrarySection.LIKED && !isLoggedIn -> stringResource(R.string.lib_open_settings)
                else -> null
            },
            actionIcon = null,
            onAction = when {
                section == LibrarySection.DOWNLOADS -> onOpenDownloadManager
                section == LibrarySection.LIKED && !isLoggedIn -> onSettingsClick
                else -> null
            }
        )
        return
    }

    var showTrackSortMenu by remember { mutableStateOf(false) }
    val headerTitle = when (section) {
        LibrarySection.LIKED -> stringResource(R.string.common_likes)
        LibrarySection.DOWNLOADS -> stringResource(R.string.lib_offline)
        LibrarySection.LOCAL -> stringResource(R.string.music_source_local)
        LibrarySection.PLAYLISTS -> ""
    }
    val songsLabel = pluralStringResource(R.plurals.songs_count, filteredTracks.size, filteredTracks.size)
    val headerSubtitle = when (section) {
        LibrarySection.LIKED -> {
            val source = stringResource(if (isLoggedIn && syncLikedEnabled) R.string.music_source_ytm else R.string.music_source_local)
            "$songsLabel • $source"
        }
        LibrarySection.DOWNLOADS -> stringResource(R.string.lib_offline_storage, songsLabel, downloadStorageMb)
        LibrarySection.LOCAL -> songsLabel
        LibrarySection.PLAYLISTS -> ""
    }

    LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = 128.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "track_actions_header", contentType = "toolbar") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = headerTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    Text(
                        text = headerSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (section == LibrarySection.DOWNLOADS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (section == LibrarySection.DOWNLOADS) {
                    BadgedBox(badge = { if (pendingDownloads > 0) Badge { Text("$pendingDownloads") } }) {
                        FilledTonalIconButton(onClick = onOpenDownloadManager) {
                            Icon(Icons.Rounded.Downloading, contentDescription = stringResource(R.string.dl_manager_title), modifier = Modifier.size(20.dp))
                        }
                    }
                }
                Box {
                    FilledTonalIconButton(
                        onClick = { showTrackSortMenu = true },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Rounded.Sort, contentDescription = stringResource(R.string.common_sort), modifier = Modifier.size(20.dp))
                    }
                    if (showTrackSortMenu) {
                        TsukiSelectSheet(
                            title = stringResource(R.string.common_sort),
                            options = listOf(
                                TsukiSelectOption(stringResource(R.string.pld_sort_recent), trackSort == LibraryTrackSort.ORIGINAL) { onTrackSortChange(LibraryTrackSort.ORIGINAL) },
                                TsukiSelectOption(stringResource(R.string.pld_sort_title), trackSort == LibraryTrackSort.TITLE) { onTrackSortChange(LibraryTrackSort.TITLE) },
                                TsukiSelectOption(stringResource(R.string.pld_sort_artist), trackSort == LibraryTrackSort.ARTIST) { onTrackSortChange(LibraryTrackSort.ARTIST) }
                            ),
                            onDismiss = { showTrackSortMenu = false }
                        )
                    }
                }
                FilledTonalIconButton(
                    onClick = { if (filteredTracks.isNotEmpty()) onTrackClick(filteredTracks.first(), filteredTracks) },
                    enabled = filteredTracks.isNotEmpty(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.common_play), modifier = Modifier.size(22.dp))
                }
                FilledTonalButton(
                    onClick = {
                        if (filteredTracks.isNotEmpty()) {
                            val shuffled = filteredTracks.shuffled()
                            onTrackClick(shuffled.first(), shuffled)
                        }
                    },
                    enabled = filteredTracks.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.common_shuffle))
                }
            }
        }
        if (filteredTracks.isEmpty() && searchQuery.isNotBlank()) {
            item(key = "search_empty") {
                Text(
                    text = stringResource(R.string.lib_search_empty, searchQuery.trim()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp)
                )
            }
        } else if (pagedLocalTracks != null && pagedLocalTracks.itemCount > 0) {
            items(
                count = pagedLocalTracks.itemCount,
                key = { index ->
                    val peek = pagedLocalTracks.peek(index)
                    "${peek?.id ?: "item"}_$index"
                },
                contentType = pagedLocalTracks.itemContentType { "track_item" }
            ) { index ->
                val track = pagedLocalTracks[index] ?: return@items
                val queue = pagedLocalTracks.itemSnapshotList.items.ifEmpty { filteredTracks }
                TrackListItem(
                    track = track,
                    onClick = { onTrackClick(track, queue) },
                    onMoreClick = { onTrackMoreClick(track) }
                )
            }
        } else {
            itemsIndexed(items = filteredTracks, key = { index, track -> "${track.id}_$index" }, contentType = { _, _ -> "track_item" }) { _, track ->
                TrackListItem(
                    track = track,
                    onClick = { onTrackClick(track, filteredTracks) },
                    onMoreClick = { onTrackMoreClick(track) }
                )
            }
        }
    }
}
