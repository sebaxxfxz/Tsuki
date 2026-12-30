package com.example.tsuki.ui.screens

import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.data.local.watchLaterTracks
import com.example.tsuki.ui.components.TsukiSharedHost
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AvTimer
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.data.local.HomeLayoutMode
import com.example.tsuki.data.local.HomePreferences
import com.example.tsuki.data.recommendation.TSukiTopicCatalog
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiContentLocale
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.TsukiEditorialHeader
import com.example.tsuki.ui.components.OfflineBanner
import com.example.tsuki.ui.components.ResumeWatchingCard
import com.example.tsuki.ui.components.ShimmerVideoCardFullWidth
import com.example.tsuki.ui.components.ShimmerVideoCardHorizontal
import com.example.tsuki.ui.components.VideoCardCompact
import com.example.tsuki.ui.components.CompactVideoCard
import com.example.tsuki.ui.components.VideoCardEnhanced
import com.example.tsuki.ui.components.VideoCardGrid
import com.example.tsuki.ui.components.VideoCardShort
import com.example.tsuki.ui.viewmodels.TSukiHomeViewModel
import com.example.tsuki.util.ConnectivityObserver
import com.example.tsuki.network.SearchResultPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val REVEAL_BATCH = 6

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: TSukiHomeViewModel,
    playerController: com.example.tsuki.playback.PlayerController?,
    onExpandPlayer: () -> Unit = {},
    onPersonalizationClick: () -> Unit = {},
    onShortClick: (List<MediaTrack>, Int) -> Unit = { _, _ -> },
    onLoginClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val currentConfig = androidx.compose.ui.platform.LocalConfiguration.current
    val isEnglish = currentConfig.locales[0].language.startsWith("en") ||
        com.example.tsuki.util.AppLocale.resolveTag(com.example.tsuki.util.AppLocale.readStored(context)) == com.example.tsuki.util.AppLocale.ENGLISH ||
        com.example.tsuki.network.TSukiContentLocale.hl().startsWith("en")
    val haptic = LocalHapticFeedback.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val layoutMode by viewModel.layoutMode.collectAsStateWithLifecycle()
    val shortsEnabled by viewModel.shortsEnabled.collectAsStateWithLifecycle()
    val homeMusicOnly by viewModel.homeMusicOnly.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val activeAccount by viewModel.activeAccount.collectAsStateWithLifecycle()
    val isLoggedIn by viewModel.isLoggedIn.collectAsStateWithLifecycle()
    val accountInfo by viewModel.accountInfo.collectAsStateWithLifecycle()
    val cookie by viewModel.cookie.collectAsStateWithLifecycle()
    val visitorData by viewModel.visitorData.collectAsStateWithLifecycle()
    val dataSyncId by viewModel.dataSyncId.collectAsStateWithLifecycle()
    val innerTubeClient = remember { com.example.tsuki.di.koinGet<com.example.tsuki.network.TSukiInnerTubeClient>() }
    var showAccountDialog by remember { mutableStateOf(false) }

    val videoSearchViewModel: com.example.tsuki.ui.viewmodels.VideoSearchViewModel = org.koin.compose.viewmodel.koinViewModel()
    val searchState by videoSearchViewModel.uiState.collectAsStateWithLifecycle()
    var openChannelResult by remember {
        mutableStateOf<YouTubeExtractor.ChannelResult?>(null)
    }
    var openPlaylist by remember {
        mutableStateOf<com.example.tsuki.network.TSukiPlaylist?>(null)
    }

    BackHandler(enabled = openPlaylist != null) {
        openPlaylist = null
    }
    BackHandler(enabled = openChannelResult != null && openPlaylist == null) {
        openChannelResult = null
    }
    BackHandler(enabled = searchState.isActive && openChannelResult == null && openPlaylist == null) {
        videoSearchViewModel.onClose()
    }

    LaunchedEffect(uiState.sections) {
        val firstTracks = uiState.sections.flatMap { it.tracks }.take(2)
        if (firstTracks.isNotEmpty()) playerController?.prefetchTracks(firstTracks)
    }

    LaunchedEffect(searchState.items) {
        val firstSearchVideos = searchState.videos.map { it.track }.take(2)
        if (firstSearchVideos.isNotEmpty()) playerController?.prefetchTracks(firstSearchVideos)
    }

    val revealCounts = remember { androidx.compose.runtime.mutableStateMapOf<String, Int>() }

    @Composable
    fun BasePane() {
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = searchState.isActive,
            transitionSpec = {
                (fadeIn(animationSpec = com.example.tsuki.ui.components.M3MotionTokens.effectsFast()) +
                    slideInVertically(animationSpec = com.example.tsuki.ui.components.M3MotionTokens.spatialFast()) { 20 }) togetherWith
                    (fadeOut(animationSpec = com.example.tsuki.ui.components.M3MotionTokens.effectsFast()) +
                        slideOutVertically(animationSpec = com.example.tsuki.ui.components.M3MotionTokens.spatialFast()) { -20 })
            },
            label = "HomeSearchTransition"
        ) { searching ->
            if (searching) {
                com.example.tsuki.ui.components.search.VideoSearchContent(
                    state = searchState,
                    onQueryChange = videoSearchViewModel::onQueryChange,
                    onSubmit = { videoSearchViewModel.onSubmit() },
                    onClear = { videoSearchViewModel.onQueryChange("") },
                    onBack = { videoSearchViewModel.onClose() },
                    onSuggestionClick = videoSearchViewModel::onSuggestionClick,
                    onHistoryClick = videoSearchViewModel::onHistoryClick,
                    onRemoveHistory = videoSearchViewModel::onRemoveHistory,
                    onClearHistory = videoSearchViewModel::onClearHistory,
                    onDidYouMeanClick = videoSearchViewModel::onDidYouMeanClick,
                    onTypeChange = videoSearchViewModel::onTypeChange,
                    onFiltersChange = videoSearchViewModel::onFiltersChange,
                    onClearFilters = videoSearchViewModel::onClearFilters,
                    onLoadMore = videoSearchViewModel::onLoadMore,
                    onRetry = videoSearchViewModel::onRetry,
                    onVideoClick = { track ->
                        viewModel.onTrackClicked(track)
                        if (!isOnline) {
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.common_no_connection),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } else if (playerController != null) {
                            playerController.playWithRadio(track, playAsVideo = true)
                            onExpandPlayer()
                        }
                    },
                    onChannelClick = { channel -> openChannelResult = channel },
                    onPlaylistClick = { playlist -> openPlaylist = playlist },
                    onAddToQueue = { item -> playerController?.addToQueue(item) },
                    onPlayNext = { item -> playerController?.playNext(item) },
                    onPlayRadio = { item ->
                        if (!isOnline) {
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.common_no_connection),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            playerController?.playWithRadio(item)
                        }
                    }
                )
            } else {
                Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = if (MaterialTheme.colorScheme.surface == Color.Black) 0.dp else 1.dp,
                        shadowElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                            TsukiEditorialHeader(
                                isLoggedIn = isLoggedIn,
                                accountInfo = accountInfo,
                                onAvatarClick = {
                                    if (isLoggedIn && accountInfo != null) {
                                        showAccountDialog = true
                                    } else {
                                        onLoginClick()
                                    }
                                },
                                onSearchClick = { videoSearchViewModel.onOpen() },
                                layoutMode = layoutMode,
                                onToggleLayout = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.toggleLayoutMode()
                                },
                                isOffline = uiState.isOfflineMode
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(
                                        if (MaterialTheme.colorScheme.surface == Color.Black) {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                                        }
                                    )
                            )
                        }
                    }

                    OfflineBanner(visible = uiState.isOfflineMode)

                    if (uiState.feedChips.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(uiState.feedChips, key = { it.title }) { chip ->
                                val isSelected = uiState.selectedChipTitle == chip.title ||
                                    (uiState.selectedChipTitle == null && chip.isSelected)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.selectFeedChip(chip) },
                                    label = {
                                        Text(
                                            text = chip.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }
                        if (uiState.isChipLoading) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                            )
                        }
                    }

                    if (uiState.isLoading && uiState.sections.isEmpty()) {
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 12.dp, bottom = 140.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(2) { ShimmerVideoCardFullWidth() }
                items(3) { ShimmerVideoCardHorizontal() }
            }
        } else if (uiState.errorMessage != null && uiState.sections.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh), elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.size(56.dp)) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(26.dp))
                            }
                        }
                        Text(stringResource(R.string.home_feed_error), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                        Text(uiState.errorMessage ?: stringResource(R.string.home_unknown_error), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FilledTonalButton(onClick = { viewModel.loadFeed() }, shape = RoundedCornerShape(20.dp)) { Text(stringResource(R.string.common_retry)) }
                    }
                }
            }
        } else if (uiState.sections.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(56.dp)) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(Icons.Rounded.SmartDisplay, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(28.dp))
                            }
                        }
                        Text(stringResource(R.string.home_preparing), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(stringResource(R.string.home_preparing_sub), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FilledTonalButton(onClick = { viewModel.loadFeed() }, shape = RoundedCornerShape(20.dp)) { Text(stringResource(R.string.home_refresh)) }
                    }
                }
            }
        } else {
            val displayedSections = remember(uiState.sections) {
                uiState.sections.mapNotNull { section ->
                    val videoTracks = section.tracks.filter { it.isVideoItem }
                    if (videoTracks.isEmpty()) null else section.copy(tracks = videoTracks)
                }
            }
            if (displayedSections.isEmpty() && !uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(32.dp)) {
                        Text(stringResource(R.string.home_preparing), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        FilledTonalButton(onClick = { viewModel.refresh() }, shape = RoundedCornerShape(20.dp)) {
                            Text(stringResource(R.string.home_refresh))
                        }
                    }
                }
                return@Column
            }
            val watchLaterContext = LocalContext.current
            val watchLater by remember {
                watchLaterTracks(HomePreferences(watchLaterContext), com.example.tsuki.di.koinGet<LocalPlaylistManager>())
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            LaunchedEffect(Unit) { com.example.tsuki.di.koinGet<LocalPlaylistManager>().refresh() }

            val resumeItems = remember(uiState.resumeWatching) {
                uiState.resumeWatching.filter { it.isVideoItem }.map { entry ->
                    entry to MediaTrack(
                        id = entry.videoId,
                        title = entry.title,
                        artist = entry.artist,
                        artworkUrl = entry.artworkUrl,
                        isVideoItem = true
                    )
                }
            }
            val gridChunksByTitle = remember(displayedSections) {
                displayedSections.associate { section -> section.title to section.tracks.chunked(2) }
            }
            fun revealedCount(sectionTitle: String, total: Int): Int = minOf(revealCounts[sectionTitle] ?: REVEAL_BATCH, total)
            fun revealMore(sectionTitle: String, current: Int, total: Int) { revealCounts[sectionTitle] = minOf(current + REVEAL_BATCH, total) }

            PullToRefreshBox(isRefreshing = uiState.isRefreshing, onRefresh = { viewModel.refresh() }, modifier = Modifier.fillMaxSize()) {
                val feedListState = androidx.compose.foundation.lazy.rememberLazyListState()
                val isFeedScrolling by remember { androidx.compose.runtime.derivedStateOf { feedListState.isScrollInProgress } }
                val shouldLoadMore by remember { androidx.compose.runtime.derivedStateOf {
                    if (uiState.forYouContinuation == null) false else {
                        val lastVisible = feedListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        val total = feedListState.layoutInfo.totalItemsCount
                        total > 0 && lastVisible >= total - 3
                    }
                } }
                LaunchedEffect(shouldLoadMore) { if (shouldLoadMore) viewModel.loadMoreForYou() }
                LazyColumn(
                    state = feedListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    if (resumeItems.isNotEmpty()) {
                        item(key = "resume_watching_shelf") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HomeSectionHeader(title = stringResource(R.string.home_section_resume), subtitle = stringResource(R.string.home_sub_continue), count = resumeItems.size)
                                Spacer(Modifier.height(6.dp))
                                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(resumeItems, key = { it.first.videoId }, contentType = { "resume_card" }) { (entry, track) ->
                                        ResumeWatchingCard(
                                            track = track,
                                            watchPositionMs = entry.watchDurationMs,
                                            totalDurationMs = null,
                                            playCount = entry.playCount,
                                            onResumeClick = {
                                                viewModel.onTrackClicked(track)
                                                playerController?.playQueue(
                                                    listOf(track),
                                                    0,
                                                    playAsVideo = true,
                                                    resumePositionMs = entry.watchDurationMs.takeIf { it > 0L } ?: -1L
                                                )
                                                onExpandPlayer()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (watchLater.isNotEmpty() && !homeMusicOnly) {
                        item(key = "watch_later_shelf") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HomeSectionHeader(title = stringResource(R.string.vid_watch_later), subtitle = stringResource(R.string.home_sub_watch_later), count = watchLater.size)
                                Spacer(Modifier.height(6.dp))
                                LazyRow {
                                    items(watchLater, key = { it.videoId ?: it.id }, contentType = { "watch_later_card" }) { track ->
                                        VideoCardCompact(
                                            video = track,
                                            modifier = Modifier.width(340.dp),
                                            onClick = {
                                                viewModel.onTrackClicked(track)
                                                playerController?.playWithRadio(track, playAsVideo = true)
                                                onExpandPlayer()
                                            },
                                            onAddToQueue = { t -> playerController?.addToQueue(t) },
                                            onPlayNext = { t -> playerController?.playNext(t) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    displayedSections.forEachIndexed { sIndex, section ->
                        val isShortsShelf = section.isShorts || section.title.lowercase().contains("shorts")
                        val isMainVerticalShelf = section.title.lowercase().let { t ->
                            t.contains("para ti") || t.contains("for you") || t.contains("descubrimiento") || t.contains("discover") || t.contains("descargas") || t.contains("downloads") || t.contains("tendencias") || t.contains("trending") || t.contains("suscripciones") || t.contains("subscriptions") || t.contains("canales que sigues")
                        }
                        if (isShortsShelf && shortsEnabled && !homeMusicOnly) {
                            item(key = "shorts_${section.title}_$sIndex") {
                                ShortsShelf(tracks = section.tracks, isScrolling = isFeedScrolling, onTrackClick = { track ->
                                    viewModel.onTrackClicked(track)
                                    val idx = section.tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    onShortClick(section.tracks, idx)
                                })
                            }
                        } else if (isMainVerticalShelf) {
                            item(key = "header_${section.title}_$sIndex") {
                                val titleLower = section.title.lowercase()
                                val localizedTitle = when {
                                    titleLower.contains("para ti") || titleLower.contains("for you") -> stringResource(R.string.music_for_you)
                                    titleLower.contains("tendencias") || titleLower.contains("trending") -> stringResource(R.string.home_section_trending)
                                    titleLower.contains("suscripciones") || titleLower.contains("subscriptions") -> stringResource(R.string.home_section_subscriptions)
                                    titleLower.contains("canales que sigues") || titleLower.contains("channels you follow") -> stringResource(R.string.home_section_channels_followed)
                                    titleLower.contains("descubrimiento") || titleLower.contains("discover") -> stringResource(R.string.home_section_discover)
                                    titleLower.contains("descargas") || titleLower.contains("downloads") -> stringResource(R.string.home_section_downloads)
                                    else -> TSukiTopicCatalog.getLocalizedTopic(section.title, isEnglish)
                                }
                                val subtitle = when {
                                    titleLower.contains("para ti") || titleLower.contains("for you") -> stringResource(R.string.home_sub_for_you)
                                    titleLower.contains("tendencias") || titleLower.contains("trending") -> stringResource(R.string.home_sub_trending)
                                    titleLower.contains("suscripciones") || titleLower.contains("subscriptions") -> stringResource(R.string.home_sub_subs)
                                    titleLower.contains("canales que sigues") || titleLower.contains("channels you follow") -> stringResource(R.string.home_sub_channels_followed)
                                    titleLower.contains("descubrimiento") || titleLower.contains("discover") -> stringResource(R.string.home_sub_discover)
                                    titleLower.contains("descargas") || titleLower.contains("downloads") -> stringResource(R.string.home_sub_offline)
                                    else -> null
                                }
                                HomeSectionHeader(title = localizedTitle, subtitle = subtitle, count = section.tracks.size)
                            }
                            when (layoutMode) {
                                HomeLayoutMode.IMMERSIVE -> {
                                    if (section.tracks.size >= 4) {
                                        val hero = section.tracks.first()
                                        item(key = "hero_${section.title}_$sIndex", contentType = "video_card") {
                                            VideoCardEnhanced(
                                                video = hero,
                                                showQuickAdd = true,
                                                onClick = {
                                                    viewModel.onTrackClicked(hero)
                                                    playerController?.playQueue(section.tracks, 0, playAsVideo = true)
                                                    onExpandPlayer()
                                                },
                                                onAddToQueue = { t -> playerController?.addToQueue(t) },
                                                onPlayNext = { t -> playerController?.playNext(t) },
                                                onChannelClick = { cid ->
                                                    if (cid.isNotBlank()) {
                                                        openChannelResult = YouTubeExtractor.ChannelResult(
                                                            channelId = cid,
                                                            name = hero.artist,
                                                            avatarUrl = hero.channelThumbnailUrl ?: "",
                                                            subscriberText = "",
                                                            videoCountText = "",
                                                            description = ""
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                        item(key = "shelf_${section.title}_$sIndex", contentType = "video_shelf") {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Spacer(Modifier.height(2.dp))
                                                LazyRow(
                                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    itemsIndexed(section.tracks.drop(1), key = { idx, track -> "${section.title}_${track.id}_shelf_${sIndex}_$idx" }, contentType = { _, _ -> "video_compact_shelf" }) { _, track ->
                                                        CompactVideoCard(
                                                            video = track,
                                                            onClick = {
                                                                viewModel.onTrackClicked(track)
                                                                playerController?.playWithRadio(track, playAsVideo = true)
                                                                onExpandPlayer()
                                                            },
                                                            onAddToQueue = { t -> playerController?.addToQueue(t) }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        val revealed = revealedCount(section.title, section.tracks.size)
                                        val visibleTracks = section.tracks.take(revealed)
                                        itemsIndexed(visibleTracks, key = { idx, track -> "${section.title}_${track.id}_${sIndex}_$idx" }, contentType = { _, _ -> "video_card" }) { _, track ->
                                            VideoCardEnhanced(
                                                video = track,
                                                showQuickAdd = true,
                                                onClick = {
                                                    viewModel.onTrackClicked(track)
                                                    playerController?.playWithRadio(track, playAsVideo = true)
                                                    onExpandPlayer()
                                                },
                                                onAddToQueue = { t -> playerController?.addToQueue(t) },
                                                onPlayNext = { t -> playerController?.playNext(t) },
                                                onChannelClick = { cid ->
                                                    if (cid.isNotBlank()) {
                                                        openChannelResult = YouTubeExtractor.ChannelResult(
                                                            channelId = cid,
                                                            name = track.artist,
                                                            avatarUrl = track.channelThumbnailUrl ?: "",
                                                            subscriberText = "",
                                                            videoCountText = "",
                                                            description = ""
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                        if (visibleTracks.size < section.tracks.size) {
                                            item(key = "more_${section.title}_$sIndex", contentType = { "load_more" }) {
                                                RevealMoreButton(revealed = revealed, total = section.tracks.size, onReveal = { revealMore(section.title, revealed, section.tracks.size) })
                                            }
                                        }
                                    }
                                }
                                HomeLayoutMode.COMPACT -> {
                                    val revealed = revealedCount(section.title, section.tracks.size)
                                    val visibleTracks = section.tracks.take(revealed)
                                    itemsIndexed(visibleTracks, key = { idx, track -> "${section.title}_${track.id}_${sIndex}_$idx" }, contentType = { _, _ -> "video_compact" }) { _, track ->
                                        VideoCardCompact(
                                            video = track,
                                            onClick = {
                                                viewModel.onTrackClicked(track)
                                                playerController?.playWithRadio(track, playAsVideo = true)
                                                onExpandPlayer()
                                            },
                                            onAddToQueue = { t -> playerController?.addToQueue(t) },
                                            onPlayNext = { t -> playerController?.playNext(t) },
                                            onChannelClick = { cid ->
                                                if (cid.isNotBlank()) {
                                                    openChannelResult = YouTubeExtractor.ChannelResult(
                                                        channelId = cid,
                                                        name = track.artist,
                                                        avatarUrl = track.channelThumbnailUrl ?: "",
                                                        subscriberText = "",
                                                        videoCountText = "",
                                                        description = ""
                                                    )
                                                }
                                            }
                                        )
                                    }
                                    if (visibleTracks.size < section.tracks.size) {
                                        item(key = "more_${section.title}_$sIndex", contentType = { "load_more" }) {
                                            RevealMoreButton(revealed = revealed, total = section.tracks.size, onReveal = { revealMore(section.title, revealed, section.tracks.size) })
                                        }
                                    }
                                }
                                HomeLayoutMode.GRID -> {
                                    val revealed = revealedCount(section.title, section.tracks.size)
                                    val chunked = gridChunksByTitle[section.title].orEmpty().take((revealed + 1) / 2)
                                    items(chunked, key = { chunk -> "${section.title}_grid_${chunk.firstOrNull()?.id}_${chunk.getOrNull(1)?.id}_$sIndex" }, contentType = { "video_grid" }) { pair ->
                                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            pair.forEach { track ->
                                                Box(modifier = Modifier.weight(1f)) {
                                                    VideoCardGrid(
                                                        video = track,
                                                        onClick = {
                                                            viewModel.onTrackClicked(track)
                                                            playerController?.playWithRadio(track, playAsVideo = true)
                                                            onExpandPlayer()
                                                        },
                                                        onChannelClick = { cid ->
                                                            if (cid.isNotBlank()) {
                                                                openChannelResult = YouTubeExtractor.ChannelResult(
                                                                    channelId = cid,
                                                                    name = track.artist,
                                                                    avatarUrl = track.channelThumbnailUrl ?: "",
                                                                    subscriberText = "",
                                                                    videoCountText = "",
                                                                    description = ""
                                                                )
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                    if (revealed < section.tracks.size) {
                                        item(key = "more_${section.title}_$sIndex", contentType = { "load_more" }) {
                                            RevealMoreButton(revealed = revealed, total = section.tracks.size, onReveal = { revealMore(section.title, revealed, section.tracks.size) })
                                        }
                                    }
                                }
                            }
                        } else {
                            item(key = "hrow_${section.title}_$sIndex") {
                                val rowTitleLower = section.title.lowercase()
                                val localizedRowTitle = when {
                                    rowTitleLower.contains("para ti") || rowTitleLower.contains("for you") -> stringResource(R.string.music_for_you)
                                    rowTitleLower.contains("tendencias") || rowTitleLower.contains("trending") -> stringResource(R.string.home_section_trending)
                                    rowTitleLower.contains("suscripciones") || rowTitleLower.contains("subscriptions") -> stringResource(R.string.home_section_subscriptions)
                                    rowTitleLower.contains("canales que sigues") || rowTitleLower.contains("channels you follow") -> stringResource(R.string.home_section_channels_followed)
                                    rowTitleLower.contains("descubrimiento") || rowTitleLower.contains("discover") -> stringResource(R.string.home_section_discover)
                                    rowTitleLower.contains("descargas") || rowTitleLower.contains("downloads") -> stringResource(R.string.home_section_downloads)
                                    else -> TSukiTopicCatalog.getLocalizedTopic(section.title, isEnglish)
                                }
                                HorizontalMediaRow(title = localizedRowTitle, tracks = section.tracks, isScrolling = isFeedScrolling, onTrackClick = { track ->
                                    viewModel.onTrackClicked(track)
                                    playerController?.playWithRadio(track, playAsVideo = true)
                                    onExpandPlayer()
                                })
                            }
                        }
                    }
                    if (uiState.isLoadingMore && uiState.forYouContinuation != null) {
                        item(key = "loading_more") {
                            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                                androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                            }
                        }
                    }
                }
            }
        }
        val activeInfo = accountInfo
        if (showAccountDialog && activeInfo != null) {
            com.example.tsuki.ui.components.AccountProfileSheet(
                accountInfo = activeInfo,
                accounts = accounts,
                activeAccountId = activeAccount?.id,
                onDismiss = { showAccountDialog = false },
                onSwitchAccount = { accountId ->
                    val targetLabel = accounts.firstOrNull { it.id == accountId }?.let {
                        it.accountInfo?.name?.takeIf { n -> n.isNotBlank() } ?: it.alias
                    }
                    viewModel.switchAccount(accountId) { switched ->
                        if (switched && !targetLabel.isNullOrBlank()) {
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.account_switched_to, targetLabel),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                onRemoveAccount = { accountId -> viewModel.removeAccount(accountId) },
                onAddAccount = onLoginClick,
                onSignOut = { viewModel.signOut() }
            )
        }
                }
            }
        }

    }
    }

    val playlistTarget = openPlaylist
    val route: Any? = playlistTarget ?: openChannelResult
    TsukiSharedHost(
        target = route,
        contentKey = {
            when (it) {
                is com.example.tsuki.network.TSukiPlaylist -> "pl_${it.id}"
                is YouTubeExtractor.ChannelResult -> "ch_${it.channelId}"
                else -> "base"
            }
        },
        depthOf = { if (it == null) 0 else 1 }
    ) { current ->
        when (current) {
            is com.example.tsuki.network.TSukiPlaylist -> {
                val playlist = current
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    PlaylistDetailScreen(
                        playlist = playlist,
                        innerTubeClient = innerTubeClient,
                        cookie = cookie,
                        visitorData = visitorData,
                        dataSyncId = dataSyncId,
                        playerController = playerController,
                        onTrackClick = { track ->
                            viewModel.onTrackClicked(track)
                            if (playerController != null) {
                                playerController.playWithRadio(track, playAsVideo = true)
                                onExpandPlayer()
                            }
                        },
                        onExpandPlayer = onExpandPlayer,
                        onBack = { openPlaylist = null }
                    )
                }
            }
            is YouTubeExtractor.ChannelResult -> {
                val channel = current
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    ChannelScreen(
                        channelId = channel.channelId,
                        channelName = channel.name,
                        subscriberText = channel.subscriberText,
                        avatarUrl = channel.avatarUrl,
                        onPlayVideo = { video, queue ->
                            if (playerController != null) {
                                viewModel.onTrackClicked(video)
                                playerController.playQueue(queue, queue.indexOf(video).coerceAtLeast(0), playAsVideo = true)
                                onExpandPlayer()
                            }
                        },
                        onPlayPlaylistTrack = { video, queue, title ->
                            if (playerController != null) {
                                viewModel.onTrackClicked(video)
                                playerController.playQueue(queue, queue.indexOf(video).coerceAtLeast(0), playAsVideo = true, queueTitle = title)
                                onExpandPlayer()
                            }
                        },
                        onBack = { openChannelResult = null }
                    )
                }
            }
            else -> BasePane()
        }
    }
}
