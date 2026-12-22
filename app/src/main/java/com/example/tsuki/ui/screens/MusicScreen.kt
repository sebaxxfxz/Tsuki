package com.example.tsuki.ui.screens

import com.example.tsuki.ui.components.TrackCard
import com.example.tsuki.ui.components.TrackListItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tsuki.domain.model.MediaTrack
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.MusicSearchFilter
import com.example.tsuki.network.MusicTypedSearchResult
import com.example.tsuki.network.SearchResultPolicy
import com.example.tsuki.network.TSukiContentLocale
import com.example.tsuki.network.TSukiFeedSection
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.ui.components.AccountPlaylistsHeader
import com.example.tsuki.ui.components.AlbumSearchRow
import com.example.tsuki.ui.components.ArtistChannelsCarousel
import com.example.tsuki.ui.components.ArtistSearchRow
import com.example.tsuki.ui.components.CommunityPlaylistEntry
import com.example.tsuki.ui.components.CommunityPlaylistsCarousel
import com.example.tsuki.ui.components.CompactTrackShelf
import com.example.tsuki.ui.components.FeaturedAlbumsCarousel
import com.example.tsuki.ui.components.PlaylistSearchRow
import com.example.tsuki.ui.components.TypedSearchSectionTitle
import com.example.tsuki.ui.components.MusicHeroCard
import com.example.tsuki.ui.components.MusicHomeSkeleton
import com.example.tsuki.ui.components.MusicSectionHeader
import com.example.tsuki.ui.components.PlaylistCard
import com.example.tsuki.ui.components.QuickPicksHeroSection
import com.example.tsuki.ui.components.OfflineBanner
import com.example.tsuki.util.ConnectivityObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

import androidx.compose.material3.ExperimentalMaterial3Api
import com.example.tsuki.ui.components.AddToPlaylistSheet
import com.example.tsuki.ui.components.TagSongSheet
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.data.local.TsukiQuickPicksProvider
import com.example.tsuki.data.local.SearchHistoryStore
import com.example.tsuki.data.recommendation.MusicTasteEngine
import com.example.tsuki.data.recommendation.MusicTasteRepository
import com.example.tsuki.domain.model.MediaType
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.ShimmerChipRow
import com.example.tsuki.ui.components.ShimmerTrackListRows
import androidx.compose.animation.core.Animatable
import androidx.compose.material.icons.rounded.History
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow

@Serializable
private data class TSukiPersonalizedCache(
    val hl: String,
    val accountId: String = "",
    val version: Int = 6,
    val savedAt: Long = 0L,
    val discoverySavedAt: Long = 0L,
    val sections: List<TSukiFeedSection> = emptyList(),
    val playlists: List<TSukiPlaylist> = emptyList(),
    val history: List<MediaTrack> = emptyList(),
    val continuation: String? = null,
    val similarSections: List<TSukiFeedSection> = emptyList(),
    val likedTracks: List<MediaTrack> = emptyList(),
    val communityPlaylists: List<CommunityPlaylistEntry> = emptyList(),
    val featuredArtists: List<MusicArtistItem> = emptyList(),
    val featuredAlbums: List<MusicAlbumItem> = emptyList(),
    val quickPicks: List<MediaTrack> = emptyList()
)

internal object MusicFeedReloadPolicy {
    fun shouldReloadPrimary(
        sessionLoadedAccountId: String?,
        currentAccountId: String,
        lastHandledRefreshSignal: Int,
        refreshSignal: Int
    ): Boolean {
        if (sessionLoadedAccountId != currentAccountId) return true
        if (refreshSignal != lastHandledRefreshSignal) return true
        return false
    }

    fun shouldReloadSecondary(
        loadedAccountId: String?,
        currentAccountId: String,
        loadedSignal: Int,
        refreshSignal: Int
    ): Boolean {
        if (loadedAccountId != currentAccountId) return true
        if (refreshSignal != loadedSignal) return true
        return false
    }
}

internal object MusicHomeMemory {
    const val DISCOVERY_MAX_AGE_MS = 30 * 60_000L

    @Volatile var savedAt = 0L
    @Volatile var accountId = ""
    @Volatile var sessionLoadedAccountId: String? = null
    @Volatile var lastHandledRefreshSignal: Int = -1
    @Volatile var quickPicksLoadedAccountId: String? = null
    @Volatile var quickPicksLoadedSignal: Int = -1
    @Volatile var discoveryLoadedAccountId: String? = null
    @Volatile var discoveryLoadedSignal: Int = -1
    @Volatile var adaptiveLoadedAccountId: String? = null
    @Volatile var adaptiveLoadedSignal: Int = -1
    @Volatile var similarLoadedAccountId: String? = null
    @Volatile var similarLoadedSignal: Int = -1
    @Volatile var forgottenLoadedAccountId: String? = null
    @Volatile var forgottenLoadedSignal: Int = -1
    @Volatile var accountInfoFetchedKey: String? = null
    @Volatile var weeklyLoadedAccountId: String? = null
    @Volatile var weeklyLoadedSignal: Int = -1
    @Volatile var headerWeeklyReport: com.example.tsuki.data.local.WrappedPeriodReport? = null
    @Volatile var weeklySongsCount: Int = 0
    @Volatile var sessionSeed: Long = System.currentTimeMillis() / (15L * 60_000L)
    @Volatile var discoverySavedAt = 0L
    @Volatile var discoverySeedKey = ""
    @Volatile var sections: List<TSukiFeedSection> = emptyList()
    @Volatile var playlists: List<TSukiPlaylist> = emptyList()
    @Volatile var history: List<MediaTrack> = emptyList()
    @Volatile var continuation: String? = null
    @Volatile var similarSections: List<TSukiFeedSection> = emptyList()
    @Volatile var likedTracks: List<MediaTrack> = emptyList()
    @Volatile var communityPlaylists: List<CommunityPlaylistEntry> = emptyList()
    @Volatile var featuredArtists: List<MusicArtistItem> = emptyList()
    @Volatile var featuredAlbums: List<MusicAlbumItem> = emptyList()
    @Volatile var quickPicks: List<MediaTrack> = emptyList()
    @Volatile var forgottenTracks: List<MediaTrack> = emptyList()
    @Volatile var localHistorySnapshot: List<MediaTrack> = emptyList()
    @Volatile var homeCommunityPlaylists: List<TSukiPlaylist> = emptyList()
    @Volatile var homeArtists: List<MusicArtistItem> = emptyList()
    @Volatile var homeAlbums: List<MusicAlbumItem> = emptyList()

    fun isFresh(currentAccountId: String = accountId): Boolean =
        !MusicFeedReloadPolicy.shouldReloadPrimary(
            sessionLoadedAccountId = sessionLoadedAccountId,
            currentAccountId = currentAccountId,
            lastHandledRefreshSignal = lastHandledRefreshSignal,
            refreshSignal = MusicRefreshBus.refreshFlow.value
        )

    fun isDiscoveryFresh(seedKey: String): Boolean =
        System.currentTimeMillis() - discoverySavedAt < DISCOVERY_MAX_AGE_MS &&
            discoverySeedKey == seedKey &&
            communityPlaylists.size >= 6 &&
            communityPlaylists.any { it.previewTracks.size >= 3 } &&
            featuredArtists.isNotEmpty() &&
            featuredAlbums.isNotEmpty()

    fun invalidateDiscovery() {
        discoverySavedAt = 0L
        discoverySeedKey = ""
    }

    fun prepareForManualRefresh() {
        sessionLoadedAccountId = null
        lastHandledRefreshSignal = -1
        quickPicksLoadedSignal = -1
        discoveryLoadedSignal = -1
        adaptiveLoadedSignal = -1
        similarLoadedSignal = -1
        forgottenLoadedSignal = -1
        weeklyLoadedSignal = -1
        discoverySavedAt = 0L
        discoverySeedKey = ""
        sessionSeed = System.currentTimeMillis() / (15L * 60_000L)
    }

    fun store(s: List<TSukiFeedSection>, p: List<TSukiPlaylist>, h: List<MediaTrack>) {
        sections = s; playlists = p; history = h; savedAt = System.currentTimeMillis()
    }

    fun storeAdvanced(
        s: List<TSukiFeedSection>,
        p: List<TSukiPlaylist>,
        h: List<MediaTrack> = history,
        cont: String? = null,
        sim: List<TSukiFeedSection> = emptyList()
    ) {
        sections = s; playlists = p; history = h; continuation = cont; similarSections = sim; savedAt = System.currentTimeMillis()
    }

    fun invalidate() {
        savedAt = 0L
        accountId = ""
        sessionLoadedAccountId = null
        lastHandledRefreshSignal = -1
        quickPicksLoadedAccountId = null
        quickPicksLoadedSignal = -1
        discoveryLoadedAccountId = null
        discoveryLoadedSignal = -1
        adaptiveLoadedAccountId = null
        adaptiveLoadedSignal = -1
        similarLoadedAccountId = null
        similarLoadedSignal = -1
        forgottenLoadedAccountId = null
        forgottenLoadedSignal = -1
        accountInfoFetchedKey = null
        weeklyLoadedAccountId = null
        weeklyLoadedSignal = -1
        headerWeeklyReport = null
        weeklySongsCount = 0
        sessionSeed = System.currentTimeMillis() / (15L * 60_000L)
        discoverySavedAt = 0L
        discoverySeedKey = ""
        sections = emptyList()
        playlists = emptyList()
        history = emptyList()
        continuation = null
        similarSections = emptyList()
        likedTracks = emptyList()
        communityPlaylists = emptyList()
        featuredArtists = emptyList()
        featuredAlbums = emptyList()
        quickPicks = emptyList()
        forgottenTracks = emptyList()
        localHistorySnapshot = emptyList()
        homeCommunityPlaylists = emptyList()
        homeArtists = emptyList()
        homeAlbums = emptyList()
        MusicAdaptiveMemory.cacheKey = ""
        MusicAdaptiveMemory.sections = emptyList()
    }
}

object MusicRefreshBus {
    private val _refreshFlow = MutableStateFlow(0)
    val refreshFlow: StateFlow<Int> = _refreshFlow
    fun trigger() { _refreshFlow.value++ }
}

