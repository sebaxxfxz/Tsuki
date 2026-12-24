package com.example.tsuki.ui.screens

import com.example.tsuki.ui.components.TsukiSharedHost
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.tsuki.R
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.ui.components.AddToPlaylistSheet
import com.example.tsuki.ui.components.DownloadManagerSheet
import com.example.tsuki.ui.components.HomeRadialBackdrop
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.OfflineBanner
import com.example.tsuki.ui.components.TagSongSheet
import com.example.tsuki.ui.components.TsukiConfirmSheet
import com.example.tsuki.ui.components.TsukiInputSheet
import com.example.tsuki.ui.components.m3TabFluidTransition
import com.example.tsuki.ui.viewmodels.LibraryPlaylistSort
import com.example.tsuki.ui.viewmodels.LibraryTrackSort
import com.example.tsuki.ui.viewmodels.LibraryViewModel
import org.koin.compose.viewmodel.koinViewModel

enum class LibrarySection {
    PLAYLISTS, LIKED, DOWNLOADS, LOCAL
}

@Composable
fun LibraryScreen(
    localTracks: List<MediaTrack>,
    downloadedTracks: List<MediaTrack> = emptyList(),
    playerController: PlayerController? = null,
    onExpandPlayer: () -> Unit = {},
    onTrackClick: (MediaTrack, List<MediaTrack>) -> Unit,
    onSettingsClick: () -> Unit = {},
    initialSection: LibrarySection = LibrarySection.PLAYLISTS,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = koinViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isLoggedIn by viewModel.isLoggedIn.collectAsStateWithLifecycle()
    val cookie by viewModel.cookie.collectAsStateWithLifecycle()
    val visitorData by viewModel.visitorData.collectAsStateWithLifecycle()
    val dataSyncId by viewModel.dataSyncId.collectAsStateWithLifecycle()
    val syncLikedEnabled by viewModel.syncLikedEnabled.collectAsStateWithLifecycle()
    val pagedPlaylists = viewModel.pagedLocalPlaylists.collectAsLazyPagingItems()
    val pagedLocalFavorites = viewModel.pagedLocalFavorites.collectAsLazyPagingItems()

    var selectedTrackForPlaylist by remember { mutableStateOf<MediaTrack?>(null) }
    var tagTrackTarget by remember { mutableStateOf<MediaTrack?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var playlistToRename by remember { mutableStateOf<LocalPlaylistManager.PlaylistSummary?>(null) }
    var renamePlaylistName by remember { mutableStateOf("") }
    var playlistToDelete by remember { mutableStateOf<LocalPlaylistManager.PlaylistSummary?>(null) }
    var selectedPlaylistForDetail by remember { mutableStateOf<TSukiPlaylist?>(null) }
    var selectedMoodTracks by remember { mutableStateOf<List<MediaTrack>>(emptyList()) }

    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isGridView by rememberSaveable { mutableStateOf(true) }
    var playlistSort by rememberSaveable { mutableStateOf(LibraryPlaylistSort.RECENT) }
    var trackSort by rememberSaveable { mutableStateOf(LibraryTrackSort.ORIGINAL) }
    var selectedSection by remember(initialSection) { mutableStateOf(initialSection) }
    var showDownloadManager by rememberSaveable { mutableStateOf(false) }
    val downloadQueue by viewModel.downloadEngine.downloadQueue.collectAsStateWithLifecycle()

    LaunchedEffect(downloadedTracks, downloadQueue.size, showDownloadManager) {
        viewModel.refreshDownloadStorage()
    }
    LaunchedEffect(selectedSection) {
        viewModel.refreshPlaylistSummaries()
    }
    LaunchedEffect(searchQuery) {
        viewModel.updateSearchQuery(searchQuery)
    }
    LaunchedEffect(playlistSort) {
        viewModel.updatePlaylistSort(playlistSort)
    }
    LaunchedEffect(trackSort) {
        viewModel.updateTrackSort(trackSort)
    }

    val filteredPlaylists = remember(state.playlistSummaries, searchQuery, playlistSort) {
        state.filteredPlaylists(searchQuery, playlistSort)
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TsukiSharedHost(
            target = selectedPlaylistForDetail,
            contentKey = { it?.let { pl -> "pl_${pl.id}" } ?: "base" },
            depthOf = { if (it == null) 0 else 1 }
        ) { detail ->
        if (detail == null) Box(modifier = Modifier.fillMaxSize()) {
        HomeRadialBackdrop(modifier = Modifier.align(Alignment.TopCenter))

        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.lib_collection_kicker).uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.lib_title),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(
                        onClick = {
                            if (isSearchOpen) {
                                isSearchOpen = false
                                searchQuery = ""
                            } else {
                                isSearchOpen = true
                            }
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (isSearchOpen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (isSearchOpen) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = if (isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = stringResource(if (isSearchOpen) R.string.home_close_search else R.string.common_search),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (selectedSection == LibrarySection.PLAYLISTS) {
                        FilledTonalIconButton(
                            onClick = { isGridView = !isGridView },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(
                                imageVector = if (isGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                                contentDescription = stringResource(if (isGridView) R.string.lib_view_list else R.string.lib_view_grid),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        FilledTonalIconButton(
                            onClick = { showCreatePlaylistDialog = true },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.lib_create_playlist),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isSearchOpen,
                enter = expandVertically(M3MotionTokens.spatialDefault()) + fadeIn(),
                exit = shrinkVertically(M3MotionTokens.spatialFast()) + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    TextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.lib_search_placeholder)) },
                        leadingIcon = { Icon(imageVector = Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(imageVector = Icons.Rounded.Clear, contentDescription = stringResource(R.string.common_clear))
                                }
                            }
                        },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (!isSearchOpen) {
                val downloadsSubtitle = if (state.downloadStorageMb > 0) "${downloadedTracks.size} • ${state.downloadStorageMb} MB" else downloadedTracks.size.toString()
                val likedSubtitle = if (state.isLoadingLiked && state.likedTracks.isEmpty()) "…" else state.likedTracks.size.toString()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        LibrarySectionTile(
                            title = stringResource(R.string.lib_local_playlists),
                            subtitle = state.playlistSummaries.size.toString(),
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            accentContainer = MaterialTheme.colorScheme.primaryContainer,
                            accentOnContainer = MaterialTheme.colorScheme.onPrimaryContainer,
                            selected = selectedSection == LibrarySection.PLAYLISTS,
                            onClick = { selectedSection = LibrarySection.PLAYLISTS },
                            modifier = Modifier.weight(1f)
                        )
                        LibrarySectionTile(
                            title = stringResource(R.string.common_likes),
                            subtitle = likedSubtitle,
                            icon = Icons.Rounded.Favorite,
                            accentContainer = MaterialTheme.colorScheme.tertiaryContainer,
                            accentOnContainer = MaterialTheme.colorScheme.onTertiaryContainer,
                            selected = selectedSection == LibrarySection.LIKED,
                            onClick = { selectedSection = LibrarySection.LIKED },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        LibrarySectionTile(
                            title = stringResource(R.string.lib_downloads),
                            subtitle = downloadsSubtitle,
                            icon = Icons.Rounded.DownloadDone,
                            accentContainer = MaterialTheme.colorScheme.secondaryContainer,
                            accentOnContainer = MaterialTheme.colorScheme.onSecondaryContainer,
                            selected = selectedSection == LibrarySection.DOWNLOADS,
                            onClick = { selectedSection = LibrarySection.DOWNLOADS },
                            modifier = Modifier.weight(1f)
                        )
                        LibrarySectionTile(
                            title = stringResource(R.string.music_source_local),
                            subtitle = localTracks.size.toString(),
                            icon = Icons.Rounded.Folder,
                            accentContainer = MaterialTheme.colorScheme.surfaceContainerHighest,
                            accentOnContainer = MaterialTheme.colorScheme.onSurfaceVariant,
                            selected = selectedSection == LibrarySection.LOCAL,
                            onClick = { selectedSection = LibrarySection.LOCAL },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), modifier = Modifier.fillMaxWidth()) {
                    item { LibraryCompactTab(stringResource(R.string.chan_playlists), state.playlistSummaries.size, Icons.AutoMirrored.Rounded.QueueMusic, selectedSection == LibrarySection.PLAYLISTS) { selectedSection = LibrarySection.PLAYLISTS } }
                    item { LibraryCompactTab(stringResource(R.string.common_likes), if (state.isLoadingLiked && state.likedTracks.isEmpty()) -1 else state.likedTracks.size, Icons.Rounded.Favorite, selectedSection == LibrarySection.LIKED) { selectedSection = LibrarySection.LIKED } }
                    item { LibraryCompactTab(stringResource(R.string.lib_downloads), downloadedTracks.size, Icons.Rounded.DownloadDone, selectedSection == LibrarySection.DOWNLOADS) { selectedSection = LibrarySection.DOWNLOADS } }
                    item { LibraryCompactTab(stringResource(R.string.music_source_local), localTracks.size, Icons.Rounded.Folder, selectedSection == LibrarySection.LOCAL) { selectedSection = LibrarySection.LOCAL } }
                }
            }

            OfflineBanner(visible = !isOnline)

            val reducedMotion = com.example.tsuki.ui.player.rememberReducedMotion()
            AnimatedContent(
                targetState = selectedSection,
                transitionSpec = { m3TabFluidTransition(isForward = targetState.ordinal >= initialState.ordinal, reducedMotion = reducedMotion) },
                modifier = Modifier.weight(1f),
                label = "LibrarySectionContent"
            ) { section ->
                if (section == LibrarySection.PLAYLISTS) {
                    LibraryPlaylistsSectionContent(
                        playlistSummaries = state.playlistSummaries,
                        filteredPlaylists = filteredPlaylists,
                        pagedPlaylists = pagedPlaylists,
                        moodGroups = state.moodGroups,
                        searchQuery = searchQuery,
                        isGridView = isGridView,
                        playlistSort = playlistSort,
                        context = context,
                        onPlaylistSortChange = { playlistSort = it },
                        onCreatePlaylist = { showCreatePlaylistDialog = true },
                        onOpenMood = { mood, tracks ->
                            selectedMoodTracks = tracks
                            selectedPlaylistForDetail = TSukiPlaylist(
                                id = "mood:${mood.lowercase()}",
                                title = mood,
                                subtitle = context.getString(R.string.lib_tags_subtitle, tracks.size),
                                thumbnailUrl = tracks.firstOrNull()?.artworkUrl
                            )
                        },
                        onOpenPlaylist = { selectedPlaylistForDetail = it },
                        onRenamePlaylist = { pl ->
                            renamePlaylistName = pl.name
                            playlistToRename = pl
                        },
                        onDeletePlaylist = { playlistToDelete = it }
                    )
                } else {
                    val rawList = when (section) {
                        LibrarySection.PLAYLISTS -> emptyList()
                        LibrarySection.LIKED -> state.likedTracks
                        LibrarySection.DOWNLOADS -> downloadedTracks
                        LibrarySection.LOCAL -> localTracks
                    }
                    val filteredTracks = remember(rawList, searchQuery, trackSort) {
                        state.filteredTracks(rawList, searchQuery, trackSort)
                    }
                    LibraryTracksSectionContent(
                        section = section,
                        rawList = rawList,
                        filteredTracks = filteredTracks,
                        pagedLocalTracks = if (section == LibrarySection.LIKED && !state.isUsingRemoteLiked) pagedLocalFavorites else null,
                        isLoadingLiked = state.isLoadingLiked,
                        isLoggedIn = isLoggedIn,
                        syncLikedEnabled = syncLikedEnabled,
                        downloadStorageMb = state.downloadStorageMb,
                        searchQuery = searchQuery,
                        trackSort = trackSort,
                        onTrackSortChange = { trackSort = it },
                        onSettingsClick = onSettingsClick,
                        onTrackClick = onTrackClick,
                        onTrackMoreClick = { selectedTrackForPlaylist = it },
                        pendingDownloads = downloadQueue.size,
                        onOpenDownloadManager = { showDownloadManager = true }
                    )
                }
            }
        }
        } else PlaylistDetailScreen(
            playlist = detail,
            innerTubeClient = viewModel.innerTubeClient,
            cookie = cookie,
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            playerController = playerController,
            onTrackClick = { track -> onTrackClick(track, listOf(track)) },
            onExpandPlayer = onExpandPlayer,
            onBack = { selectedPlaylistForDetail = null },
            initialTracks = if (detail.id.startsWith("mood:")) selectedMoodTracks else null
        )
        }

        if (showDownloadManager) {
            DownloadManagerSheet(
                queue = downloadQueue,
                storageMb = state.downloadStorageMb,
                onDismiss = { showDownloadManager = false },
                onPauseAll = viewModel.downloadEngine::pauseAll,
                onResumeAll = viewModel.downloadEngine::resumeAll,
                onClearFailed = viewModel.downloadEngine::clearFailed,
                onRetry = viewModel.downloadEngine::retryDownload,
                onCancel = viewModel.downloadEngine::cancelDownload
            )
        }

        if (showCreatePlaylistDialog) {
            TsukiInputSheet(
                title = stringResource(R.string.lib_new_playlist),
                value = newPlaylistName,
                onValueChange = { newPlaylistName = it },
                label = stringResource(R.string.lib_playlist_name),
                confirmLabel = stringResource(R.string.common_create),
                cancelLabel = stringResource(R.string.common_cancel),
                confirmEnabled = newPlaylistName.isNotBlank(),
                onDismiss = {
                    showCreatePlaylistDialog = false
                    newPlaylistName = ""
                },
                onConfirm = {
                    viewModel.createPlaylist(newPlaylistName) {
                        newPlaylistName = ""
                        showCreatePlaylistDialog = false
                    }
                }
            )
        }

        playlistToRename?.let { target ->
            TsukiInputSheet(
                title = stringResource(R.string.pld_rename_title),
                value = renamePlaylistName,
                onValueChange = { renamePlaylistName = it },
                label = stringResource(R.string.lib_playlist_name),
                confirmLabel = stringResource(R.string.common_save),
                cancelLabel = stringResource(R.string.common_cancel),
                confirmEnabled = renamePlaylistName.isNotBlank(),
                onDismiss = {
                    playlistToRename = null
                    renamePlaylistName = ""
                },
                onConfirm = {
                    viewModel.renamePlaylist(target.id, renamePlaylistName) {
                        playlistToRename = null
                        renamePlaylistName = ""
                    }
                }
            )
        }

        playlistToDelete?.let { target ->
            TsukiConfirmSheet(
                title = stringResource(R.string.lib_delete_playlist),
                message = stringResource(R.string.lib_delete_confirm, target.name),
                confirmLabel = stringResource(R.string.common_delete),
                cancelLabel = stringResource(R.string.common_cancel),
                destructive = true,
                onDismiss = { playlistToDelete = null },
                onConfirm = {
                    viewModel.deletePlaylist(target.id) {
                        playlistToDelete = null
                    }
                }
            )
        }

        selectedTrackForPlaylist?.let { track ->
            AddToPlaylistSheet(
                track = track,
                onDismiss = { selectedTrackForPlaylist = null },
                onTag = {
                    tagTrackTarget = selectedTrackForPlaylist
                    selectedTrackForPlaylist = null
                }
            )
        }

        tagTrackTarget?.let { track ->
            TagSongSheet(track = track, onDismiss = { tagTrackTarget = null })
        }
    }
}
