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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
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
import com.example.tsuki.R
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.ui.components.ShimmerTrackListRows
import com.example.tsuki.ui.components.TrackListItem
import com.example.tsuki.ui.components.TsukiSelectOption
import com.example.tsuki.ui.components.TsukiSelectSheet
import com.example.tsuki.ui.viewmodels.LibraryPlaylistSort
import com.example.tsuki.ui.viewmodels.LibraryTrackSort

@Composable
internal fun LibraryPlaylistsSectionContent(
    likedTracks: List<MediaTrack>,
    downloadsCount: Int,
    localCount: Int,
    filteredPlaylists: List<LocalPlaylistManager.PlaylistSummary>,
    pagedPlaylists: LazyPagingItems<LocalPlaylistManager.PlaylistSummary>,
    moodGroups: List<Pair<String, List<MediaTrack>>>,
    searchQuery: String,
    isGridView: Boolean,
    playlistSort: LibraryPlaylistSort,
    context: Context,
    onPlaylistSortChange: (LibraryPlaylistSort) -> Unit,
    onToggleView: () -> Unit,
    onPlayLiked: () -> Unit,
    onOpenSection: (LibrarySection) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenMood: (String, List<MediaTrack>) -> Unit,
    onOpenPlaylist: (TSukiPlaylist) -> Unit,
    onRenamePlaylist: (LocalPlaylistManager.PlaylistSummary) -> Unit,
    onDeletePlaylist: (LocalPlaylistManager.PlaylistSummary) -> Unit
) {
    var showPlaylistSortMenu by remember { mutableStateOf(false) }
    val usePaging = pagedPlaylists.itemCount > 0
    val playlistCount = if (usePaging) pagedPlaylists.itemCount else filteredPlaylists.size
    val showCreate = searchQuery.isBlank()
    val leading = if (showCreate) 1 else 0
    val cellCount = playlistCount + leading
    val playlistAt: (Int) -> LocalPlaylistManager.PlaylistSummary? = { index ->
        if (usePaging) pagedPlaylists[index] else filteredPlaylists.getOrNull(index)
    }
    val playlistKey: (Int) -> String = { index ->
        val id = when {
            index !in 0 until playlistCount -> null
            usePaging -> pagedPlaylists.peek(index)?.id
            else -> filteredPlaylists.getOrNull(index)?.id
        }
        id?.toString() ?: "empty$index"
    }

    LazyColumn(
        contentPadding = PaddingValues(top = 4.dp, bottom = 160.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (searchQuery.isBlank()) {
            item(key = "overview", contentType = "overview") {
                LibraryOverviewCards(
                    likedTracks = likedTracks,
                    downloadsCount = downloadsCount,
                    localCount = localCount,
                    onPlayLiked = onPlayLiked,
                    onOpenSection = onOpenSection
                )
            }
        }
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
                            AssistChip(
                                onClick = { onOpenMood(mood, tracks) },
                                label = { Text("$mood · ${tracks.size}") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Label,
                                        contentDescription = null,
                                        modifier = Modifier.size(AssistChipDefaults.IconSize)
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    leadingIconContentColor = MaterialTheme.colorScheme.tertiary
                                ),
                                border = null
                            )
                        }
                    }
                }
            }
        }

        item(key = "playlists_toolbar", contentType = "toolbar") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.chan_playlists),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onToggleView) {
                    Icon(
                        imageVector = if (isGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                        contentDescription = stringResource(if (isGridView) R.string.lib_view_list else R.string.lib_view_grid)
                    )
                }
                Box {
                    IconButton(onClick = { showPlaylistSortMenu = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = stringResource(R.string.common_sort)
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

        if (filteredPlaylists.isEmpty() && !showCreate) {
            item(key = "playlists_filtered_empty") {
                Text(
                    text = stringResource(R.string.lib_search_empty, searchQuery.trim()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp)
                )
            }
        } else if (isGridView) {
            items(
                count = (cellCount + 1) / 2,
                key = { row -> "grid_${playlistKey(row * 2 - leading)}_${playlistKey(row * 2 + 1 - leading)}" },
                contentType = { "playlist_grid_row" }
            ) { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    for (cell in row * 2..row * 2 + 1) {
                        val index = cell - leading
                        val playlist = if (index in 0 until playlistCount) playlistAt(index) else null
                        if (index < 0) {
                            LibraryCreateGridCard(onClick = onCreatePlaylist, modifier = Modifier.weight(1f))
                        } else if (playlist != null) {
                            LibraryPlaylistGridCard(
                                playlist = playlist,
                                onOpen = { onOpenPlaylist(playlist.toDetail(context)) },
                                onRename = { onRenamePlaylist(playlist) },
                                onDelete = { onDeletePlaylist(playlist) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            if (showCreate) {
                item(key = "list_create", contentType = "playlist_list_create") {
                    Box(modifier = Modifier.padding(bottom = ListItemDefaults.SegmentedGap)) {
                        LibraryCreateListRow(count = cellCount, onClick = onCreatePlaylist)
                    }
                }
            }
            items(
                count = playlistCount,
                key = { index -> "list_${playlistKey(index)}" },
                contentType = { "playlist_list_row" }
            ) { index ->
                val playlist = playlistAt(index) ?: return@items
                Box(modifier = Modifier.padding(bottom = ListItemDefaults.SegmentedGap)) {
                    LibraryPlaylistListRow(
                        playlist = playlist,
                        index = index + leading,
                        count = cellCount,
                        onOpen = { onOpenPlaylist(playlist.toDetail(context)) },
                        onRename = { onRenamePlaylist(playlist) },
                        onDelete = { onDeletePlaylist(playlist) }
                    )
                }
            }
        }
    }
}

private fun LocalPlaylistManager.PlaylistSummary.toDetail(context: Context) = TSukiPlaylist(
    id = id.toString(),
    title = name,
    subtitle = context.getString(R.string.lib_local_subtitle, trackCount),
    thumbnailUrl = firstTrackThumbnail
)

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
            Column(modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = headerTitle, style = MaterialTheme.typography.titleLargeEmphasized, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            IconButton(onClick = onOpenDownloadManager) {
                                Icon(Icons.Rounded.Downloading, contentDescription = stringResource(R.string.dl_manager_title))
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { showTrackSortMenu = true }) {
                            Icon(imageVector = Icons.AutoMirrored.Rounded.Sort, contentDescription = stringResource(R.string.common_sort))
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
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { filteredTracks.firstOrNull()?.let { onTrackClick(it, filteredTracks) } },
                        enabled = filteredTracks.isNotEmpty(),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.common_play), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            val shuffled = filteredTracks.shuffled()
                            shuffled.firstOrNull()?.let { onTrackClick(it, shuffled) }
                        },
                        enabled = filteredTracks.isNotEmpty(),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.common_shuffle), maxLines = 1)
                    }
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
