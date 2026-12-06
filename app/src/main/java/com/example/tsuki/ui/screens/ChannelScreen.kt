package com.example.tsuki.ui.screens

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.pluralStringResource
import com.example.tsuki.search.SearchQueryPolicy
import com.example.tsuki.ui.components.search.HighlightedText
import com.example.tsuki.ui.components.search.TsukiSearchField
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.data.local.TSukiChannelSubscription
import com.example.tsuki.data.local.TSukiSubscriptionRepository
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.TSukiInnerTubeClient.ChannelTabKind
import com.example.tsuki.playback.PlayerController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(
    channelId: String,
    channelName: String?,
    subscriberText: String?,
    avatarUrl: String?,
    playerController: PlayerController?,
    onPlayVideo: (MediaTrack, List<MediaTrack>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val innerTube = remember { TSukiInnerTubeClient.getInstance() }
    val context = LocalContext.current
    val subscriptionRepo = remember { TSukiSubscriptionRepository.getInstance(context) }
    val scope = rememberCoroutineScope()

    var metadata by remember(channelId) { mutableStateOf<TSukiInnerTubeClient.ChannelMetadata?>(null) }
    var aboutDetails by remember(channelId) { mutableStateOf<TSukiInnerTubeClient.ChannelMetadata?>(null) }
    var isLoadingAbout by remember(channelId) { mutableStateOf(false) }

    var selectedTabKind by remember(channelId) { mutableStateOf(ChannelTabKind.HOME) }

    var videos by remember(channelId) { mutableStateOf<List<MediaTrack>>(emptyList()) }
    var videosContinuation by remember(channelId) { mutableStateOf<String?>(null) }
    var isLoadingVideos by remember(channelId) { mutableStateOf(true) }
    var isLoadingMoreVideos by remember(channelId) { mutableStateOf(false) }
    var videoSortChips by remember(channelId) { mutableStateOf<List<TSukiInnerTubeClient.ChannelSortChip>>(emptyList()) }
    var selectedVideoSort by remember(channelId) { mutableStateOf<String?>(null) }
    var channelSearchQuery by rememberSaveable(channelId) { mutableStateOf("") }
    var autoSearchPagesLoaded by remember(channelId, channelSearchQuery) { mutableStateOf(0) }

    var shorts by remember(channelId) { mutableStateOf<List<MediaTrack>>(emptyList()) }
    var shortsContinuation by remember(channelId) { mutableStateOf<String?>(null) }
    var isLoadingShorts by remember(channelId) { mutableStateOf(false) }
    var isLoadingMoreShorts by remember(channelId) { mutableStateOf(false) }
    var shortsLoaded by remember(channelId) { mutableStateOf(false) }

    var liveVideos by remember(channelId) { mutableStateOf<List<MediaTrack>>(emptyList()) }
    var liveContinuation by remember(channelId) { mutableStateOf<String?>(null) }
    var isLoadingLive by remember(channelId) { mutableStateOf(false) }
    var isLoadingMoreLive by remember(channelId) { mutableStateOf(false) }
    var liveLoaded by remember(channelId) { mutableStateOf(false) }

    var playlists by remember(channelId) { mutableStateOf<List<TSukiInnerTubeClient.ChannelPlaylist>>(emptyList()) }
    var playlistsContinuation by remember(channelId) { mutableStateOf<String?>(null) }
    var isLoadingPlaylists by remember(channelId) { mutableStateOf(false) }
    var isLoadingMorePlaylists by remember(channelId) { mutableStateOf(false) }
    var playlistsLoaded by remember(channelId) { mutableStateOf(false) }

    var isSubscribed by remember(channelId) { mutableStateOf(false) }
    var openChannelPlaylist by remember(channelId) { mutableStateOf<TSukiInnerTubeClient.ChannelPlaylist?>(null) }

    BackHandler {
        if (openChannelPlaylist != null) {
            openChannelPlaylist = null
        } else {
            onBack()
        }
    }

    LaunchedEffect(channelId) {
        subscriptionRepo.isSubscribed(channelId).collect { isSubscribed = it }
    }

    LaunchedEffect(channelId) {
        withContext(Dispatchers.IO) {
            try {
                metadata = innerTube.fetchChannelMetadata(channelId)
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(channelId) {
        isLoadingVideos = true
        videos = emptyList()
        videosContinuation = null
        videoSortChips = emptyList()
        selectedVideoSort = null
        withContext(Dispatchers.IO) {
            try {
                val page = innerTube.fetchChannelTabPage(channelId, ChannelTabKind.VIDEOS, null, null)
                videos = page.tracks
                videosContinuation = page.continuation
                videoSortChips = page.sortChips
                selectedVideoSort = page.sortChips.firstOrNull { it.isSelected }?.title ?: page.sortChips.firstOrNull()?.title
            } catch (_: Exception) {}
        }
        isLoadingVideos = false
    }

    val availableTabs = metadata?.availableTabs.orEmpty()
    val visibleTabs = remember(metadata) {
        buildList {
            add(ChannelTabKind.HOME)
            add(ChannelTabKind.VIDEOS)
            if (availableTabs.any { it.kind == ChannelTabKind.SHORTS }) add(ChannelTabKind.SHORTS)
            if (availableTabs.any { it.kind == ChannelTabKind.LIVE }) add(ChannelTabKind.LIVE)
            if (metadata == null || availableTabs.isEmpty() || availableTabs.any { it.kind == ChannelTabKind.PLAYLISTS }) {
                add(ChannelTabKind.PLAYLISTS)
            }
            add(ChannelTabKind.ABOUT)
        }
    }

    LaunchedEffect(visibleTabs) {
        if (selectedTabKind !in visibleTabs) selectedTabKind = ChannelTabKind.HOME
    }

    LaunchedEffect(channelId, selectedTabKind, metadata?.aboutContinuationToken) {
        when (selectedTabKind) {
            ChannelTabKind.SHORTS -> {
                if (!shortsLoaded && !isLoadingShorts) {
                    isLoadingShorts = true
                    val tabParams = availableTabs.firstOrNull { it.kind == ChannelTabKind.SHORTS }?.params
                    val page = withContext(Dispatchers.IO) {
                        try { innerTube.fetchChannelTabPage(channelId, ChannelTabKind.SHORTS, tabParams, null) }
                        catch (_: Exception) { TSukiInnerTubeClient.ChannelVideosPage(emptyList(), null) }
                    }
                    shorts = page.tracks
                    shortsContinuation = page.continuation
                    shortsLoaded = true
                    isLoadingShorts = false
                }
            }
            ChannelTabKind.LIVE -> {
                if (!liveLoaded && !isLoadingLive) {
                    isLoadingLive = true
                    val tabParams = availableTabs.firstOrNull { it.kind == ChannelTabKind.LIVE }?.params
                    val page = withContext(Dispatchers.IO) {
                        try { innerTube.fetchChannelTabPage(channelId, ChannelTabKind.LIVE, tabParams, null) }
                        catch (_: Exception) { TSukiInnerTubeClient.ChannelVideosPage(emptyList(), null) }
                    }
                    liveVideos = page.tracks
                    liveContinuation = page.continuation
                    liveLoaded = true
                    isLoadingLive = false
                }
            }
            ChannelTabKind.PLAYLISTS -> {
                if (!playlistsLoaded && !isLoadingPlaylists) {
                    isLoadingPlaylists = true
                    val tabParams = availableTabs.firstOrNull { it.kind == ChannelTabKind.PLAYLISTS }?.params
                    val page = withContext(Dispatchers.IO) {
                        try { innerTube.fetchChannelPlaylistsPage(channelId, tabParams, null) }
                        catch (_: Exception) { TSukiInnerTubeClient.ChannelPlaylistsPage(emptyList(), null) }
                    }
                    playlists = page.playlists
                    playlistsContinuation = page.continuation
                    playlistsLoaded = true
                    isLoadingPlaylists = false
                }
            }
            ChannelTabKind.ABOUT -> {
                if (aboutDetails == null && !isLoadingAbout) {
                    isLoadingAbout = true
                    val token = metadata?.aboutContinuationToken
                    val fetched = withContext(Dispatchers.IO) {
                        try { innerTube.fetchChannelAbout(channelId, token) } catch (_: Exception) { null }
                    }
                    if (fetched != null) aboutDetails = fetched
                    isLoadingAbout = false
                }
            }
            else -> {}
        }
    }

    fun loadMoreVideos() {
        val token = videosContinuation ?: return
        if (isLoadingMoreVideos) return
        isLoadingMoreVideos = true
        scope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    innerTube.fetchChannelTabPage(channelId, ChannelTabKind.VIDEOS, null, token)
                }
                val existing = videos.map { it.id }.toSet()
                videos = videos + page.tracks.filterNot { it.id in existing }
                videosContinuation = page.continuation
            } catch (_: Exception) {
            } finally {
                isLoadingMoreVideos = false
            }
        }
    }

    fun selectVideoSort(chip: TSukiInnerTubeClient.ChannelSortChip) {
        if (chip.title == selectedVideoSort && !isLoadingVideos) return
        selectedVideoSort = chip.title
        isLoadingVideos = true
        scope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    innerTube.fetchChannelTabPage(channelId, ChannelTabKind.VIDEOS, null, chip.continuationToken)
                }
                videos = page.tracks
                videosContinuation = page.continuation
            } catch (_: Exception) {
            } finally {
                isLoadingVideos = false
            }
        }
    }

    fun loadMoreShorts() {
        val token = shortsContinuation ?: return
        if (isLoadingMoreShorts) return
        isLoadingMoreShorts = true
        scope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    innerTube.fetchChannelTabPage(channelId, ChannelTabKind.SHORTS, null, token)
                }
                val existing = shorts.map { it.id }.toSet()
                shorts = shorts + page.tracks.filterNot { it.id in existing }
                shortsContinuation = page.continuation
            } catch (_: Exception) {
            } finally {
                isLoadingMoreShorts = false
            }
        }
    }

    fun loadMoreLive() {
        val token = liveContinuation ?: return
        if (isLoadingMoreLive) return
        isLoadingMoreLive = true
        scope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    innerTube.fetchChannelTabPage(channelId, ChannelTabKind.LIVE, null, token)
                }
                val existing = liveVideos.map { it.id }.toSet()
                liveVideos = liveVideos + page.tracks.filterNot { it.id in existing }
                liveContinuation = page.continuation
            } catch (_: Exception) {
            } finally {
                isLoadingMoreLive = false
            }
        }
    }

    fun loadMorePlaylists() {
        val token = playlistsContinuation ?: return
        if (isLoadingMorePlaylists) return
        isLoadingMorePlaylists = true
        scope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    innerTube.fetchChannelPlaylistsPage(channelId, null, token)
                }
                val existing = playlists.map { it.id }.toSet()
                playlists = playlists + page.playlists.filterNot { it.id in existing }
                playlistsContinuation = page.continuation
            } catch (_: Exception) {
            } finally {
                isLoadingMorePlaylists = false
            }
        }
    }

    val rawName = metadata?.title ?: channelName ?: ""
    val isRawNameInvalid = rawName.startsWith("UC") && rawName.length >= 20
    val effectiveName = if (rawName.isBlank() || isRawNameInvalid) {
        if (metadata != null || !isLoadingVideos) "Canal" else ""
    } else rawName
    val effectiveAvatar = metadata?.avatarUrl ?: avatarUrl
    val effectiveSubs = metadata?.subscriberText ?: subscriberText ?: ""
    val banner = metadata?.bannerUrl
    val mergedAboutDescription = aboutDetails?.description?.takeIf { it.isNotBlank() } ?: metadata?.description
    val listState = rememberLazyListState()

    val shouldPaginateCurrentTab by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            if (total <= 0 || lastVisible < total - 3) false
            else when (selectedTabKind) {
                ChannelTabKind.VIDEOS -> channelSearchQuery.isBlank() && videosContinuation != null && !isLoadingMoreVideos
                ChannelTabKind.SHORTS -> shortsContinuation != null && !isLoadingMoreShorts
                ChannelTabKind.LIVE -> liveContinuation != null && !isLoadingMoreLive
                ChannelTabKind.PLAYLISTS -> playlistsContinuation != null && !isLoadingMorePlaylists
                else -> false
            }
        }
    }

    LaunchedEffect(selectedTabKind) {
        if (selectedTabKind != ChannelTabKind.VIDEOS && channelSearchQuery.isNotEmpty()) {
            channelSearchQuery = ""
        }
    }

    val filteredChannelVideos = remember(videos, channelSearchQuery) {
        val foldedQuery = SearchQueryPolicy.foldForMatch(SearchQueryPolicy.normalize(channelSearchQuery))
        if (foldedQuery.isEmpty()) {
            videos
        } else {
            videos.filter { video ->
                SearchQueryPolicy.foldForMatch(video.title).contains(foldedQuery) ||
                    SearchQueryPolicy.foldForMatch(video.artist).contains(foldedQuery)
            }
        }
    }

    LaunchedEffect(
        channelId,
        selectedTabKind,
        channelSearchQuery,
        videos.size,
        videosContinuation,
        isLoadingMoreVideos,
        autoSearchPagesLoaded
    ) {
        val activeSearch = selectedTabKind == ChannelTabKind.VIDEOS &&
            SearchQueryPolicy.canSearch(channelSearchQuery)
        if (activeSearch &&
            filteredChannelVideos.size < 30 &&
            videosContinuation != null &&
            !isLoadingMoreVideos &&
            autoSearchPagesLoaded < 5
        ) {
            autoSearchPagesLoaded += 1
            loadMoreVideos()
        }
    }

    LaunchedEffect(shouldPaginateCurrentTab) {
        if (!shouldPaginateCurrentTab) return@LaunchedEffect
        when (selectedTabKind) {
            ChannelTabKind.VIDEOS -> loadMoreVideos()
            ChannelTabKind.SHORTS -> loadMoreShorts()
            ChannelTabKind.LIVE -> loadMoreLive()
            ChannelTabKind.PLAYLISTS -> loadMorePlaylists()
            else -> {}
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isRawNameInvalid || effectiveName.isBlank()) "Canal" else effectiveName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(bottom = 48.dp)
        ) {
            item(key = "channel_header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    ) {
                        if (!banner.isNullOrBlank()) {
                            AsyncImage(
                                model = com.example.tsuki.ui.components.rememberHiResImageModel(banner),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primaryContainer,
                                                MaterialTheme.colorScheme.tertiaryContainer
                                            )
                                        )
                                    )
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .offset(y = (-24).dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(72.dp)
                        ) {
                            if (!effectiveAvatar.isNullOrBlank()) {
                                AsyncImage(
                                    model = com.example.tsuki.ui.components.rememberAvatarImageModel(effectiveAvatar),
                                    contentDescription = effectiveName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Text(
                                        text = effectiveName.trim().firstOrNull()?.uppercase() ?: "C",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                            Text(
                                text = effectiveName,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            metadata?.handle?.takeIf { it.isNotBlank() }?.let { handle ->
                                Text(
                                    text = handle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (effectiveSubs.isNotBlank()) {
                                    Text(
                                        text = effectiveSubs,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!metadata?.videoCountText.isNullOrBlank()) {
                                    Text(
                                        text = "• ${metadata?.videoCountText}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = {
                                val nextSub = !isSubscribed
                                scope.launch {
                                    try {
                                        val ok = subscriptionRepo.toggleSubscription(
                                            TSukiChannelSubscription(
                                                channelId = channelId,
                                                channelName = effectiveName.ifBlank { "Canal" },
                                                channelThumbnail = effectiveAvatar ?: ""
                                            ),
                                            subscribe = nextSub
                                        )
                                        Toast.makeText(
                                            context,
                                            if (!ok) "Error al sincronizar suscripción"
                                            else if (nextSub) context.getString(R.string.vid_subscribed_to, effectiveName.ifBlank { "Canal" })
                                            else context.getString(R.string.vid_unsubscribed),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } catch (_: Exception) {}
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSubscribed) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primary,
                                contentColor = if (isSubscribed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(if (isSubscribed) stringResource(R.string.vid_subscribed) else stringResource(R.string.vid_subscribe), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    mergedAboutDescription?.takeIf { it.isNotBlank() }?.let { desc ->
                        Text(
                            text = desc.replace('\n', ' '),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = (-14).dp)
                                .clickable { selectedTabKind = ChannelTabKind.ABOUT }
                                .padding(horizontal = 16.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            item(key = "tabs") {
                val selectedIdx = visibleTabs.indexOf(selectedTabKind).coerceAtLeast(0)
                PrimaryScrollableTabRow(
                    selectedTabIndex = selectedIdx,
                    edgePadding = 16.dp,
                    containerColor = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.offset(y = (-8).dp)
                ) {
                    visibleTabs.forEach { kind ->
                        val titleText = when (kind) {
                            ChannelTabKind.HOME -> stringResource(R.string.chan_home)
                            ChannelTabKind.VIDEOS -> stringResource(R.string.chan_videos)
                            ChannelTabKind.SHORTS -> "Shorts"
                            ChannelTabKind.LIVE -> "Directos"
                            ChannelTabKind.PLAYLISTS -> stringResource(R.string.chan_playlists)
                            ChannelTabKind.ABOUT -> stringResource(R.string.chan_about)
                        }
                        Tab(
                            selected = selectedTabKind == kind,
                            onClick = { selectedTabKind = kind },
                            text = { Text(titleText) }
                        )
                    }
                }
            }

            when (selectedTabKind) {
                ChannelTabKind.HOME -> {
                    val shelves = metadata?.homeShelves.orEmpty()
                    if (shelves.isNotEmpty()) {
                        shelves.forEachIndexed { shelfIdx, shelf ->
                            item(key = "shelf_hdr_$shelfIdx") {
                                Text(
                                    text = shelf.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            if (shelf.isShortsShelf) {
                                item(key = "shelf_shorts_$shelfIdx") {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        itemsIndexed(shelf.tracks, key = { i, t -> "hs_${shelfIdx}_${t.id}_$i" }) { _, short ->
                                            ChannelShortCard(
                                                short = short,
                                                onClick = { onPlayVideo(short, shelf.tracks) },
                                                modifier = Modifier.width(120.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    shelf.tracks.take(4),
                                    key = { idx, video -> "hs_v_${shelfIdx}_${video.id}_$idx" }
                                ) { _, video ->
                                    ChannelVideoRow(video = video, onClick = { onPlayVideo(video, shelf.tracks) })
                                }
                            }
                        }
                    } else if (videos.isNotEmpty()) {
                        item(key = "home_hero") {
                            ChannelVideoRow(video = videos.first(), onClick = {
                                onPlayVideo(videos.first(), videos)
                            })
                        }
                        if (videos.size > 1) {
                            item(key = "recent_title") {
                                Text(
                                    "Videos recientes",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            itemsIndexed(videos.drop(1).take(9), key = { index, video -> "home_${video.id}_$index" }) { _, video ->
                                ChannelVideoRow(video = video, onClick = { onPlayVideo(video, videos) })
                            }
                        }
                    } else if (isLoadingVideos) {
                        item(key = "home_loading") {
                            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }

                ChannelTabKind.VIDEOS -> {
                    item(key = "channel_search") {
                        TsukiSearchField(
                            query = channelSearchQuery,
                            placeholder = stringResource(R.string.chan_search),
                            isLoading = isLoadingMoreVideos && channelSearchQuery.isNotBlank(),
                            onQueryChange = { channelSearchQuery = it },
                            onSubmit = {},
                            onClear = { channelSearchQuery = "" },
                            autoFocus = false,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                    if (videoSortChips.isNotEmpty()) {
                        item(key = "video_sort_chips") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(videoSortChips, key = { it.title }) { chip ->
                                    FilterChip(
                                        selected = selectedVideoSort == chip.title,
                                        onClick = { selectVideoSort(chip) },
                                        label = { Text(chip.title) }
                                    )
                                }
                            }
                        }
                    }
                    val filteredVideos = filteredChannelVideos
                    if (channelSearchQuery.isNotBlank() && videos.isNotEmpty()) {
                        item(key = "channel_search_count") {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.search_channel_results_count,
                                    filteredVideos.size,
                                    filteredVideos.size
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (isLoadingVideos && videos.isEmpty()) {
                        item(key = "loading") {
                            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (videos.isEmpty()) {
                        item(key = "empty") {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.chan_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else if (filteredVideos.isEmpty()) {
                        item(key = "no_results") {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.search_channel_empty),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        itemsIndexed(filteredVideos, key = { index, video -> "vid_${video.id}_$index" }) { _, video ->
                            ChannelVideoRow(
                                video = video,
                                highlightQuery = channelSearchQuery,
                                onClick = { onPlayVideo(video, filteredVideos) }
                            )
                        }
                        if (isLoadingMoreVideos) {
                            item(key = "loading_more_videos") {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                                }
                            }
                        } else if (videosContinuation != null && channelSearchQuery.isBlank()) {
                            item(key = "load_more_videos_btn") {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    FilledTonalButton(onClick = { loadMoreVideos() }) {
                                        Text(stringResource(R.string.home_show_more))
                                    }
                                }
                            }
                        }
                    }
                }

                ChannelTabKind.SHORTS -> {
                    if (isLoadingShorts && shorts.isEmpty()) {
                        item(key = "shorts_loading") {
                            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (shorts.isEmpty()) {
                        item(key = "shorts_empty") {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("Sin Shorts disponibles", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        val rows = shorts.chunked(3)
                        itemsIndexed(rows, key = { idx, pair -> "shorts_row_${idx}_${pair.firstOrNull()?.id}" }) { _, rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { short ->
                                    ChannelShortCard(
                                        short = short,
                                        onClick = { onPlayVideo(short, shorts) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        if (isLoadingMoreShorts) {
                            item(key = "shorts_loading_more") {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                                }
                            }
                        } else if (shortsContinuation != null) {
                            item(key = "shorts_load_more_btn") {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    FilledTonalButton(onClick = { loadMoreShorts() }) {
                                        Text("Cargar más")
                                    }
                                }
                            }
                        }
                    }
                }

                ChannelTabKind.LIVE -> {
                    if (isLoadingLive && liveVideos.isEmpty()) {
                        item(key = "live_loading") {
                            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (liveVideos.isEmpty()) {
                        item(key = "live_empty") {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("Sin directos disponibles", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        itemsIndexed(liveVideos, key = { index, video -> "live_${video.id}_$index" }) { _, video ->
                            ChannelVideoRow(video = video, onClick = { onPlayVideo(video, liveVideos) })
                        }
                        if (isLoadingMoreLive) {
                            item(key = "live_loading_more") {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                                }
                            }
                        } else if (liveContinuation != null) {
                            item(key = "live_load_more_btn") {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    FilledTonalButton(onClick = { loadMoreLive() }) {
                                        Text("Cargar más")
                                    }
                                }
                            }
                        }
                    }
                }

                ChannelTabKind.PLAYLISTS -> {
                    if (isLoadingPlaylists && playlists.isEmpty()) {
                        item(key = "playlists_loading") {
                            Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (playlists.isEmpty()) {
                        item(key = "playlists_empty") {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.chan_no_lists), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        items(playlists, key = { "pl_${it.id}" }) { playlist ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = { openChannelPlaylist = playlist })
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.size(width = 120.dp, height = 68.dp)
                                ) {
                                    AsyncImage(
                                        model = com.example.tsuki.ui.components.rememberListImageModel(playlist.thumbnailUrl),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        playlist.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    playlist.videoCountText?.takeIf { it.isNotBlank() }?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        if (isLoadingMorePlaylists) {
                            item(key = "playlists_loading_more") {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                                }
                            }
                        } else if (playlistsContinuation != null) {
                            item(key = "playlists_load_more_btn") {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    FilledTonalButton(onClick = { loadMorePlaylists() }) {
                                        Text("Cargar más")
                                    }
                                }
                            }
                        }
                    }
                }

                ChannelTabKind.ABOUT -> {
                    item(key = "about") {
                        val effectiveViewCount = aboutDetails?.viewCountText ?: metadata?.viewCountText
                        val effectiveJoined = aboutDetails?.joinedDateText ?: metadata?.joinedDateText
                        val effectiveCountry = aboutDetails?.country ?: metadata?.country
                        val effectiveLinks = aboutDetails?.links?.takeIf { it.isNotEmpty() } ?: metadata?.links.orEmpty()
                        val effectiveVideoCount = aboutDetails?.videoCountText ?: metadata?.videoCountText

                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        ) {
                            if (isLoadingAbout && mergedAboutDescription.isNullOrBlank()) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                }
                            }
                            AboutBlock(
                                stringResource(R.string.chan_description),
                                mergedAboutDescription ?: stringResource(R.string.chan_no_desc)
                            )
                            if (effectiveSubs.isNotBlank()) {
                                AboutBlock(stringResource(R.string.chan_subscribers), effectiveSubs)
                            }
                            if (!effectiveVideoCount.isNullOrBlank()) {
                                AboutBlock(stringResource(R.string.chan_videos_stat), effectiveVideoCount)
                            }
                            if (!effectiveViewCount.isNullOrBlank()) {
                                AboutBlock("Vistas totales", effectiveViewCount)
                            }
                            if (!effectiveJoined.isNullOrBlank()) {
                                AboutBlock("Se unió", effectiveJoined)
                            }
                            if (!effectiveCountry.isNullOrBlank()) {
                                AboutBlock("País", effectiveCountry)
                            }
                            if (effectiveLinks.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "ENLACES",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    effectiveLinks.forEach { link ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    try {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.url)))
                                                    } catch (_: Exception) {}
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Link,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = link.title,
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = link.url.removePrefix("https://").removePrefix("http://"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    openChannelPlaylist?.let { playlist ->
        ChannelPlaylistSheet(
            playlist = playlist,
            innerTube = innerTube,
            playerController = playerController,
            onDismiss = { openChannelPlaylist = null }
        )
    }
}

@Composable
private fun ChannelShortCard(
    short: MediaTrack,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .aspectRatio(9f / 16f)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = com.example.tsuki.ui.components.rememberListImageModel(short.artworkUrl),
                contentDescription = short.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                            startY = 180f
                        )
                    )
            )
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp)
            )
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = short.title,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                short.viewCountText?.takeIf { it.isNotBlank() }?.let { views ->
                    Text(
                        text = views,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelPlaylistSheet(
    playlist: TSukiInnerTubeClient.ChannelPlaylist,
    innerTube: TSukiInnerTubeClient,
    playerController: PlayerController?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    var tracks by remember(playlist.id) { mutableStateOf<List<MediaTrack>>(emptyList()) }
    var isLoading by remember(playlist.id) { mutableStateOf(true) }

    LaunchedEffect(playlist.id) {
        withContext(Dispatchers.IO) {
            try {
                tracks = innerTube.fetchYouTubePlaylistVideos(playlist.id)
                    .ifEmpty { innerTube.fetchPlaylistTracks(playlistId = playlist.id, cookie = "") }
            } catch (_: Exception) {}
        }
        isLoading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(
                playlist.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            playlist.videoCountText?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))
            if (isLoading) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (tracks.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.chan_fail), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(tracks, key = { it.id }) { video ->
                        ChannelVideoRow(video = video, onClick = {
                            playerController?.playQueue(tracks, tracks.indexOf(video).coerceAtLeast(0), true)
                            onDismiss()
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutBlock(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun ChannelVideoRow(
    video: MediaTrack,
    onClick: () -> Unit,
    highlightQuery: String = ""
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(modifier = Modifier.width(140.dp)) {
            AsyncImage(
                model = com.example.tsuki.ui.components.rememberListImageModel(video.artworkUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
            if (video.isLive) {
                Surface(
                    color = MaterialTheme.colorScheme.error,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp)
                ) {
                    Text(
                        text = "EN VIVO",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onError,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            } else if (!video.durationText.isNullOrBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp)
                ) {
                    Text(
                        text = video.durationText ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            HighlightedText(
                text = video.title,
                query = highlightQuery,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (highlightQuery.isNotBlank() && video.artist.isNotBlank()) {
                HighlightedText(
                    text = video.artist,
                    query = highlightQuery,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!video.viewCountText.isNullOrBlank()) {
                Text(video.viewCountText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!video.publishedTimeText.isNullOrBlank()) {
                Text(video.publishedTimeText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
