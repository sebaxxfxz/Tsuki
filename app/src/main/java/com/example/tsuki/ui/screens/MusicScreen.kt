package com.example.tsuki.ui.screens

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import com.example.tsuki.ui.components.TsukiSharedHost
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.data.local.WrappedPeriodReport
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.AudioQualityPolicy
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.SearchResultPolicy
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.ui.components.AccountProfileSheet
import com.example.tsuki.ui.components.AddToPlaylistSheet
import com.example.tsuki.ui.components.HomeRadialBackdrop
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.MusicHomeSkeleton
import com.example.tsuki.ui.components.MusicSectionHeader
import com.example.tsuki.ui.components.OfflineBanner
import com.example.tsuki.ui.components.TagSongSheet
import com.example.tsuki.ui.components.TrackCard
import com.example.tsuki.ui.components.search.MusicSearchContent
import com.example.tsuki.ui.viewmodels.MusicFeedViewModel
import com.example.tsuki.ui.viewmodels.MusicSearchViewModel
import com.example.tsuki.ui.wrapped.WrappedPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(
    trendingMusic: List<MediaTrack>,
    recommendations: List<MediaTrack>,
    isLoading: Boolean,
    onTrackClick: (MediaTrack) -> Unit,
    modifier: Modifier = Modifier,
    playerController: PlayerController? = null,
    onExpandPlayer: () -> Unit = {},
    onLoginClick: () -> Unit = {},
    feedViewModel: MusicFeedViewModel = koinViewModel(),
    musicSearchViewModel: MusicSearchViewModel = koinViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedState by feedViewModel.uiState.collectAsStateWithLifecycle()
    val searchState by musicSearchViewModel.uiState.collectAsStateWithLifecycle()
    val dataSaverActive by AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
    val accounts by feedViewModel.accounts.collectAsStateWithLifecycle()
    val activeAccount by feedViewModel.activeAccount.collectAsStateWithLifecycle()
    val currentAccountId = activeAccount?.id.orEmpty()
    val isLoggedIn by feedViewModel.isLoggedIn.collectAsStateWithLifecycle()
    val accountInfo by feedViewModel.accountInfo.collectAsStateWithLifecycle()
    val cookie by feedViewModel.cookie.collectAsStateWithLifecycle()
    val visitorData by feedViewModel.visitorData.collectAsStateWithLifecycle()
    val dataSyncId by feedViewModel.dataSyncId.collectAsStateWithLifecycle()
    val isOnline by feedViewModel.isOnline.collectAsStateWithLifecycle()
    val syncLikedEnabled by feedViewModel.syncLikedEnabled.collectAsStateWithLifecycle()
    val syncPlaylistsEnabled by feedViewModel.syncPlaylistsEnabled.collectAsStateWithLifecycle()
    val syncHistoryEnabled by feedViewModel.syncHistoryEnabled.collectAsStateWithLifecycle()
    val refreshSignal by feedViewModel.refreshSignal.collectAsStateWithLifecycle()

    var showAccountDialog by remember { mutableStateOf(false) }
    val playlistsRowState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    var selectedArtistId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedArtistChannelId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedArtistChannelName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedArtistChannelSubs by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedArtistChannelAvatar by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedAlbum by remember { mutableStateOf<MusicAlbumItem?>(null) }
    val detailSnack = remember { SnackbarHostState() }
    var playlistTrackTarget by remember { mutableStateOf<MediaTrack?>(null) }
    var tagTrackTarget by remember { mutableStateOf<MediaTrack?>(null) }
    var openPlaylist by remember { mutableStateOf<TSukiPlaylist?>(null) }
    var openedWrappedReport by remember { mutableStateOf<WrappedPeriodReport?>(null) }
    var dismissedWrappedWeekStart by remember { mutableStateOf<Long?>(null) }
    val showWrappedOverlay = openedWrappedReport != null
    val listState = rememberLazyListState()

    val weekPendingFlow = remember(feedViewModel, feedState.headerWeeklyReport?.periodStartMs) {
        feedViewModel.pendingWrappedWeekFlow(feedState.headerWeeklyReport?.periodStartMs)
    }
    val weekPending by weekPendingFlow.collectAsStateWithLifecycle(initialValue = false)
    val headerWrappedReport = remember(feedState.headerWeeklyReport, weekPending, dismissedWrappedWeekStart) {
        val report = feedState.headerWeeklyReport
        if (report != null && weekPending && dismissedWrappedWeekStart != report.periodStartMs) report else null
    }

    openedWrappedReport?.let { report ->
        WrappedPlayer(report = report, onDismiss = { openedWrappedReport = null })
    }

    LaunchedEffect(currentAccountId, cookie) {
        feedViewModel.syncAccountInfoIfNeeded(currentAccountId, cookie, visitorData)
    }
    LaunchedEffect(currentAccountId) {
        feedViewModel.hydrateDiskCache(currentAccountId, dataSaverActive)
    }
    LaunchedEffect(isLoggedIn, cookie, refreshSignal, feedState.cacheHydrated, dataSaverActive, currentAccountId, isOnline) {
        feedViewModel.loadPrimaryFeed(
            isLoggedInVal = isLoggedIn,
            cookieVal = cookie,
            visitorDataVal = visitorData,
            dataSyncIdVal = dataSyncId,
            refreshSignalVal = refreshSignal,
            dataSaverActive = dataSaverActive,
            currentAccountId = currentAccountId,
            isOnlineVal = isOnline,
            syncLiked = syncLikedEnabled,
            syncPlaylists = syncPlaylistsEnabled,
            syncHistory = syncHistoryEnabled
        )
    }
    LaunchedEffect(feedState.primaryFeedReady, refreshSignal, currentAccountId, dataSaverActive) {
        feedViewModel.loadQuickPicks(currentAccountId, refreshSignal, dataSaverActive, visitorData)
    }
    LaunchedEffect(refreshSignal, currentAccountId, showWrappedOverlay) {
        feedViewModel.loadWeeklyWrapped(currentAccountId, refreshSignal, showWrappedOverlay)
    }
    LaunchedEffect(refreshSignal, currentAccountId) {
        feedViewModel.loadForgottenFavorites(currentAccountId, refreshSignal)
    }
    LaunchedEffect(isOnline, feedState.primaryFeedReady, refreshSignal, dataSaverActive, currentAccountId) {
        feedViewModel.loadDiscovery(isOnline, dataSaverActive, currentAccountId, refreshSignal, trendingMusic, cookie, visitorData, dataSyncId)
        feedViewModel.loadAdaptiveSections(isOnline, dataSaverActive, currentAccountId, refreshSignal, cookie, visitorData)
        feedViewModel.loadSimilarBlocks(isOnline, dataSaverActive, currentAccountId, refreshSignal, visitorData)
    }

    fun playSearchResult(track: MediaTrack) {
        if (!isOnline) {
            Toast.makeText(context, context.getString(R.string.common_no_connection), Toast.LENGTH_SHORT).show()
            return
        }
        if (playerController != null) {
            val state = playerController.uiState.value
            val (queue, idx) = SearchResultPolicy.buildSearchPlaybackQueue(
                selected = track,
                existingQueue = state.queue,
                existingIndex = state.queueIndex,
                searchResults = searchState.songs
            )
            playerController.playQueue(tracks = queue, startIndex = idx, playAsVideo = false, isRadio = false)
            onExpandPlayer()
        } else {
            onTrackClick(track)
        }
    }

    var currentHour: Int by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    }
    LaunchedEffect(Unit) {
        while (true) {
            val now = Calendar.getInstance()
            val nextHour = (now.clone() as Calendar).apply {
                add(Calendar.HOUR_OF_DAY, 1)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 1)
                set(Calendar.MILLISECOND, 0)
            }
            delay((nextHour.timeInMillis - now.timeInMillis).coerceAtLeast(1000L))
            currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        }
    }

    val greeting = when (currentHour) {
        in 0..5 -> stringResource(R.string.music_greeting_night)
        in 6..11 -> stringResource(R.string.music_greeting_morning)
        in 12..18 -> stringResource(R.string.music_greeting_afternoon)
        else -> stringResource(R.string.music_greeting_evening)
    }
    val greetingName = accountInfo?.name?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }
    val headerTitle = if (greetingName != null) stringResource(R.string.music_greeting_personalized, greeting, greetingName) else greeting

    BackHandler(enabled = searchState.isActive && openPlaylist == null && selectedArtistChannelId == null && selectedArtistId == null && selectedAlbum == null) {
        musicSearchViewModel.onClose()
    }

    @Composable
    fun TrackOverlaySheets() {
        playlistTrackTarget?.let { track ->
            AddToPlaylistSheet(
                track = track,
                onDismiss = { playlistTrackTarget = null },
                onTag = {
                    tagTrackTarget = playlistTrackTarget
                    playlistTrackTarget = null
                }
            )
        }
        tagTrackTarget?.let { track ->
            TagSongSheet(track = track, onDismiss = { tagTrackTarget = null })
        }
    }

    @Composable
    fun PlaylistPane(playlist: TSukiPlaylist) {
        PlaylistDetailScreen(
            playlist = playlist,
            innerTubeClient = feedViewModel.innerTubeClient,
            cookie = cookie,
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            playerController = playerController,
            onTrackClick = onTrackClick,
            onExpandPlayer = onExpandPlayer,
            onBack = { openPlaylist = null }
        )
    }

    @Composable
    fun AlbumPane(album: MusicAlbumItem) {
        val clearAlbum = { selectedAlbum = null }
        AlbumDetailScreen(
            browseId = album.browseId,
            initial = album,
            cookie = cookie,
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            playerController = playerController,
            isOnline = isOnline,
            onExpandPlayer = onExpandPlayer,
            onBack = clearAlbum,
            onTrackMore = { playlistTrackTarget = it },
            onInvalid = {
                clearAlbum()
                scope.launch { detailSnack.showSnackbar(context.getString(R.string.common_error)) }
            }
        )
    }

    @Composable
    fun ChannelPane(channelId: String) {
        val clearChannel = {
            selectedArtistChannelId = null
            selectedArtistChannelName = null
            selectedArtistChannelSubs = null
            selectedArtistChannelAvatar = null
        }
        BackHandler(onBack = clearChannel)
        ChannelScreen(
            channelId = channelId,
            channelName = selectedArtistChannelName,
            subscriberText = selectedArtistChannelSubs,
            avatarUrl = selectedArtistChannelAvatar,
            playerController = playerController,
            onPlayVideo = { track, list ->
                val idx = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                playerController?.playQueue(list, idx, playAsVideo = true)
                onExpandPlayer()
            },
            onBack = clearChannel
        )
    }

    @Composable
    fun ArtistPane(artistId: String) {
        val clearDetail = { selectedArtistId = null }
        ArtistDetailScreen(
            browseId = artistId,
            cookie = cookie,
            visitorData = visitorData,
            playerController = playerController,
            isOnline = isOnline,
            onExpandPlayer = onExpandPlayer,
            onBack = clearDetail,
            onAlbumClick = { album ->
                openPlaylist = TSukiPlaylist(album.browseId, album.title, album.artist, album.thumbnails.lastOrNull())
            },
            onTrackMore = { playlistTrackTarget = it },
            onArtistClick = { selectedArtistId = it },
            onInvalid = {
                clearDetail()
                scope.launch { detailSnack.showSnackbar(context.getString(R.string.common_error)) }
            },
            onOpenChannel = { cid, name, subs, avatar ->
                selectedArtistChannelId = cid
                selectedArtistChannelName = name
                selectedArtistChannelSubs = subs
                selectedArtistChannelAvatar = avatar
            }
        )
    }

    @Composable
    fun SearchPane() {
        val searchEntrance = remember { Animatable(0f) }
        LaunchedEffect(Unit) { searchEntrance.animateTo(1f, M3MotionTokens.spatialFast()) }
        val nowPlaying by remember(playerController) {
            playerController?.uiState
                ?.map { (it.currentTrack?.let { track -> track.videoId ?: track.id }) to it.isPlaying }
                ?.distinctUntilChanged()
                ?: flowOf<Pair<String?, Boolean>>(null to false)
        }.collectAsStateWithLifecycle(initialValue = null to false)
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = searchEntrance.value
                    translationY = (1f - searchEntrance.value) * 20f
                }
        ) {
            MusicSearchContent(
                state = searchState,
                onQueryChange = musicSearchViewModel::onQueryChange,
                onSubmit = { musicSearchViewModel.onSubmit() },
                onClear = { musicSearchViewModel.onQueryChange("") },
                onBack = {
                    selectedArtistId = null
                    musicSearchViewModel.onClose()
                },
                onSuggestionClick = musicSearchViewModel::onSuggestionClick,
                onHistoryClick = musicSearchViewModel::onHistoryClick,
                onRemoveHistory = musicSearchViewModel::onRemoveHistory,
                onClearHistory = musicSearchViewModel::onClearHistory,
                onChipSelected = musicSearchViewModel::onChipSelected,
                onLoadMore = musicSearchViewModel::onLoadMore,
                onRetry = musicSearchViewModel::onRetry,
                onSongClick = { track -> playSearchResult(track) },
                onSongMoreClick = { track -> playlistTrackTarget = track },
                onAlbumClick = { album ->
                    openPlaylist = TSukiPlaylist(album.browseId, album.title, album.artist, album.thumbnails.lastOrNull())
                },
                onArtistClick = { artist -> selectedArtistId = artist.browseId },
                onPlaylistClick = { playlist ->
                    openPlaylist = TSukiPlaylist(playlist.playlistId, playlist.title, playlist.author.orEmpty(), playlist.thumbnails.lastOrNull())
                },
                onSuggestionItemClick = { suggestion ->
                    when (suggestion.itemType) {
                        com.example.tsuki.search.SearchSuggestionItemType.SONG,
                        com.example.tsuki.search.SearchSuggestionItemType.VIDEO -> {
                            val vid = suggestion.videoId
                            if (!vid.isNullOrBlank()) {
                                playSearchResult(
                                    MediaTrack(
                                        id = vid,
                                        title = suggestion.text,
                                        artist = suggestion.subtitle.orEmpty().ifBlank { "YouTube Music" },
                                        artworkUrl = suggestion.thumbnailUrl ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                                        isLocal = false,
                                        mediaType = com.example.tsuki.domain.model.MediaType.STREAM_AUDIO,
                                        videoId = vid,
                                        isVideoItem = suggestion.itemType == com.example.tsuki.search.SearchSuggestionItemType.VIDEO
                                    )
                                )
                            } else {
                                musicSearchViewModel.onSuggestionClick(suggestion.text)
                            }
                        }
                        com.example.tsuki.search.SearchSuggestionItemType.ARTIST -> {
                            val bid = suggestion.browseId
                            if (!bid.isNullOrBlank()) {
                                selectedArtistId = bid
                            } else {
                                musicSearchViewModel.onSuggestionClick(suggestion.text)
                            }
                        }
                        com.example.tsuki.search.SearchSuggestionItemType.ALBUM -> {
                            val bid = suggestion.browseId
                            if (!bid.isNullOrBlank()) {
                                openPlaylist = TSukiPlaylist(bid, suggestion.text, suggestion.subtitle.orEmpty(), suggestion.thumbnailUrl)
                            } else {
                                musicSearchViewModel.onSuggestionClick(suggestion.text)
                            }
                        }
                        com.example.tsuki.search.SearchSuggestionItemType.PLAYLIST -> {
                            val pid = suggestion.playlistId ?: suggestion.browseId?.removePrefix("VL")
                            if (!pid.isNullOrBlank()) {
                                openPlaylist = TSukiPlaylist(pid, suggestion.text, suggestion.subtitle.orEmpty(), suggestion.thumbnailUrl)
                            } else {
                                musicSearchViewModel.onSuggestionClick(suggestion.text)
                            }
                        }
                        com.example.tsuki.search.SearchSuggestionItemType.QUERY -> {
                            musicSearchViewModel.onSuggestionClick(suggestion.text)
                        }
                    }
                },
                onMoodClick = { mood -> musicSearchViewModel.onSuggestionClick(mood.title) },
                onLoadMoodArtwork = musicSearchViewModel::loadMoodArtwork,
                onFillQuery = musicSearchViewModel::onFillQueryFromSuggestion,
                currentTrackId = nowPlaying.first,
                isPlaying = nowPlaying.second
            )
            SnackbarHost(hostState = detailSnack, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp))
        }
    }

    @Composable
    fun FeedPane() {
    val activeInfo = accountInfo
    if (showAccountDialog && activeInfo != null) {
        AccountProfileSheet(
            accountInfo = activeInfo,
            accounts = accounts,
            activeAccountId = activeAccount?.id,
            onDismiss = { showAccountDialog = false },
            onSwitchAccount = { accountId ->
                val targetLabel = accounts.firstOrNull { it.id == accountId }?.let {
                    it.accountInfo?.name?.takeIf { n -> n.isNotBlank() } ?: it.alias
                }
                feedViewModel.switchAccount(accountId) { switched ->
                    if (switched && !targetLabel.isNullOrBlank()) {
                        Toast.makeText(context, context.getString(R.string.account_switched_to, targetLabel), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onRemoveAccount = { feedViewModel.removeAccount(it) },
            onAddAccount = onLoginClick,
            onSignOut = { feedViewModel.signOut() }
        )
    }

    PullToRefreshBox(
        isRefreshing = feedState.isPullRefreshing,
        onRefresh = { feedViewModel.manualRefresh(dataSaverActive, isLoggedIn, cookie) },
        modifier = modifier.fillMaxSize()
    ) {
        val effectiveHistoryTracks = remember(feedState.localHistorySnapshot, feedState.cloudHistoryTracks) { feedState.effectiveHistoryTracks }
        val heroTracks = remember(feedState.quickPicksTracks, effectiveHistoryTracks, trendingMusic) { feedState.heroTracks(trendingMusic) }
        val rediscoverTracks = remember(heroTracks, feedState.forgottenTracks, effectiveHistoryTracks, feedState.likedTracks, feedState.sessionRotationSeed, refreshSignal) {
            feedState.rediscoverTracks(heroTracks, refreshSignal)
        }
        val guestHeroTracks = remember(effectiveHistoryTracks, recommendations) {
            if (effectiveHistoryTracks.isNotEmpty()) effectiveHistoryTracks else recommendations
        }
        val guestHeroSlice = remember(guestHeroTracks) { guestHeroTracks.take(12) }
        val trendingSlice = remember(trendingMusic) { trendingMusic.take(20) }
        val showSkeleton = !feedState.hasAnyFeedContent(trendingMusic) && (feedState.isPersonalizedLoading || isLoading)

        Box(modifier = Modifier.fillMaxSize()) {
            HomeRadialBackdrop(modifier = Modifier.align(Alignment.TopCenter))
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 120.dp)
            ) {
                item(key = "music_header", contentType = "header") {
                    MusicFeedHeader(
                        headerTitle = headerTitle,
                        weeklySongsCount = feedState.weeklySongsCount,
                        headerWrappedReport = headerWrappedReport,
                        isLoggedIn = isLoggedIn,
                        accountInfo = accountInfo,
                        onOpenWrapped = { targetReport ->
                            dismissedWrappedWeekStart = targetReport.periodStartMs
                            openedWrappedReport = targetReport
                            feedViewModel.markWrappedOpened(targetReport.periodStartMs)
                        },
                        onOpenSearch = { musicSearchViewModel.onOpen() },
                        onOpenAccount = { showAccountDialog = true },
                        onLoginClick = onLoginClick
                    )
                }
                item(key = "offline_banner", contentType = "banner") {
                    OfflineBanner(visible = !isOnline)
                }
                if (showSkeleton) {
                    item(key = "music_skeleton", contentType = "skeleton") { MusicHomeSkeleton() }
                }
                if (isLoggedIn && !showSkeleton) {
                    musicLoggedInFeedItems(
                        feedState = feedState,
                        heroTracks = heroTracks,
                        rediscoverTracks = rediscoverTracks,
                        playlistsRowState = playlistsRowState,
                        syncLikedEnabled = syncLikedEnabled,
                        isLoggedIn = isLoggedIn,
                        isOnline = isOnline,
                        accountInfo = accountInfo,
                        playerController = playerController,
                        context = context,
                        onTrackClick = onTrackClick,
                        onExpandPlayer = onExpandPlayer,
                        onLoginClick = onLoginClick,
                        onOpenAccount = { showAccountDialog = true },
                        onOpenPlaylist = { openPlaylist = it },
                        onSelectArtist = { selectedArtistId = it },
                        onSelectAlbum = { selectedAlbum = it }
                    )
                }
                if (!isLoggedIn) {
                    musicGuestFeedItems(
                        feedState = feedState,
                        guestHeroTracks = guestHeroTracks,
                        guestHeroSlice = guestHeroSlice,
                        effectiveHistoryTracks = effectiveHistoryTracks,
                        playerController = playerController,
                        onTrackClick = onTrackClick,
                        onExpandPlayer = onExpandPlayer,
                        onLoginClick = onLoginClick,
                        onOpenPlaylist = { openPlaylist = it },
                        onSelectArtist = { selectedArtistId = it },
                        onSelectAlbum = { selectedAlbum = it }
                    )
                }
                if (trendingMusic.isNotEmpty()) {
                    item(key = "music_trending", contentType = "tracks_row") {
                        Column(modifier = Modifier.padding(bottom = 20.dp)) {
                            MusicSectionHeader(label = stringResource(R.string.music_trending), title = stringResource(R.string.music_trending_title), count = trendingMusic.size, onClick = {
                                if (playerController != null) { playerController.playQueue(trendingMusic, 0, false); onExpandPlayer() }
                            })
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                itemsIndexed(trendingSlice, key = { i, track -> "trend_${track.id}_$i" }, contentType = { _, _ -> "track_card" }) { _, track ->
                                    TrackCard(track = track, onClick = {
                                        if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
                                    })
                                }
                            }
                        }
                    }
                }
            }
            SnackbarHost(hostState = detailSnack, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp))
        }
    }
    }

    val route: MusicRoute = openPlaylist?.let { MusicRoute.Playlist(it) }
        ?: selectedAlbum?.let { MusicRoute.Album(it) }
        ?: selectedArtistChannelId?.let { MusicRoute.Channel(it) }
        ?: selectedArtistId?.let { MusicRoute.Artist(it) }
        ?: if (searchState.isActive) MusicRoute.Search else MusicRoute.Feed
    TsukiSharedHost(
        target = route,
        contentKey = { it.key },
        depthOf = {
            when (it) {
                MusicRoute.Feed -> 0
                MusicRoute.Search -> 1
                is MusicRoute.Artist, is MusicRoute.Channel -> 2
                is MusicRoute.Album, is MusicRoute.Playlist -> 3
            }
        }
    ) { current ->
        when (current) {
            is MusicRoute.Playlist -> PlaylistPane(current.playlist)
            is MusicRoute.Album -> AlbumPane(current.album)
            is MusicRoute.Channel -> ChannelPane(current.id)
            is MusicRoute.Artist -> ArtistPane(current.id)
            MusicRoute.Search -> SearchPane()
            MusicRoute.Feed -> FeedPane()
        }
    }
    TrackOverlaySheets()
}

private sealed class MusicRoute(val key: String) {
    class Playlist(val playlist: TSukiPlaylist) : MusicRoute("pl_${playlist.id}")
    class Album(val album: MusicAlbumItem) : MusicRoute("al_${album.browseId}")
    class Channel(val id: String) : MusicRoute("ch_$id")
    class Artist(val id: String) : MusicRoute("ar_$id")
    data object Search : MusicRoute("search")
    data object Feed : MusicRoute("feed")
}
