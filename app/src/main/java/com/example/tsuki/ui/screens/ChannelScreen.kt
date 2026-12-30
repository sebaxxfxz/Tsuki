package com.example.tsuki.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.data.local.normalizedPlaylistId
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.TSukiInnerTubeClient.ChannelTabKind
import com.example.tsuki.search.SearchQueryPolicy
import com.example.tsuki.ui.components.parallaxTopBarScrim
import com.example.tsuki.ui.components.parallaxTopBarTitle
import com.example.tsuki.ui.components.search.TsukiSearchField
import kotlinx.coroutines.flow.filter

private val ChannelHeaderScrollHeight = 200.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(
    channelId: String,
    channelName: String?,
    subscriberText: String?,
    avatarUrl: String?,
    onPlayVideo: (MediaTrack, List<MediaTrack>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPlayPlaylistTrack: ((MediaTrack, List<MediaTrack>, String) -> Unit)? = null,
    viewModel: com.example.tsuki.ui.viewmodels.ChannelViewModel = org.koin.compose.viewmodel.koinViewModel(key = "ch_$channelId")
) {
    val innerTube = viewModel.innerTube
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(channelId) { viewModel.bindChannel(channelId) }

    val metadata = state.metadata
    val selectedTabKind = state.selectedTabKind
    var channelSearchQuery by rememberSaveable(channelId) { mutableStateOf("") }
    var isSearchOpen by rememberSaveable(channelId) { mutableStateOf(false) }
    var autoSearchPagesLoaded by remember(channelId, channelSearchQuery) { mutableStateOf(0) }
    var openChannelPlaylist by remember(channelId) { mutableStateOf<TSukiInnerTubeClient.ChannelPlaylist?>(null) }

    fun closeSearch() {
        isSearchOpen = false
        channelSearchQuery = ""
    }

    BackHandler {
        when {
            openChannelPlaylist != null -> openChannelPlaylist = null
            isSearchOpen -> closeSearch()
            else -> onBack()
        }
    }

    LaunchedEffect(channelId, selectedTabKind, metadata?.aboutContinuationToken) {
        viewModel.ensureTabLoaded(selectedTabKind)
    }

    val unknownName = stringResource(R.string.chan_title_fallback)
    val effectiveName = state.effectiveName(channelName, unknownName)
    val effectiveAvatar = metadata?.avatarUrl?.takeIf { it.isNotBlank() } ?: avatarUrl?.takeIf { it.isNotBlank() }
    val effectiveSubs = metadata?.subscriberText ?: subscriberText ?: ""
    val listState = rememberLazyListState()

    val isNearListEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 3
        }
    }
    val pageToken = when (selectedTabKind) {
        ChannelTabKind.VIDEOS -> state.videosContinuation.takeIf { channelSearchQuery.isBlank() }
        ChannelTabKind.SHORTS -> state.shortsContinuation
        ChannelTabKind.LIVE -> state.liveContinuation
        ChannelTabKind.PLAYLISTS -> state.playlistsContinuation
        else -> null
    }

    LaunchedEffect(selectedTabKind) {
        if (selectedTabKind != ChannelTabKind.VIDEOS) closeSearch()
    }

    val filteredChannelVideos = remember(state.videos, channelSearchQuery) {
        state.filteredVideos(channelSearchQuery)
    }

    LaunchedEffect(
        channelId,
        selectedTabKind,
        channelSearchQuery,
        state.videos.size,
        state.videosContinuation,
        state.isLoadingMoreVideos,
        autoSearchPagesLoaded
    ) {
        val activeSearch = selectedTabKind == ChannelTabKind.VIDEOS &&
            SearchQueryPolicy.canSearch(channelSearchQuery)
        if (activeSearch &&
            filteredChannelVideos.size < 30 &&
            state.videosContinuation != null &&
            !state.isLoadingMoreVideos &&
            autoSearchPagesLoaded < 5
        ) {
            autoSearchPagesLoaded += 1
            viewModel.loadMoreVideos()
        }
    }

    LaunchedEffect(selectedTabKind, pageToken) {
        if (pageToken == null) return@LaunchedEffect
        withFrameNanos {}
        snapshotFlow { isNearListEnd }.filter { it }.collect {
            when (selectedTabKind) {
                ChannelTabKind.VIDEOS -> viewModel.loadMoreVideos()
                ChannelTabKind.SHORTS -> viewModel.loadMoreShorts()
                ChannelTabKind.LIVE -> viewModel.loadMoreLive()
                ChannelTabKind.PLAYLISTS -> viewModel.loadMorePlaylists()
                else -> {}
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    if (isSearchOpen) {
                        TsukiSearchField(
                            query = channelSearchQuery,
                            placeholder = stringResource(R.string.chan_search),
                            isLoading = state.isLoadingMoreVideos && channelSearchQuery.isNotBlank(),
                            onQueryChange = { channelSearchQuery = it },
                            onSubmit = {},
                            onClear = { channelSearchQuery = "" }
                        )
                    } else {
                        Text(
                            text = effectiveName.ifBlank { unknownName },
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.parallaxTopBarTitle(listState, ChannelHeaderScrollHeight)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (isSearchOpen) closeSearch() else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    if (!isSearchOpen) {
                        IconButton(onClick = {
                            isSearchOpen = true
                            viewModel.selectTab(ChannelTabKind.VIDEOS)
                        }) {
                            Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.chan_search))
                        }
                        IconButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/channel/$channelId")
                            context.startActivity(Intent.createChooser(send, effectiveName))
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.common_share))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                modifier = Modifier.parallaxTopBarScrim(
                    listState,
                    ChannelHeaderScrollHeight,
                    MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(bottom = 148.dp + innerPadding.calculateBottomPadding())
        ) {
            if (!isSearchOpen) {
                item(key = "channel_header", contentType = "header") {
                    ChannelHeader(
                        channelId = channelId,
                        name = effectiveName,
                        handle = metadata?.handle,
                        stats = listOfNotNull(effectiveSubs, metadata?.videoCountText)
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        avatarUrl = effectiveAvatar,
                        bannerUrl = metadata?.bannerUrl,
                        isSubscribed = state.isSubscribed,
                        listState = listState,
                        onToggleSubscription = {
                            val nextSub = !state.isSubscribed
                            val subName = effectiveName.ifBlank { unknownName }
                            viewModel.toggleSubscription(channelId, subName, effectiveAvatar ?: "", nextSub) { ok ->
                                Toast.makeText(
                                    context,
                                    when {
                                        !ok -> context.getString(R.string.chan_subscribe_error)
                                        nextSub -> context.getString(R.string.vid_subscribed_to, subName)
                                        else -> context.getString(R.string.vid_unsubscribed)
                                    },
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }
            }

            item(key = "tabs", contentType = "tabs") {
                ChannelTabSelector(tabs = state.visibleTabs, selected = selectedTabKind, onSelect = viewModel::selectTab)
            }

            when (selectedTabKind) {
                ChannelTabKind.HOME -> channelHomeSection(state, onPlayVideo)
                ChannelTabKind.VIDEOS -> channelVideosSection(
                    state = state,
                    videos = filteredChannelVideos,
                    query = channelSearchQuery,
                    onSelectSort = viewModel::selectVideoSort,
                    onLoadMore = viewModel::loadMoreVideos,
                    onPlayVideo = onPlayVideo
                )
                ChannelTabKind.SHORTS -> channelShortsSection(state, viewModel::loadMoreShorts, onPlayVideo)
                ChannelTabKind.LIVE -> channelLiveSection(state, viewModel::loadMoreLive, onPlayVideo)
                ChannelTabKind.PLAYLISTS -> channelPlaylistsSection(state, viewModel::loadMorePlaylists) { openChannelPlaylist = it }
                ChannelTabKind.ABOUT -> channelAboutSection(
                    metadata = metadata,
                    details = state.aboutDetails,
                    subscriberText = effectiveSubs,
                    isLoading = state.isLoadingAbout,
                    onOpenLink = { url ->
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (_: Exception) {}
                    }
                )
            }
        }
    }

    openChannelPlaylist?.let { playlist ->
        val playlistKey = normalizedPlaylistId(playlist.id)
        LaunchedEffect(playlist.id) { viewModel.refreshSavedPlaylist(playlist.id) }
        ChannelPlaylistSheet(
            playlist = playlist,
            innerTube = innerTube,
            isSaved = playlistKey in state.savedRemotePlaylistIds,
            isSaving = playlistKey in state.savingPlaylistIds,
            onToggleSave = { tracks ->
                viewModel.toggleSaveChannelPlaylist(playlist, tracks) { saved ->
                    Toast.makeText(
                        context,
                        context.getString(if (saved) R.string.pld_saved_toast else R.string.pld_unsaved_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onPlayTrack = { track, list, title ->
                if (onPlayPlaylistTrack != null) onPlayPlaylistTrack(track, list, title) else onPlayVideo(track, list)
            },
            onDismiss = { openChannelPlaylist = null },
            onTracksLoaded = { loaded ->
                viewModel.updatePlaylistThumbnailIfMissing(
                    playlist.id,
                    loaded.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
                )
            }
        )
    }
}