private fun dedupeFeedSections(sections: List<TSukiFeedSection>): List<TSukiFeedSection> {
    val seenIds = mutableSetOf<String>()
    return sections.mapNotNull { section ->
        val perChannel = mutableMapOf<String, Int>()
        val tracks = section.tracks.filter { track ->
            if (!seenIds.add(track.id)) return@filter false
            val key = track.channelId ?: track.artist.ifBlank { track.id }
            val used = perChannel[key] ?: 0
            if (used >= 4) false else {
                perChannel[key] = used + 1
                true
            }
        }
        if (tracks.isNotEmpty()) section.copy(tracks = tracks) else null
    }
}

private val normalizeFeedKeyRegex = Regex("[^\\p{L}\\p{N}]+")

private fun normalizeFeedKey(text: String): String =
    text.lowercase().replace(normalizeFeedKeyRegex, " ").trim()

private fun diversifyCommunityPlaylists(
    homePlaylists: List<TSukiPlaylist>,
    seedBuckets: List<Pair<String, List<TSukiPlaylist>>>,
    excludedIds: Set<String>,
    targetCount: Int = 10
): List<TSukiPlaylist> {
    val result = mutableListOf<TSukiPlaylist>()
    val seenIds = mutableSetOf<String>()
    val seenTitles = mutableSetOf<String>()
    val perAuthor = mutableMapOf<String, Int>()

    fun tryAccept(pl: TSukiPlaylist, maxPerAuthor: Int): Boolean {
        if (pl.id.isBlank() || pl.id in excludedIds) return false
        if (pl.id.startsWith("OLAK") || pl.id.startsWith("MPRE")) return false
        if (pl.id in seenIds) return false
        val titleKey = normalizeFeedKey(pl.title)
        if (titleKey.isNotBlank() && titleKey in seenTitles) return false
        val authorKey = normalizeFeedKey(pl.subtitle.substringBefore("•"))
        if (authorKey.isNotBlank() && (perAuthor[authorKey] ?: 0) >= maxPerAuthor) return false

        seenIds.add(pl.id)
        if (titleKey.isNotBlank()) seenTitles.add(titleKey)
        if (authorKey.isNotBlank()) perAuthor[authorKey] = (perAuthor[authorKey] ?: 0) + 1
        result.add(pl)
        return true
    }

    for (pl in homePlaylists) {
        if (result.size >= 3) break
        tryAccept(pl, maxPerAuthor = 1)
    }

    val maxRounds = 3
    for (round in 0 until maxRounds) {
        if (result.size >= targetCount) break
        for ((_, bucket) in seedBuckets) {
            if (result.size >= targetCount) break
            val picked = bucket.firstOrNull { candidate ->
                tryAccept(candidate, maxPerAuthor = if (round == 0) 1 else 2)
            }
            if (picked == null && round >= 1) {
                bucket.firstOrNull { candidate ->
                    candidate.id.isNotBlank() &&
                        candidate.id !in excludedIds &&
                        !candidate.id.startsWith("OLAK") &&
                        !candidate.id.startsWith("MPRE") &&
                        candidate.id !in seenIds &&
                        tryAccept(candidate, maxPerAuthor = 2)
                }
            }
        }
    }

    return result
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(
    trendingMusic: List<MediaTrack>,
    recommendations: List<MediaTrack>,
    isLoading: Boolean,
    onTrackClick: (MediaTrack) -> Unit,
    modifier: Modifier = Modifier,
    playerController: com.example.tsuki.playback.PlayerController? = null,
    onExpandPlayer: () -> Unit = {},
    onLoginClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val authManager = remember { YouTubeAuthManager.getInstance(context) }
    val innerTubeClient = remember { TSukiInnerTubeClient.getInstance() }
    val dataSaverActive by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
    val accounts by authManager.accounts.collectAsStateWithLifecycle()
    val activeAccount by authManager.activeAccount.collectAsStateWithLifecycle()
    val currentAccountId = activeAccount?.id.orEmpty()
    val isLoggedIn by authManager.isLoggedIn.collectAsStateWithLifecycle(initialValue = false)
    val accountInfo by authManager.accountInfo.collectAsStateWithLifecycle(initialValue = null)
    val cookie by authManager.cookie.collectAsStateWithLifecycle(initialValue = null)
    val visitorData by authManager.visitorData.collectAsStateWithLifecycle(initialValue = null)
    val dataSyncId by authManager.dataSyncId.collectAsStateWithLifecycle(initialValue = null)

    LaunchedEffect(currentAccountId, cookie) {
        val c = cookie
        if (!c.isNullOrBlank() && currentAccountId.isNotBlank()) {
            val fetchKey = "$currentAccountId:${c.hashCode()}"
            if (MusicHomeMemory.accountInfoFetchedKey == fetchKey) return@LaunchedEffect
            val fresh = withContext(Dispatchers.IO) {
                innerTubeClient.fetchAccountInfo(c, visitorData)
            }
            if (fresh != null) {
                MusicHomeMemory.accountInfoFetchedKey = fetchKey
                authManager.updateActiveAccountInfo(fresh)
            }
        }
    }

    var showAccountDialog by remember { mutableStateOf(false) }
    val musicSearchViewModel: com.example.tsuki.ui.viewmodels.MusicSearchViewModel = viewModel()
    val playlistsRowState = androidx.compose.runtime.saveable.rememberSaveable(
        saver = androidx.compose.foundation.lazy.LazyListState.Saver
    ) { androidx.compose.foundation.lazy.LazyListState() }
    val searchState by musicSearchViewModel.uiState.collectAsStateWithLifecycle()
    var selectedArtistId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var selectedArtistChannelId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var selectedArtistChannelName by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var selectedArtistChannelSubs by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var selectedArtistChannelAvatar by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var selectedAlbum by remember { mutableStateOf<MusicAlbumItem?>(null) }
    val detailSnack = remember { SnackbarHostState() }

    var personalizedSections by remember { mutableStateOf(MusicHomeMemory.sections) }
    var isPersonalizedLoading by remember { mutableStateOf(false) }
    var isPullRefreshing by remember { mutableStateOf(false) }
    var userPlaylists by remember { mutableStateOf(MusicHomeMemory.playlists) }
    var personalizedContinuation by remember { mutableStateOf(MusicHomeMemory.continuation) }
    var similarSections by remember { mutableStateOf(MusicHomeMemory.similarSections) }
    var likedTracks by remember { mutableStateOf(MusicHomeMemory.likedTracks) }
    var isSessionExpired by remember { mutableStateOf(false) }
    val historyManager = remember { WatchHistoryManager.getInstance(context) }
    val refreshSignal by MusicRefreshBus.refreshFlow.collectAsStateWithLifecycle(initialValue = 0)
    var localHistorySnapshot by remember { mutableStateOf(MusicHomeMemory.localHistorySnapshot) }
    var cloudHistoryTracks by remember { mutableStateOf(MusicHomeMemory.history) }
    val effectiveHistoryTracks = remember(localHistorySnapshot, cloudHistoryTracks) {
        (localHistorySnapshot + cloudHistoryTracks).distinctBy { it.videoId ?: it.id }
    }
    val sessionRotationSeed = MusicHomeMemory.sessionSeed
    val quickPicksProvider = remember(innerTubeClient, dataSaverActive) {
        TsukiQuickPicksProvider(context, if (dataSaverActive) null else innerTubeClient)
    }
    var quickPicksTracks by remember { mutableStateOf(MusicHomeMemory.quickPicks) }
    var adaptiveSections by remember { mutableStateOf(MusicAdaptiveMemory.sections) }
    var homeCommunityPlaylists by remember { mutableStateOf(MusicHomeMemory.homeCommunityPlaylists) }
    var communityPlaylists by remember { mutableStateOf(MusicHomeMemory.communityPlaylists) }
    var homeArtists by remember { mutableStateOf(MusicHomeMemory.homeArtists) }
    var homeAlbums by remember { mutableStateOf(MusicHomeMemory.homeAlbums) }
    var featuredArtists by remember { mutableStateOf(MusicHomeMemory.featuredArtists) }
    var featuredAlbums by remember { mutableStateOf(MusicHomeMemory.featuredAlbums) }
    var forgottenTracks by remember { mutableStateOf(MusicHomeMemory.forgottenTracks) }
    var primaryFeedReady by remember {
        mutableStateOf(
            !MusicFeedReloadPolicy.shouldReloadPrimary(
                sessionLoadedAccountId = MusicHomeMemory.sessionLoadedAccountId,
                currentAccountId = currentAccountId,
                lastHandledRefreshSignal = MusicHomeMemory.lastHandledRefreshSignal,
                refreshSignal = refreshSignal
            )
        )
    }
    var cacheHydrated by remember { mutableStateOf(MusicHomeMemory.sessionLoadedAccountId == currentAccountId) }
    var diskCacheValidForSaver by remember { mutableStateOf(false) }

    LaunchedEffect(primaryFeedReady, refreshSignal, currentAccountId, dataSaverActive) {
        if (!primaryFeedReady) return@LaunchedEffect
        if (!MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = MusicHomeMemory.quickPicksLoadedAccountId,
                currentAccountId = currentAccountId,
                loadedSignal = MusicHomeMemory.quickPicksLoadedSignal,
                refreshSignal = refreshSignal
            )
        ) {
            if (quickPicksTracks.isEmpty() && MusicHomeMemory.quickPicks.isNotEmpty()) {
                quickPicksTracks = MusicHomeMemory.quickPicks
            }
            return@LaunchedEffect
        }
        val likedIds = likedTracks.mapNotNull { it.videoId ?: it.id }.toSet()
        val dynamicSeed = TsukiQuickPicksProvider.currentDailySeed() * 31L +
            sessionRotationSeed * 17L +
            refreshSignal * 997L
        val extraCandidates = personalizedSections.flatMap { it.tracks }.take(30) +
            cloudHistoryTracks.take(20) +
            likedTracks.take(20)
        val picks = quickPicksProvider.getQuickPicks(
            likedTrackIds = likedIds,
            visitorData = visitorData,
            targetCount = 20,
            seed = dynamicSeed,
            extraCandidates = extraCandidates
        )
        if (picks.isNotEmpty() || quickPicksTracks.isEmpty()) {
            quickPicksTracks = picks
            MusicHomeMemory.quickPicks = picks
        }
        MusicHomeMemory.quickPicksLoadedAccountId = currentAccountId
        MusicHomeMemory.quickPicksLoadedSignal = refreshSignal
    }

    val playerPrefs = remember { com.example.tsuki.data.local.PlayerPreferences(context) }
    val homePrefs = remember { com.example.tsuki.data.local.HomePreferences(context) }
    val syncLikedEnabled by playerPrefs.syncLikedEnabled.collectAsStateWithLifecycle(initialValue = true)
    val syncPlaylistsEnabled by playerPrefs.syncPlaylistsEnabled.collectAsStateWithLifecycle(initialValue = true)
    val syncHistoryEnabled by playerPrefs.syncHistoryEnabled.collectAsStateWithLifecycle(initialValue = true)
    val localPlaylistManager = remember { com.example.tsuki.data.local.LocalPlaylistManager.getInstance(context) }
    val favManager = remember { com.example.tsuki.data.local.FavoritesManager.getInstance(context) }

    var playlistTrackTarget by remember { mutableStateOf<MediaTrack?>(null) }
    var tagTrackTarget by remember { mutableStateOf<MediaTrack?>(null) }
    var openPlaylist by remember { mutableStateOf<TSukiPlaylist?>(null) }
    val personalCacheFile = remember { java.io.File(context.cacheDir, "tsuki_music_personalized.json") }
    val personalCacheJson = remember { Json { ignoreUnknownKeys = true } }

    val scope = rememberCoroutineScope()
    val extractor = remember { YouTubeExtractor() }
    val focusManager = LocalFocusManager.current
    var headerWeeklyReport by remember { mutableStateOf(MusicHomeMemory.headerWeeklyReport) }
    var openedWrappedReport by remember { mutableStateOf<com.example.tsuki.data.local.WrappedPeriodReport?>(null) }
    var dismissedWrappedWeekStart by remember { mutableStateOf<Long?>(null) }
    val showWrappedOverlay = openedWrappedReport != null

    val weekPendingFlow = remember(homePrefs, headerWeeklyReport?.periodStartMs) {
        val ws = headerWeeklyReport?.periodStartMs
        if (ws != null) homePrefs.pendingWrappedWeek(ws) else kotlinx.coroutines.flow.flowOf(false)
    }
    val weekPending by weekPendingFlow.collectAsStateWithLifecycle(initialValue = false)

    val headerWrappedReport = remember(headerWeeklyReport, weekPending, dismissedWrappedWeekStart) {
        val report = headerWeeklyReport
        if (report != null && weekPending && dismissedWrappedWeekStart != report.periodStartMs) {
            report
        } else {
            null
        }
    }

    openedWrappedReport?.let { report ->
        com.example.tsuki.ui.wrapped.WrappedPlayer(
            report = report,
            onDismiss = { openedWrappedReport = null }
        )
    }
    var weeklySongsCount: Int by remember { mutableIntStateOf(MusicHomeMemory.weeklySongsCount) }

    LaunchedEffect(refreshSignal, currentAccountId) {
        if (showWrappedOverlay) return@LaunchedEffect
        if (!MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = MusicHomeMemory.weeklyLoadedAccountId,
                currentAccountId = currentAccountId,
                loadedSignal = MusicHomeMemory.weeklyLoadedSignal,
                refreshSignal = refreshSignal
            )
        ) {
            if (headerWeeklyReport == null && MusicHomeMemory.headerWeeklyReport != null) {
                headerWeeklyReport = MusicHomeMemory.headerWeeklyReport
            }
            if (weeklySongsCount == 0 && MusicHomeMemory.weeklySongsCount > 0) {
                weeklySongsCount = MusicHomeMemory.weeklySongsCount
            }
            return@LaunchedEffect
        }
        val (closedWeek, currentWeek) = withContext(Dispatchers.IO) {
            val closed = historyManager.getWeeklyWrappedReport(inProgress = false)
            val current = historyManager.getWeeklyWrappedReport(inProgress = true)
            closed to current
        }
        val count = currentWeek?.plays ?: closedWeek?.plays ?: 0
        headerWeeklyReport = closedWeek
        weeklySongsCount = count
        MusicHomeMemory.headerWeeklyReport = closedWeek
        MusicHomeMemory.weeklySongsCount = count
        MusicHomeMemory.weeklyLoadedAccountId = currentAccountId
        MusicHomeMemory.weeklyLoadedSignal = refreshSignal
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val connectivity = remember { ConnectivityObserver.getInstance(context) }
    val isOnline by connectivity.networkStatus.collectAsStateWithLifecycle(initialValue = connectivity.isCurrentlyOnline())

    suspend fun persistHomeCache() {
        withContext(Dispatchers.IO) {
            try {
                personalCacheFile.writeText(
                    personalCacheJson.encodeToString(
                        TSukiPersonalizedCache.serializer(),
                        TSukiPersonalizedCache(
                            hl = TSukiContentLocale.hl(),
                            accountId = currentAccountId,
                            version = 6,
                            savedAt = System.currentTimeMillis(),
                            discoverySavedAt = MusicHomeMemory.discoverySavedAt,
                            sections = personalizedSections,
                            playlists = userPlaylists,
                            history = cloudHistoryTracks.take(40),
                            continuation = personalizedContinuation,
                            similarSections = similarSections,
                            likedTracks = likedTracks.take(60),
                            communityPlaylists = communityPlaylists,
                            featuredArtists = featuredArtists,
                            featuredAlbums = featuredAlbums,
                            quickPicks = quickPicksTracks.take(20)
                        )
                    )
                )
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(currentAccountId) {
        if (MusicHomeMemory.sessionLoadedAccountId == currentAccountId) {
            cacheHydrated = true
            return@LaunchedEffect
        }
        diskCacheValidForSaver = false
        val cached = withContext(Dispatchers.IO) {
            try {
                if (personalCacheFile.exists()) {
                    personalCacheJson.decodeFromString<TSukiPersonalizedCache>(personalCacheFile.readText())
                } else null
            } catch (_: Exception) { null }
        }
        val accountMatches = cached != null && (
            (cached.version >= 6 && cached.accountId == currentAccountId) ||
                (!dataSaverActive && cached.version >= 3 && cached.accountId.isEmpty())
        )
        if (cached != null && accountMatches && cached.hl == TSukiContentLocale.hl() &&
            System.currentTimeMillis() - cached.savedAt < 24L * 60L * 60_000L
        ) {
            if (personalizedSections.isEmpty() && cached.sections.isNotEmpty()) personalizedSections = cached.sections
            if (userPlaylists.isEmpty() && cached.playlists.isNotEmpty()) {
                userPlaylists = cached.playlists.map {
                    it.copy(subtitle = com.example.tsuki.network.cleanCachedSubtitle(it.subtitle))
                }
            }
            if (cloudHistoryTracks.isEmpty() && cached.history.isNotEmpty()) {
                cloudHistoryTracks = cached.history
                MusicHomeMemory.history = cached.history
            }
            if (personalizedContinuation == null) personalizedContinuation = cached.continuation
            if (similarSections.isEmpty() && cached.similarSections.isNotEmpty()) similarSections = cached.similarSections
            if (likedTracks.isEmpty() && cached.likedTracks.isNotEmpty()) {
                likedTracks = cached.likedTracks
                MusicHomeMemory.likedTracks = cached.likedTracks
            }
            if (quickPicksTracks.isEmpty() && cached.quickPicks.isNotEmpty()) {
                quickPicksTracks = cached.quickPicks
                MusicHomeMemory.quickPicks = cached.quickPicks
            }
            val discoveryAge = System.currentTimeMillis() - (if (cached.discoverySavedAt > 0L) cached.discoverySavedAt else cached.savedAt)
            if (communityPlaylists.isEmpty() && cached.communityPlaylists.isNotEmpty()) {
                val cleanedCommunity = cached.communityPlaylists.map { entry ->
                    entry.copy(
                        playlist = entry.playlist.copy(
                            subtitle = com.example.tsuki.network.cleanCachedSubtitle(entry.playlist.subtitle)
                        )
                    )
                }
                communityPlaylists = cleanedCommunity
                MusicHomeMemory.communityPlaylists = cleanedCommunity
            }
            if (featuredArtists.isEmpty() && cached.featuredArtists.isNotEmpty()) {
                featuredArtists = cached.featuredArtists
                MusicHomeMemory.featuredArtists = cached.featuredArtists
            }
            if (featuredAlbums.isEmpty() && cached.featuredAlbums.isNotEmpty()) {
                featuredAlbums = cached.featuredAlbums
                MusicHomeMemory.featuredAlbums = cached.featuredAlbums
            }
            if (discoveryAge < MusicHomeMemory.DISCOVERY_MAX_AGE_MS && MusicHomeMemory.discoverySavedAt == 0L) {
                MusicHomeMemory.discoverySavedAt = if (cached.discoverySavedAt > 0L) cached.discoverySavedAt else cached.savedAt
            }
            if (cached.sections.isNotEmpty() && cached.version >= 6 && cached.accountId == currentAccountId) {
                diskCacheValidForSaver = true
            }
            isPersonalizedLoading = false
        }
        cacheHydrated = true
    }

    LaunchedEffect(refreshSignal, currentAccountId) {
        if (!MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = MusicHomeMemory.forgottenLoadedAccountId,
                currentAccountId = currentAccountId,
                loadedSignal = MusicHomeMemory.forgottenLoadedSignal,
                refreshSignal = refreshSignal
            )
        ) {
            if (forgottenTracks.isEmpty() && MusicHomeMemory.forgottenTracks.isNotEmpty()) {
                forgottenTracks = MusicHomeMemory.forgottenTracks
            }
            return@LaunchedEffect
        }
        val loadedForgotten = withContext(Dispatchers.IO) {
            runCatching { historyManager.getForgottenFavorites(limit = 12) }.getOrDefault(emptyList())
        }
        forgottenTracks = loadedForgotten
        MusicHomeMemory.forgottenTracks = loadedForgotten
        MusicHomeMemory.forgottenLoadedAccountId = currentAccountId
        MusicHomeMemory.forgottenLoadedSignal = refreshSignal
    }

    LaunchedEffect(isOnline, primaryFeedReady, refreshSignal, dataSaverActive, currentAccountId) {
        if (dataSaverActive || !isOnline || !primaryFeedReady) return@LaunchedEffect
        if (!MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = MusicHomeMemory.discoveryLoadedAccountId,
                currentAccountId = currentAccountId,
                loadedSignal = MusicHomeMemory.discoveryLoadedSignal,
                refreshSignal = refreshSignal
            )
        ) {
            return@LaunchedEffect
        }

        val discoverySeedKey = "${cloudHistoryTracks.firstOrNull()?.id.orEmpty()}_${likedTracks.firstOrNull()?.id.orEmpty()}"
        val discoveryStale = !MusicHomeMemory.isDiscoveryFresh(discoverySeedKey)
        val needCommunity = refreshSignal > 0 ||
            discoveryStale ||
            communityPlaylists.size < 6 ||
            communityPlaylists.none { it.previewTracks.size >= 3 }
        val needArtists = refreshSignal > 0 || discoveryStale || featuredArtists.isEmpty()
        val needAlbums = refreshSignal > 0 || discoveryStale || featuredAlbums.isEmpty()
        if (!needCommunity && !needArtists && !needAlbums) {
            MusicHomeMemory.discoveryLoadedAccountId = currentAccountId
            MusicHomeMemory.discoveryLoadedSignal = refreshSignal
            return@LaunchedEffect
        }

        val rotationRng = java.util.Random(
            sessionRotationSeed * 31L + refreshSignal * 997L
        )

        val seedArtists = withContext(Dispatchers.IO) {
            val nowMs = System.currentTimeMillis()
            val tasteArtists = runCatching {
                val repo = com.example.tsuki.data.recommendation.MusicTasteRepository.getInstance(context)
                com.example.tsuki.data.recommendation.MusicTasteEngine.artistCandidates(repo.snapshot(), nowMs)
                    .map { it.artist.trim() }
                    .filter { it.isNotBlank() }
            }.getOrDefault(emptyList())
            val fromRecent = (localHistorySnapshot.take(15) + cloudHistoryTracks.take(15))
                .mapNotNull { t ->
                    com.example.tsuki.data.local.ArtistNameNormalizer
                        .extractPrimaryArtist(t.artist, t.album)
                        .trim()
                        .takeIf { it.isNotBlank() }
                }
            val fromHistory = historyManager.getTopArtists(
                limit = 12,
                fromTimestamp = nowMs - 30L * 24L * 3600L * 1000L
            ).map { it.title.trim() }.filter { it.isNotBlank() }
            val fromAccount = (likedTracks + personalizedSections.flatMap { it.tracks })
                .mapNotNull { t ->
                    com.example.tsuki.data.local.ArtistNameNormalizer
                        .extractPrimaryArtist(t.artist, t.album)
                        .trim()
                        .takeIf { it.isNotBlank() }
                }
            val fromTrending = trendingMusic.mapNotNull { t ->
                com.example.tsuki.data.local.ArtistNameNormalizer
                    .extractPrimaryArtist(t.artist, t.album)
                    .trim()
                    .takeIf { it.isNotBlank() }
            }
            val seen = mutableSetOf<String>()
            val userPool = (tasteArtists + fromHistory + fromAccount + fromRecent)
                .filter { name ->
                    val key = normalizeFeedKey(name)
                    key.isNotBlank() && seen.add(key)
                }
            val fullPool = if (userPool.size >= 5) {
                userPool
            } else {
                (userPool + fromTrending).filter { name ->
                    val key = normalizeFeedKey(name)
                    key.isNotBlank() && (userPool.any { normalizeFeedKey(it) == key } || seen.add(key))
                }.distinctBy { normalizeFeedKey(it) }
            }
            val anchor = fullPool.take(2)
            val rotating = fullPool.drop(2).shuffled(rotationRng)
            (anchor + rotating).take(6)
        }

        if (needCommunity) {
            val userPlaylistIds = userPlaylists.map { it.id }.toSet()
            val fromHome = homeCommunityPlaylists
                .filter { it.id.isNotBlank() && it.id !in userPlaylistIds }
                .distinctBy { it.id }
                .shuffled(rotationRng)

            val queryModifiers = listOf("", " mix", " playlist", " radio")
            val seedBuckets = if (seedArtists.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    coroutineScope {
                        val jobs: List<kotlinx.coroutines.Deferred<Pair<String, List<TSukiPlaylist>>>> =
                            seedArtists.take(5).mapIndexed { idx, seed ->
                                async {
                                    val suffix = queryModifiers[(idx + refreshSignal + sessionRotationSeed.toInt()).let { Math.floorMod(it, queryModifiers.size) }]
                                    val list = runCatching {
                                        innerTubeClient.searchCommunityPlaylists(
                                            query = (seed + suffix).trim(),
                                            visitorData = visitorData,
                                            cookie = cookie
                                        )
                                    }.getOrDefault(emptyList()).shuffled(rotationRng)
                                    seed to list
                                }
                            }
                        jobs.awaitAll()
                    }
                }
            } else {
                emptyList()
            }

            val foundPlaylists = withContext(Dispatchers.Default) {
                diversifyCommunityPlaylists(
                    homePlaylists = fromHome,
                    seedBuckets = seedBuckets,
                    excludedIds = userPlaylistIds,
                    targetCount = 9
                )
            }

            if (foundPlaylists.isNotEmpty()) {
                if (communityPlaylists.isEmpty()) {
                    communityPlaylists = foundPlaylists.map { CommunityPlaylistEntry(playlist = it) }
                }
                val cookieVal = cookie.orEmpty()
                val enrichablePlaylists = foundPlaylists.filterNot {
                    it.id.startsWith("RDCLAK") || it.id.startsWith("RDTMAK")
                }
                if (com.example.tsuki.network.AudioQualityPolicy.isActive()) {
                    val liteEntries = foundPlaylists.map { CommunityPlaylistEntry(playlist = it, previewTracks = emptyList()) }
                    communityPlaylists = liteEntries
                    MusicHomeMemory.communityPlaylists = liteEntries
                } else {
                val firstBatch = enrichablePlaylists.take(4)
                val secondBatch = enrichablePlaylists.drop(4)

                val firstEnriched = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val jobs: List<kotlinx.coroutines.Deferred<CommunityPlaylistEntry>> =
                            firstBatch.map { pl ->
                                async {
                                    val tracks = runCatching {
                                        innerTubeClient.fetchPlaylistTracks(pl.id, cookieVal, visitorData, dataSyncId, maxTracks = 5).take(5)
                                    }.getOrDefault(emptyList())
                                    CommunityPlaylistEntry(
                                        playlist = pl.copy(thumbnailUrl = pl.thumbnailUrl ?: tracks.firstOrNull()?.artworkUrl),
                                        previewTracks = tracks
                                    )
                                }
                            }
                        jobs.awaitAll()
                    }
                }
                val firstWithTracks = firstEnriched.filter { it.previewTracks.isNotEmpty() }
                if (firstWithTracks.isNotEmpty()) {
                    communityPlaylists = firstWithTracks
                }

                val secondEnriched = if (secondBatch.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        coroutineScope {
                            val jobs: List<kotlinx.coroutines.Deferred<CommunityPlaylistEntry>> =
                                secondBatch.map { pl ->
                                    async {
                                        val tracks = runCatching {
                                            innerTubeClient.fetchPlaylistTracks(pl.id, cookieVal, visitorData, dataSyncId, maxTracks = 5).take(5)
                                        }.getOrDefault(emptyList())
                                        CommunityPlaylistEntry(
                                            playlist = pl.copy(thumbnailUrl = pl.thumbnailUrl ?: tracks.firstOrNull()?.artworkUrl),
                                            previewTracks = tracks
                                        )
                                    }
                                }
                            jobs.awaitAll()
                        }
                    }
                } else emptyList()

                val allEnriched = firstEnriched + secondEnriched
                val withTracks = allEnriched.filter { it.previewTracks.isNotEmpty() }
                val finalEntries = if (withTracks.isNotEmpty()) withTracks else allEnriched
                communityPlaylists = finalEntries
                MusicHomeMemory.communityPlaylists = finalEntries
                }
            }
        }

        if (needArtists) {
            val searchedArtists = if (seedArtists.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    coroutineScope {
                        val jobs: List<kotlinx.coroutines.Deferred<List<MusicArtistItem>>> =
                            seedArtists.take(5).map { seed ->
                                async {
                                    runCatching {
                                        innerTubeClient.searchArtists(seed, visitorData, cookie).take(3)
                                    }.getOrDefault(emptyList())
                                }
                            }
                        jobs.awaitAll().flatten()
                    }
                }
            } else emptyList()
            val seenArtistIds = mutableSetOf<String>()
            val seenArtistNames = mutableSetOf<String>()
            val combinedArtists = (searchedArtists.shuffled(rotationRng) + homeArtists.shuffled(rotationRng)).filter { artist ->
                artist.browseId.isNotBlank() &&
                    artist.name.isNotBlank() &&
                    seenArtistIds.add(artist.browseId) &&
                    seenArtistNames.add(normalizeFeedKey(artist.name))
            }.take(12)
            if (combinedArtists.isNotEmpty()) {
                featuredArtists = combinedArtists
                MusicHomeMemory.featuredArtists = combinedArtists
            }
        }

        if (needAlbums) {
            val albumBuckets = if (seedArtists.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    coroutineScope {
                        val jobs: List<kotlinx.coroutines.Deferred<List<MusicAlbumItem>>> =
                            seedArtists.take(5).map { seed ->
                                async {
                                    runCatching {
                                        innerTubeClient.searchAlbums(seed, visitorData, cookie).take(6).shuffled(rotationRng)
                                    }.getOrDefault(emptyList())
                                }
                            }
                        jobs.awaitAll()
                    }
                }
            } else emptyList()
            val seenAlbumIds = mutableSetOf<String>()
            val merged = mutableListOf<MusicAlbumItem>()
            for (round in 0 until 2) {
                if (merged.size >= 12) break
                for (bucket in albumBuckets) {
                    if (merged.size >= 12) break
                    val pick = bucket.getOrNull(round) ?: continue
                    if (pick.browseId.isNotBlank() && pick.title.isNotBlank() && seenAlbumIds.add(pick.browseId)) {
                        merged.add(pick)
                    }
                }
            }
            for (album in homeAlbums.shuffled(rotationRng)) {
                if (merged.size >= 12) break
                if (album.browseId.isNotBlank() && album.title.isNotBlank() && seenAlbumIds.add(album.browseId)) {
                    merged.add(album)
                }
            }
            if (merged.isNotEmpty()) {
                featuredAlbums = merged
                MusicHomeMemory.featuredAlbums = merged
            }
        }

        MusicHomeMemory.discoverySavedAt = System.currentTimeMillis()
        MusicHomeMemory.discoverySeedKey = discoverySeedKey
        MusicHomeMemory.discoveryLoadedAccountId = currentAccountId
        MusicHomeMemory.discoveryLoadedSignal = refreshSignal
        persistHomeCache()
    }

    LaunchedEffect(isOnline, primaryFeedReady, refreshSignal, dataSaverActive, currentAccountId) {
        if (dataSaverActive || !isOnline || !primaryFeedReady) return@LaunchedEffect
        if (!MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = MusicHomeMemory.adaptiveLoadedAccountId,
                currentAccountId = currentAccountId,
                loadedSignal = MusicHomeMemory.adaptiveLoadedSignal,
                refreshSignal = refreshSignal
            )
        ) {
            if (adaptiveSections.isEmpty() && MusicAdaptiveMemory.sections.isNotEmpty()) {
                adaptiveSections = MusicAdaptiveMemory.sections
            }
            return@LaunchedEffect
        }
        val similarSeedIds = MusicHomeMemory.similarSections.flatMap { it.tracks }.map { it.id }.toSet()
        val built = withContext(Dispatchers.IO) {
            runCatching {
                buildMusicAdaptiveSections(
                    context = context,
                    visitorData = visitorData,
                    cookie = cookie.orEmpty(),
                    similarSeedIds = similarSeedIds
                )
            }.getOrDefault(emptyList())
        }
        if (built.isNotEmpty()) {
            adaptiveSections = built
        }
        MusicHomeMemory.adaptiveLoadedAccountId = currentAccountId
        MusicHomeMemory.adaptiveLoadedSignal = refreshSignal
    }

    LaunchedEffect(isOnline, primaryFeedReady, refreshSignal, dataSaverActive, currentAccountId) {
        if (dataSaverActive || !isOnline || !primaryFeedReady) return@LaunchedEffect
        if (!MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = MusicHomeMemory.similarLoadedAccountId,
                currentAccountId = currentAccountId,
                loadedSignal = MusicHomeMemory.similarLoadedSignal,
                refreshSignal = refreshSignal
            )
        ) {
            return@LaunchedEffect
        }
        val rng = java.util.Random(sessionRotationSeed * 19L + refreshSignal * 313L)
        val seedsForSimilar = withContext(Dispatchers.IO) {
            val nowMs = System.currentTimeMillis()
            val tasteTracks = runCatching {
                val repo = MusicTasteRepository.getInstance(context)
                MusicTasteEngine.trackCandidates(repo.snapshot(), nowMs).map { c ->
                    MediaTrack(
                        id = c.videoId,
                        title = c.title,
                        artist = c.artist,
                        artworkUrl = null,
                        isLocal = false,
                        mediaType = MediaType.STREAM_AUDIO,
                        videoId = c.videoId,
                        isVideoItem = false
                    )
                }
            }.getOrDefault(emptyList())
            val sustainedTracks = runCatching {
                historyManager.getSustainedAudioTracks(limit = 12)
            }.getOrDefault(emptyList())
            val pool = (tasteTracks + sustainedTracks + likedTracks.take(15) + cloudHistoryTracks.take(10))
                .filter { !it.isVideoItem }
                .distinctBy { it.videoId ?: it.id }
            pool.shuffled(rng).take(3)
        }
        if (seedsForSimilar.isNotEmpty()) {
            val mapped = withContext(Dispatchers.IO) {
                runCatching {
                    innerTubeClient.fetchSimilarBlocks(seedsForSimilar, visitorData, 1, 8)
                        .take(1)
                        .map { (title, tracks) -> TSukiFeedSection(title, tracks) }
                }.getOrDefault(emptyList())
            }
            if (mapped.isNotEmpty()) {
                similarSections = mapped
                MusicHomeMemory.storeAdvanced(personalizedSections, userPlaylists, cloudHistoryTracks, personalizedContinuation, similarSections)
                persistHomeCache()
            }
        }
        MusicHomeMemory.similarLoadedAccountId = currentAccountId
        MusicHomeMemory.similarLoadedSignal = refreshSignal
    }

    LaunchedEffect(isLoggedIn, cookie, refreshSignal, cacheHydrated, dataSaverActive, currentAccountId, isOnline) {
        if (!cacheHydrated) return@LaunchedEffect
        val needsReload = MusicFeedReloadPolicy.shouldReloadPrimary(
            sessionLoadedAccountId = MusicHomeMemory.sessionLoadedAccountId,
            currentAccountId = currentAccountId,
            lastHandledRefreshSignal = MusicHomeMemory.lastHandledRefreshSignal,
            refreshSignal = refreshSignal
        )
        if (!needsReload) {
            personalizedSections = MusicHomeMemory.sections
            userPlaylists = MusicHomeMemory.playlists
            personalizedContinuation = MusicHomeMemory.continuation
            similarSections = MusicHomeMemory.similarSections
            if (MusicHomeMemory.likedTracks.isNotEmpty()) likedTracks = MusicHomeMemory.likedTracks
            if (MusicHomeMemory.quickPicks.isNotEmpty()) quickPicksTracks = MusicHomeMemory.quickPicks
            isPersonalizedLoading = false
            primaryFeedReady = true
            isPullRefreshing = false
            return@LaunchedEffect
        }

        val snapshotHistory = withContext(Dispatchers.IO) {
            runCatching { historyManager.getRecentTracks(20).filter { !it.isVideoItem } }.getOrDefault(emptyList())
        }
        localHistorySnapshot = snapshotHistory
        MusicHomeMemory.localHistorySnapshot = snapshotHistory

        if (isLoggedIn && !cookie.isNullOrBlank()) {
            if (dataSaverActive && diskCacheValidForSaver && personalizedSections.isNotEmpty() && !isPullRefreshing && refreshSignal == 0) {
                MusicHomeMemory.accountId = currentAccountId
                MusicHomeMemory.sessionLoadedAccountId = currentAccountId
                MusicHomeMemory.lastHandledRefreshSignal = refreshSignal
                MusicHomeMemory.storeAdvanced(personalizedSections, userPlaylists, cloudHistoryTracks, personalizedContinuation, similarSections)
                isPersonalizedLoading = false
                primaryFeedReady = true
                isPullRefreshing = false
                return@LaunchedEffect
            }

            if (personalizedSections.isEmpty() && quickPicksTracks.isEmpty()) {
                isPersonalizedLoading = true
            }
            val loadedSignature = (personalizedSections.flatMap { it.tracks } + similarSections.flatMap { it.tracks }).joinToString(",") { it.id }

            val ck = cookie ?: ""
            var fetchSucceeded = false
            try {
                if (dataSaverActive) {
                    val localPlaylists = withContext(Dispatchers.IO) {
                        try {
                            com.example.tsuki.data.local.LocalPlaylistManager.getInstance(context).getPlaylistSummaries().map { pl ->
                                TSukiPlaylist(
                                    id = pl.id.toString(),
                                    title = pl.name,
                                    subtitle = context.getString(R.string.music_subtitle_source, context.getString(R.string.music_source_local), context.resources.getQuantityString(R.plurals.songs_count, pl.trackCount, pl.trackCount)),
                                    thumbnailUrl = pl.firstTrackThumbnail
                                )
                            }
                        } catch (_: Exception) { emptyList() }
                    }
                    if (userPlaylists.isEmpty() && localPlaylists.isNotEmpty()) userPlaylists = localPlaylists
                    if (likedTracks.isEmpty()) {
                        val localFavs = withContext(Dispatchers.IO) {
                            runCatching { com.example.tsuki.data.local.FavoritesManager.getInstance(context).getFavoriteTracks() }.getOrDefault(emptyList())
                        }
                        if (localFavs.isNotEmpty()) likedTracks = localFavs
                    }
                    val feed = withContext(Dispatchers.IO) {
                        innerTubeClient.fetchMusicPersonalizedFeed(ck, visitorData, dataSyncId, null)
                    }
                    if (feed.communityPlaylists.isNotEmpty()) {
                        homeCommunityPlaylists = feed.communityPlaylists
                        MusicHomeMemory.homeCommunityPlaylists = feed.communityPlaylists
                    }
                    if (feed.artists.isNotEmpty()) {
                        homeArtists = feed.artists
                        MusicHomeMemory.homeArtists = feed.artists
                    }
                    if (feed.albums.isNotEmpty()) {
                        homeAlbums = feed.albums
                        MusicHomeMemory.homeAlbums = feed.albums
                    }
                    if (feed.sections.isNotEmpty()) {
                        personalizedSections = withContext(Dispatchers.Default) { dedupeFeedSections(feed.sections) }
                        personalizedContinuation = feed.continuation
                        diskCacheValidForSaver = true
                        fetchSucceeded = true
                    }
                    isSessionExpired = false
                } else {
                    coroutineScope {
                        val feedDeferred = async(Dispatchers.IO) { innerTubeClient.fetchMusicPersonalizedFeed(ck, visitorData, dataSyncId, null) }
                        val playlistsJob = launch(Dispatchers.IO) {
                            val local = try {
                                com.example.tsuki.data.local.LocalPlaylistManager.getInstance(context).getPlaylistSummaries().map { pl ->
                                    TSukiPlaylist(
                                        id = pl.id.toString(),
                                        title = pl.name,
                                        subtitle = context.getString(R.string.music_subtitle_source, context.getString(R.string.music_source_local), context.resources.getQuantityString(R.plurals.songs_count, pl.trackCount, pl.trackCount)),
                                        thumbnailUrl = pl.firstTrackThumbnail
                                    )
                                }
                            } catch (_: Exception) { emptyList() }
                            if (local.isNotEmpty()) {
                                withContext(Dispatchers.Main) {
                                    if (userPlaylists.isEmpty()) userPlaylists = local
                                }
                            }
                            val cloud = if (syncPlaylistsEnabled && ck.isNotBlank()) {
                                try { innerTubeClient.fetchUserPlaylists(ck, visitorData, dataSyncId) } catch (_: Exception) { emptyList() }
                            } else emptyList()
                            val mergedPlaylists = local + cloud
                            withContext(Dispatchers.Main) { userPlaylists = mergedPlaylists }
                        }
                        val likedJob = launch(Dispatchers.IO) {
                            val liked = if (syncLikedEnabled && ck.isNotBlank()) {
                                val f = try { innerTubeClient.fetchLikedMusicTracks(ck, visitorData, dataSyncId) } catch (_: Exception) { emptyList() }
                                if (f.isNotEmpty()) f else com.example.tsuki.data.local.FavoritesManager.getInstance(context).getFavoriteTracks()
                            } else {
                                com.example.tsuki.data.local.FavoritesManager.getInstance(context).getFavoriteTracks()
                            }
                            withContext(Dispatchers.Main) {
                                likedTracks = liked
                                MusicHomeMemory.likedTracks = liked
                            }
                        }
                        val historyJob = launch(Dispatchers.IO) {
                            if (syncHistoryEnabled && ck.isNotBlank()) {
                                val remoteHistory = try { innerTubeClient.fetchMusicHistory(ck, visitorData, dataSyncId) } catch (_: Exception) { emptyList() }
                                if (remoteHistory.isNotEmpty()) {
                                    withContext(Dispatchers.Main) {
                                        cloudHistoryTracks = remoteHistory
                                        MusicHomeMemory.history = remoteHistory
                                    }
                                }
                            }
                        }

                        val feed = feedDeferred.await()
                        if (feed.communityPlaylists.isNotEmpty()) {
                            homeCommunityPlaylists = feed.communityPlaylists
                            MusicHomeMemory.homeCommunityPlaylists = feed.communityPlaylists
                        }
                        if (feed.artists.isNotEmpty()) {
                            homeArtists = feed.artists
                            MusicHomeMemory.homeArtists = feed.artists
                        }
                        if (feed.albums.isNotEmpty()) {
                            homeAlbums = feed.albums
                            MusicHomeMemory.homeAlbums = feed.albums
                        }
                        if (feed.sections.isNotEmpty()) {
                            personalizedSections = withContext(Dispatchers.Default) { dedupeFeedSections(feed.sections) }
                            personalizedContinuation = feed.continuation
                            fetchSucceeded = true
                        } else {
                            val fallback = innerTubeClient.fetchPersonalizedHomeFeed(ck, visitorData, dataSyncId)
                            if (fallback.sections.isNotEmpty()) {
                                personalizedSections = withContext(Dispatchers.Default) { dedupeFeedSections(fallback.sections) }
                                fetchSucceeded = true
                            }
                        }
                        isPersonalizedLoading = false
                        primaryFeedReady = true
                        playlistsJob.join()
                        likedJob.join()
                        historyJob.join()
                    }
                    isSessionExpired = false
                }
            } catch (e: Exception) {
                if (e.message?.contains("401") == true || e.message?.contains("403") == true) isSessionExpired = true
            } finally {
                isPersonalizedLoading = false
                isPullRefreshing = false
                primaryFeedReady = true
            }
            MusicHomeMemory.accountId = currentAccountId
            if (isOnline && fetchSucceeded) {
                MusicHomeMemory.sessionLoadedAccountId = currentAccountId
                MusicHomeMemory.lastHandledRefreshSignal = refreshSignal
            }
            MusicHomeMemory.storeAdvanced(personalizedSections, userPlaylists, cloudHistoryTracks, personalizedContinuation, similarSections)
            val freshSignature = (personalizedSections.flatMap { it.tracks } + similarSections.flatMap { it.tracks }).joinToString(",") { it.id }
            if (freshSignature != loadedSignature || communityPlaylists.isNotEmpty()) {
                persistHomeCache()
            }
        } else {
            personalizedSections = emptyList()
            personalizedContinuation = null
            similarSections = emptyList()
            isSessionExpired = false
            try {
                val localSummaries = withContext(Dispatchers.IO) { localPlaylistManager.getPlaylistSummaries() }
                userPlaylists = localSummaries.map { summary ->
                    TSukiPlaylist(
                        id = "local_${summary.id}",
                        title = summary.name,
                        subtitle = context.getString(R.string.music_subtitle_source, context.getString(R.string.music_source_local_playlist), context.resources.getQuantityString(R.plurals.songs_count, summary.trackCount, summary.trackCount)),
                        thumbnailUrl = summary.firstTrackThumbnail
                    )
                }
                likedTracks = withContext(Dispatchers.IO) { favManager.getFavoriteTracks() }
            } catch (_: Exception) {} finally {
                MusicHomeMemory.accountId = currentAccountId
                MusicHomeMemory.playlists = userPlaylists
                MusicHomeMemory.likedTracks = likedTracks
                MusicHomeMemory.sessionLoadedAccountId = currentAccountId
                MusicHomeMemory.lastHandledRefreshSignal = refreshSignal
                primaryFeedReady = true
                isPullRefreshing = false
            }
        }
    }


    fun playSearchResult(track: MediaTrack) {
        if (!isOnline) {
            android.widget.Toast.makeText(context, context.getString(R.string.common_no_connection), android.widget.Toast.LENGTH_SHORT).show()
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
            playerController.playQueue(
                tracks = queue,
                startIndex = idx,
                playAsVideo = false,
                isRadio = false
            )
            onExpandPlayer()
        } else {
            onTrackClick(track)
        }
    }

    var currentHour: Int by remember { mutableIntStateOf(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) }

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        currentHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    }

    LaunchedEffect(Unit) {
        while (true) {
            val now = java.util.Calendar.getInstance()
            val nextHour = (now.clone() as java.util.Calendar).apply {
                add(java.util.Calendar.HOUR_OF_DAY, 1)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 1)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val delayMs = (nextHour.timeInMillis - now.timeInMillis).coerceAtLeast(1000L)
            delay(delayMs)
            currentHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        }
    }

    val greeting = when (currentHour) {
        in 0..5 -> stringResource(R.string.music_greeting_night)
        in 6..11 -> stringResource(R.string.music_greeting_morning)
        in 12..18 -> stringResource(R.string.music_greeting_afternoon)
        else -> stringResource(R.string.music_greeting_evening)
    }
    val greetingName = accountInfo?.name?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }
    val headerTitle = if (greetingName != null) {
        stringResource(R.string.music_greeting_personalized, greeting, greetingName)
    } else {
        greeting
    }

    BackHandler(enabled = searchState.isActive && openPlaylist == null && selectedArtistChannelId == null && selectedArtistId == null && selectedAlbum == null) {
        musicSearchViewModel.onClose()
    }

    openPlaylist?.let { playlist ->
        PlaylistDetailScreen(
            playlist = playlist,
            innerTubeClient = innerTubeClient,
            cookie = cookie,
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            playerController = playerController,
            onTrackClick = onTrackClick,
            onExpandPlayer = onExpandPlayer,
            onBack = { openPlaylist = null }
        )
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
        return
    }

    selectedAlbum?.let { album ->
        val clearAlbum = { selectedAlbum = null }
        val onAlbumInvalid: () -> Unit = {
            clearAlbum()
            scope.launch {
                detailSnack.showSnackbar(context.getString(R.string.common_error))
            }
        }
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
            onInvalid = onAlbumInvalid
        )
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
        return
    }

    selectedArtistChannelId?.let { channelId ->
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
        return
    }

    selectedArtistId?.let { artistId ->
        val clearDetail = { selectedArtistId = null }
        val onBrowseInvalid: () -> Unit = {
            clearDetail()
            scope.launch {
                detailSnack.showSnackbar(context.getString(R.string.common_error))
            }
        }
        ArtistDetailScreen(
            browseId = artistId,
            cookie = cookie,
            visitorData = visitorData,
            playerController = playerController,
            isOnline = isOnline,
            onExpandPlayer = onExpandPlayer,
            onBack = clearDetail,
            onAlbumClick = { album ->
                openPlaylist = TSukiPlaylist(
                    id = album.browseId,
                    title = album.title,
                    subtitle = album.artist,
                    thumbnailUrl = album.thumbnails.lastOrNull()
                )
            },
            onTrackMore = { playlistTrackTarget = it },
            onInvalid = onBrowseInvalid,
            onOpenChannel = { cid, name, subs, avatar ->
                selectedArtistChannelId = cid
                selectedArtistChannelName = name
                selectedArtistChannelSubs = subs
                selectedArtistChannelAvatar = avatar
            }
        )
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
        return
    }

    if (searchState.isActive) {
        val searchEntrance = remember { Animatable(0f) }
        LaunchedEffect(Unit) { searchEntrance.animateTo(1f, M3MotionTokens.spatialFast()) }
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = searchEntrance.value
                    translationY = (1f - searchEntrance.value) * 20f
                }
        ) {
            com.example.tsuki.ui.components.search.MusicSearchContent(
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
                    openPlaylist = TSukiPlaylist(
                        id = album.browseId,
                        title = album.title,
                        subtitle = album.artist,
                        thumbnailUrl = album.thumbnails.lastOrNull()
                    )
                },
                onArtistClick = { artist -> selectedArtistId = artist.browseId },
                onPlaylistClick = { playlist ->
                    openPlaylist = TSukiPlaylist(
                        id = playlist.playlistId,
                        title = playlist.title,
                        subtitle = playlist.author.orEmpty(),
                        thumbnailUrl = playlist.thumbnails.lastOrNull()
                    )
                }
            )
            SnackbarHost(
                hostState = detailSnack,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 120.dp)
            )
        }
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
        return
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
                scope.launch {
                    val switched = authManager.switchAccount(accountId)
                    if (switched) {
                        MusicHomeMemory.invalidate()
                        personalizedSections = emptyList()
                        userPlaylists = emptyList()
                        likedTracks = emptyList()
                        similarSections = emptyList()
                        quickPicksTracks = emptyList()
                        adaptiveSections = emptyList()
                        forgottenTracks = emptyList()
                        communityPlaylists = emptyList()
                        featuredArtists = emptyList()
                        featuredAlbums = emptyList()
                        personalizedContinuation = null
                        MusicRefreshBus.trigger()
                        if (!targetLabel.isNullOrBlank()) {
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.account_switched_to, targetLabel),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            },
            onRemoveAccount = { accountId ->
                scope.launch { authManager.removeAccount(accountId) }
            },
            onAddAccount = onLoginClick,
            onSignOut = {
                scope.launch {
                    authManager.logout()
                    MusicHomeMemory.invalidate()
                    personalizedSections = emptyList()
                    userPlaylists = emptyList()
                    likedTracks = emptyList()
                    similarSections = emptyList()
                    quickPicksTracks = emptyList()
                    adaptiveSections = emptyList()
                    forgottenTracks = emptyList()
                    communityPlaylists = emptyList()
                    featuredArtists = emptyList()
                    featuredAlbums = emptyList()
                    personalizedContinuation = null
                    MusicRefreshBus.trigger()
                }
            }
        )
    }

    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = isPullRefreshing,
        onRefresh = {
            if (dataSaverActive && (!isLoggedIn || cookie.isNullOrBlank())) {
                isPullRefreshing = false
                return@PullToRefreshBox
            }
            isPullRefreshing = true
            MusicHomeMemory.prepareForManualRefresh()
            MusicAdaptiveMemory.cacheKey = ""
            scope.launch {
                withContext(Dispatchers.IO) {
                    try { personalCacheFile.delete() } catch (_: Exception) {}
                }
                MusicRefreshBus.trigger()
            }
        },
        modifier = modifier.fillMaxSize()
    ) {
    val heroTracks = remember(quickPicksTracks, effectiveHistoryTracks, trendingMusic) {
        when {
            quickPicksTracks.isNotEmpty() -> quickPicksTracks
            effectiveHistoryTracks.isNotEmpty() -> effectiveHistoryTracks.take(20)
            else -> trendingMusic.take(20)
        }
    }
    val hasQuickPicks = quickPicksTracks.isNotEmpty() || effectiveHistoryTracks.isNotEmpty()
    val restSections = remember(personalizedSections) { personalizedSections.take(2) }
    val extraPersonalized = remember(personalizedSections) { personalizedSections.drop(2).take(2) }
    val rediscoverTracks = remember(
        heroTracks,
        forgottenTracks,
        effectiveHistoryTracks,
        likedTracks,
        sessionRotationSeed,
        refreshSignal
    ) {
        val heroTopIds = heroTracks.take(8).map { it.id }.toSet()
        val rediscoverRng = java.util.Random(sessionRotationSeed * 29L + refreshSignal * 617L)
        (
            forgottenTracks.shuffled(rediscoverRng) +
                (effectiveHistoryTracks + likedTracks)
                    .distinctBy { it.id }
                    .filterNot { it.id in heroTopIds }
                    .shuffled(rediscoverRng)
            ).distinctBy { it.id }.take(12)
    }
    val guestHeroTracks = remember(effectiveHistoryTracks, recommendations) {
        if (effectiveHistoryTracks.isNotEmpty()) effectiveHistoryTracks else recommendations
    }
    val guestHeroSlice = remember(guestHeroTracks) { guestHeroTracks.take(12) }
    val trendingSlice = remember(trendingMusic) { trendingMusic.take(20) }

    Box(modifier = Modifier.fillMaxSize()) {
        com.example.tsuki.ui.components.HomeRadialBackdrop(modifier = Modifier.align(Alignment.TopCenter))
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 120.dp)
        ) {
            item(key = "music_header", contentType = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (weeklySongsCount > 0) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = androidx.compose.ui.res.pluralStringResource(R.plurals.music_weekly_songs_stat, weeklySongsCount, weeklySongsCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            headerWrappedReport?.let { targetReport ->
                                com.example.tsuki.ui.components.WrappedHeaderButton(
                                    showNewIndicator = true,
                                    onClick = {
                                        dismissedWrappedWeekStart = targetReport.periodStartMs
                                        openedWrappedReport = targetReport
                                        scope.launch(Dispatchers.IO) {
                                            homePrefs.markWrappedOpened(targetReport.periodStartMs)
                                        }
                                    }
                                )
                            }
                            Surface(
                                onClick = { musicSearchViewModel.onOpen() },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = stringResource(R.string.music_search_title),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            if (isLoggedIn && accountInfo != null) {
                                val tonalPair = com.example.tsuki.ui.components.rememberTonalAvatarColorPair(accountInfo?.name)
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f), CircleShape)
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                        .background(tonalPair.first)
                                        .clickable { showAccountDialog = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!accountInfo?.avatarUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = com.example.tsuki.ui.components.rememberAvatarImageModel(accountInfo?.avatarUrl),
                                            contentDescription = stringResource(R.string.home_account),
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Text(
                                            text = accountInfo?.name?.trim()?.take(1)?.uppercase() ?: "U",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = tonalPair.second
                                        )
                                    }
                                }
                            } else {
                                AssistChip(
                                    onClick = onLoginClick,
                                    label = { Text(stringResource(R.string.music_connect), style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.AccountCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    shape = CircleShape
                                )
                            }
                        }
                    }
                }
            }

        item(key = "offline_banner", contentType = "banner") {
            OfflineBanner(visible = !isOnline)
        }

        val hasAnyFeedContent = personalizedSections.isNotEmpty() ||
                userPlaylists.isNotEmpty() ||
                quickPicksTracks.isNotEmpty() ||
                effectiveHistoryTracks.isNotEmpty() ||
                communityPlaylists.isNotEmpty() ||
                trendingMusic.isNotEmpty()
        val showSkeleton = !hasAnyFeedContent && (isPersonalizedLoading || isLoading)

        if (showSkeleton) {
            item(key = "music_skeleton", contentType = "skeleton") { MusicHomeSkeleton() }
        }

        if (isLoggedIn && !showSkeleton) {

            if (isSessionExpired) {
                item(key = "session_expired", contentType = "banner") {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.music_session_expired), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
                            TextButton(onClick = onLoginClick) { Text(stringResource(R.string.music_connect)) }
                        }
                    }
                }
            }


            if (heroTracks.isNotEmpty()) {
                item(key = "quick_picks_hero_carousel", contentType = "quick_picks") {
                    val playbackPairFlow = remember(playerController) {
                        playerController?.uiState
                            ?.map { (it.currentTrack?.let { t -> t.videoId ?: t.id }) to it.isPlaying }
                            ?.distinctUntilChanged()
                    }
                    val playbackPair = playbackPairFlow?.collectAsStateWithLifecycle(initialValue = null to false)?.value
                    Column(modifier = Modifier.padding(bottom = 20.dp)) {
                        MusicSectionHeader(
                            label = stringResource(R.string.music_for_you),
                            title = stringResource(if (hasQuickPicks) R.string.music_quick_picks else R.string.music_trending_title),
                            count = heroTracks.size,
                            onClick = {
                                if (playerController != null && heroTracks.isNotEmpty()) {
                                    playerController.playQueue(heroTracks, 0, false)
                                    onExpandPlayer()
                                }
                            }
                        )
                        QuickPicksHeroSection(
                            tracks = heroTracks,
                            currentTrackId = playbackPair?.first,
                            isPlaying = playbackPair?.second == true,
                            onPlay = { track ->
                                if (playerController != null) {
                                    playerController.playWithRadio(track, false)
                                    onExpandPlayer()
                                } else onTrackClick(track)
                            },
                            onTogglePlayPause = {
                                playerController?.togglePlayPause()
                            }
                        )
                    }
                }
            }

            if (communityPlaylists.isNotEmpty()) {
                item(key = "community_playlists", contentType = "community_playlists") {
                    Column(modifier = Modifier.padding(bottom = 20.dp)) {
                        MusicSectionHeader(
                            label = stringResource(R.string.music_community_kicker),
                            title = stringResource(R.string.music_community_title),
                            count = communityPlaylists.size
                        )
                        CommunityPlaylistsCarousel(
                            entries = communityPlaylists,
                            onOpenPlaylist = { openPlaylist = it },
                            onPlayPlaylist = { entry ->
                                if (entry.previewTracks.isNotEmpty() && playerController != null) {
                                    playerController.playQueue(entry.previewTracks, 0, false, queueTitle = entry.playlist.title)
                                    onExpandPlayer()
                                } else {
                                    openPlaylist = entry.playlist
                                }
                            },
                            onPlayRadio = { entry ->
                                if (entry.previewTracks.isNotEmpty() && playerController != null) {
                                    playerController.playWithRadio(entry.previewTracks.first(), false)
                                    onExpandPlayer()
                                } else {
                                    openPlaylist = entry.playlist
                                }
                            },
                            onPlayTrack = { track, tracks ->
                                if (playerController != null) {
                                    val idx = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    playerController.playQueue(tracks, idx, false)
                                    onExpandPlayer()
                                } else onTrackClick(track)
                            }
                        )
                    }
                }
            }

            if (featuredArtists.isNotEmpty()) {
                item(key = "featured_artists", contentType = "artists_row") {
                    Column(modifier = Modifier.padding(bottom = 20.dp)) {
                        MusicSectionHeader(
                            label = stringResource(R.string.music_artists_kicker),
                            title = stringResource(R.string.music_artists_title),
                            count = featuredArtists.size
                        )
                        ArtistChannelsCarousel(
                            artists = featuredArtists,
                            onArtistClick = { selectedArtistId = it.browseId }
                        )
                    }
                }
            }

            if (likedTracks.isNotEmpty() || userPlaylists.isNotEmpty()) {
                item(key = "account_playlists", contentType = "account_playlists") {
                    val favTitle = stringResource(R.string.auto_favorites)
                    val displayPlaylists = remember(likedTracks, userPlaylists, syncLikedEnabled, isLoggedIn, favTitle) {
                        buildList {
                            if (likedTracks.isNotEmpty()) add(
                                TSukiPlaylist(
                                    id = "LM",
                                    title = favTitle,
                                    subtitle = if (syncLikedEnabled && isLoggedIn) context.getString(R.string.music_subtitle_source, context.getString(R.string.music_source_ytm), context.resources.getQuantityString(R.plurals.songs_count, likedTracks.size, likedTracks.size)) else context.getString(R.string.music_subtitle_source, context.getString(R.string.music_source_local_items), context.resources.getQuantityString(R.plurals.songs_count, likedTracks.size, likedTracks.size)),
                                    thumbnailUrl = likedTracks.firstOrNull()?.artworkUrl
                                )
                            )
                            addAll(userPlaylists)
                        }
                    }
                    Column(modifier = Modifier.padding(bottom = 20.dp)) {
                        AccountPlaylistsHeader(
                            avatarUrl = accountInfo?.avatarUrl,
                            accountName = accountInfo?.name,
                            onClick = { showAccountDialog = true }
                        )
                        LazyRow(
                            state = playlistsRowState,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(displayPlaylists, key = { pIdx, playlist -> "pl_${playlist.id}_$pIdx" }, contentType = { _, _ -> "playlist_card" }) { _, playlist ->
                                PlaylistCard(
                                    playlist = playlist,
                                    onClick = { openPlaylist = playlist }
                                )
                            }
                        }
                    }
                }
            }

            if (featuredAlbums.isNotEmpty()) {
                item(key = "featured_albums", contentType = "albums_row") {
                    Column(modifier = Modifier.padding(bottom = 20.dp)) {
                        MusicSectionHeader(
                            label = stringResource(R.string.music_albums_kicker),
                            title = stringResource(R.string.music_albums_title),
                            count = featuredAlbums.size
                        )
                        FeaturedAlbumsCarousel(
                            albums = featuredAlbums,
                            onAlbumClick = { selectedAlbum = it }
                        )
                    }
                }
            }

            itemsIndexed(restSections, key = { rIdx, section -> "pers_${section.title}_$rIdx" }, contentType = { _, _ -> "pers_section" }) { rIdx, section ->
                Column(modifier = Modifier.padding(bottom = 20.dp)) {
                    MusicSectionHeader(label = "YouTube Music", title = section.title, count = section.tracks.size, onClick = {
                        if (playerController != null) { playerController.playQueue(section.tracks, 0, false, queueTitle = section.title); onExpandPlayer() }
                    })
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(section.tracks, key = { tIdx, track -> "pers_${section.title}_${track.id}_${rIdx}_$tIdx" }, contentType = { _, _ -> "track_card" }) { _, track ->
                            TrackCard(track = track, onClick = {
                                if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
                            })
                        }
                    }
                }
            }

            if (rediscoverTracks.size >= 2) {
                item(key = "forgotten_or_rediscover", contentType = "tracks_row") {
                    val useForgottenLabels = forgottenTracks.isNotEmpty()
                    val shelfTitle = stringResource(
                        if (useForgottenLabels) R.string.music_forgotten_title else R.string.music_keep_listening_title
                    )
                    Column(modifier = Modifier.padding(bottom = 20.dp)) {
                        MusicSectionHeader(
                            label = stringResource(
                                if (useForgottenLabels) R.string.music_forgotten_kicker else R.string.music_keep_listening_kicker
                            ),
                            title = shelfTitle,
                            count = rediscoverTracks.size,
                            onClick = {
                                if (playerController != null) {
                                    playerController.playQueue(rediscoverTracks, 0, false, queueTitle = shelfTitle)
                                    onExpandPlayer()
                                }
                            }
                        )
                        CompactTrackShelf(
                            tracks = rediscoverTracks,
                            onTrackClick = { track ->
                                if (playerController != null) {
                                    playerController.playWithRadio(track, false)
                                    onExpandPlayer()
                                } else onTrackClick(track)
                            }
                        )
                    }
                }
            }

            itemsIndexed(extraPersonalized, key = { eIdx, section -> "pers_extra_${section.title}_$eIdx" }, contentType = { _, _ -> "pers_section" }) { eIdx, section ->
                Column(modifier = Modifier.padding(bottom = 20.dp)) {
                    MusicSectionHeader(label = "YouTube Music", title = section.title, count = section.tracks.size, onClick = {
                        if (playerController != null) { playerController.playQueue(section.tracks, 0, false, queueTitle = section.title); onExpandPlayer() }
                    })
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(section.tracks, key = { tIdx, track -> "pers_ex_${section.title}_${track.id}_${eIdx}_$tIdx" }, contentType = { _, _ -> "track_card" }) { _, track ->
                            TrackCard(track = track, onClick = {
                                if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
                            })
                        }
                    }
                }
            }

            if (adaptiveSections.isNotEmpty()) {
                itemsIndexed(adaptiveSections, key = { aIdx, section -> "adapt_${section.title}_$aIdx" }, contentType = { _, _ -> "adaptive_section" }) { aIdx, section ->
                    Column(modifier = Modifier.padding(bottom = 20.dp)) {
                        MusicSectionHeader(label = stringResource(R.string.music_for_you), title = section.title, count = section.tracks.size, onClick = {
                            if (playerController != null) { playerController.playQueue(section.tracks, 0, false, queueTitle = section.title); onExpandPlayer() }
                        })
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            itemsIndexed(section.tracks, key = { tIdx, track -> "adapt_${aIdx}_${track.id}_$tIdx" }, contentType = { _, _ -> "track_card" }) { _, track ->
                                TrackCard(
                                    track = track,
                                    onClick = {
                                        if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
                                    },
                                    onPlayRadio = {
                                        if (!isOnline) {
                                            android.widget.Toast.makeText(context, context.getString(R.string.common_no_connection), android.widget.Toast.LENGTH_SHORT).show()
                                        } else if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (similarSections.isNotEmpty()) {
                val section = similarSections.first()
                item(key = "similar_${section.title}", contentType = "tracks_row") {
                    Column(modifier = Modifier.padding(bottom = 20.dp)) {
                        MusicSectionHeader(label = stringResource(R.string.music_similar), title = section.title, count = section.tracks.size, onClick = {
                            if (playerController != null) { playerController.playQueue(section.tracks, 0, false, queueTitle = section.title); onExpandPlayer() }
                        })
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            itemsIndexed(section.tracks, key = { tIdx, track -> "sim_${section.title}_${track.id}_$tIdx" }, contentType = { _, _ -> "track_card" }) { _, track ->
                                TrackCard(
                                    track = track,
                                    onClick = {
                                        if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
                                    },
                                    onPlayRadio = {
                                        if (!isOnline) {
                                            android.widget.Toast.makeText(context, context.getString(R.string.common_no_connection), android.widget.Toast.LENGTH_SHORT).show()
                                        } else if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isLoggedIn) {
            if (guestHeroTracks.isNotEmpty()) {
                item(key = "guest_hero", contentType = "hero") {
                    val guestHeroTitle = if (effectiveHistoryTracks.isNotEmpty()) stringResource(R.string.music_recently_played) else stringResource(R.string.music_made_for_you)
                    Column(modifier = Modifier.padding(bottom = 20.dp)) {
                        MusicSectionHeader(label = stringResource(R.string.music_for_you), title = guestHeroTitle, count = guestHeroTracks.size, onClick = {
                            if (playerController != null) { playerController.playQueue(guestHeroTracks, 0, false); onExpandPlayer() }
                        })
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(guestHeroSlice, key = { i, track -> "ghero_${track.id}_$i" }, contentType = { _, _ -> "hero_card" }) { _, track ->
                                MusicHeroCard(track = track, onClick = {
                                    if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
                                })
                            }
                        }
                    }
                }
            }
            item(key = "cta_connect", contentType = "cta") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(36.dp)) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(Icons.Default.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.music_connect_mixes), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                            Text(stringResource(R.string.music_connect_mixes_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        AssistChip(onClick = onLoginClick, label = { Text(stringResource(R.string.music_connect)) }, leadingIcon = { Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }, shape = CircleShape)
                    }
                }
            }
            if (communityPlaylists.isNotEmpty()) {
                item(key = "guest_community_playlists", contentType = "community_playlists") {
                    Column(modifier = Modifier.padding(bottom = 20.dp, top = 12.dp)) {
                        MusicSectionHeader(
                            label = stringResource(R.string.music_community_kicker),
                            title = stringResource(R.string.music_community_title),
                            count = communityPlaylists.size
                        )
                        CommunityPlaylistsCarousel(
                            entries = communityPlaylists,
                            onOpenPlaylist = { openPlaylist = it },
                            onPlayPlaylist = { entry ->
                                if (entry.previewTracks.isNotEmpty() && playerController != null) {
                                    playerController.playQueue(entry.previewTracks, 0, false, queueTitle = entry.playlist.title)
                                    onExpandPlayer()
                                } else {
                                    openPlaylist = entry.playlist
                                }
                            },
                            onPlayRadio = { entry ->
                                if (entry.previewTracks.isNotEmpty() && playerController != null) {
                                    playerController.playWithRadio(entry.previewTracks.first(), false)
                                    onExpandPlayer()
                                } else {
                                    openPlaylist = entry.playlist
                                }
                            },
                            onPlayTrack = { track, tracks ->
                                if (playerController != null) {
                                    val idx = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    playerController.playQueue(tracks, idx, false)
                                    onExpandPlayer()
                                } else onTrackClick(track)
                            }
                        )
                    }
                }
            }
            if (featuredArtists.isNotEmpty()) {
                item(key = "guest_featured_artists", contentType = "artists_row") {
                    Column(modifier = Modifier.padding(bottom = 20.dp)) {
                        MusicSectionHeader(
                            label = stringResource(R.string.music_artists_kicker),
                            title = stringResource(R.string.music_artists_title),
                            count = featuredArtists.size
                        )
                        ArtistChannelsCarousel(
                            artists = featuredArtists,
                            onArtistClick = { selectedArtistId = it.browseId }
                        )
                    }
                }
            }
            if (featuredAlbums.isNotEmpty()) {
                item(key = "guest_featured_albums", contentType = "albums_row") {
                    Column(modifier = Modifier.padding(bottom = 20.dp)) {
                        MusicSectionHeader(
                            label = stringResource(R.string.music_albums_kicker),
                            title = stringResource(R.string.music_albums_title),
                            count = featuredAlbums.size
                        )
                        FeaturedAlbumsCarousel(
                            albums = featuredAlbums,
                            onAlbumClick = { selectedAlbum = it }
                        )
                    }
                }
            }
            if (adaptiveSections.isNotEmpty()) {
                itemsIndexed(adaptiveSections, key = { aIdx, section -> "guest_adapt_${section.title}_$aIdx" }, contentType = { _, _ -> "adaptive_section" }) { aIdx, section ->
                    Column(modifier = Modifier.padding(bottom = 20.dp)) {
                        MusicSectionHeader(label = stringResource(R.string.music_for_you), title = section.title, count = section.tracks.size, onClick = {
                            if (playerController != null) { playerController.playQueue(section.tracks, 0, false, queueTitle = section.title); onExpandPlayer() }
                        })
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            itemsIndexed(section.tracks, key = { tIdx, track -> "gadapt_${aIdx}_${track.id}_$tIdx" }, contentType = { _, _ -> "track_card" }) { _, track ->
                                TrackCard(
                                    track = track,
                                    onClick = {
                                        if (playerController != null) { playerController.playWithRadio(track, false); onExpandPlayer() } else onTrackClick(track)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (trendingMusic.isNotEmpty()) {
            item(key = "music_trending", contentType = "tracks_row") {
                Column(modifier = Modifier.padding(bottom = 20.dp)) {
                    MusicSectionHeader(label = stringResource(R.string.music_trending), title = stringResource(R.string.music_trending_title), count = trendingMusic.size, onClick = {
                        if (playerController != null) { playerController.playQueue(trendingMusic, 0, false); onExpandPlayer() }
                    })
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
        SnackbarHost(
            hostState = detailSnack,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 120.dp)
        )
    }
    }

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
