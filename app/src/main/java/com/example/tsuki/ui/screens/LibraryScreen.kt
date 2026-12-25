package com.example.tsuki.ui.screens

import com.example.tsuki.ui.components.TsukiSharedHost
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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

@OptIn(ExperimentalMaterial3Api::class)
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

    val searchFocus = remember { FocusRequester() }
    val closeSearch = {
        isSearchOpen = false
        searchQuery = ""
    }
    BackHandler(enabled = isSearchOpen && selectedPlaylistForDetail == null, onBack = closeSearch)

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TsukiSharedHost(
            target = selectedPlaylistForDetail,
            contentKey = { it?.let { pl -> "pl_${pl.id}" } ?: "base" },
            depthOf = { if (it == null) 0 else 1 }
        ) { detail ->
        if (detail == null) Box(modifier = Modifier.fillMaxSize()) {
        HomeRadialBackdrop(modifier = Modifier.align(Alignment.TopCenter))

        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    if (isSearchOpen) {
                        LaunchedEffect(Unit) { searchFocus.requestFocus() }
                        TextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.lib_search_placeholder)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.common_clear))
                                    }
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge,
                            shape = CircleShape,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp)
                                .focusRequester(searchFocus)
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.lib_title),
                            style = MaterialTheme.typography.headlineMediumEmphasized
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { if (isSearchOpen) closeSearch() else isSearchOpen = true }) {
                        Icon(
                            imageVector = if (isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = stringResource(if (isSearchOpen) R.string.home_close_search else R.string.common_search)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )

            LibrarySectionSelector(
                selected = selectedSection,
                counts = mapOf(
                    LibrarySection.PLAYLISTS to state.playlistSummaries.size,
                    LibrarySection.LIKED to state.likedTracks.size.takeUnless { it == 0 && state.isLoadingLiked },
                    LibrarySection.DOWNLOADS to downloadedTracks.size,
                    LibrarySection.LOCAL to localTracks.size
                ),
                onSelect = { selectedSection = it }
            )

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
                        likedTracks = state.likedTracks,
                        downloadsCount = downloadedTracks.size,
                        localCount = localTracks.size,
                        filteredPlaylists = filteredPlaylists,
                        pagedPlaylists = pagedPlaylists,
                        moodGroups = state.moodGroups,
                        searchQuery = searchQuery,
                        isGridView = isGridView,
                        playlistSort = playlistSort,
                        context = context,
                        onPlaylistSortChange = { playlistSort = it },
                        onToggleView = { isGridView = !isGridView },
                        onPlayLiked = { state.likedTracks.firstOrNull()?.let { onTrackClick(it, state.likedTracks) } },
                        onOpenSection = { selectedSection = it },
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
