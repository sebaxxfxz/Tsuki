package com.example.tsuki.ui.viewmodels

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.R
import com.example.tsuki.auth.YouTubeAccount
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.data.local.AiContentFilter
import com.example.tsuki.data.local.AiFilterConfig
import com.example.tsuki.data.local.ArtistNameNormalizer
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.HomePreferences
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.data.local.TsukiQuickPicksProvider
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.data.local.WrappedPeriodReport
import com.example.tsuki.data.recommendation.MusicTasteEngine
import com.example.tsuki.data.recommendation.MusicTasteRepository
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import com.example.tsuki.network.AudioQualityPolicy
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.TSukiContentLocale
import com.example.tsuki.network.TSukiFeedSection
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.network.YouTubeAccountInfo
import com.example.tsuki.network.cleanCachedSubtitle
import com.example.tsuki.ui.components.CommunityPlaylistEntry
import com.example.tsuki.ui.screens.MusicAdaptiveMemory
import com.example.tsuki.ui.screens.MusicFeedReloadPolicy
import com.example.tsuki.ui.screens.MusicHomeMemory
import com.example.tsuki.ui.screens.MusicRefreshBus
import com.example.tsuki.ui.screens.TSukiPersonalizedCache
import com.example.tsuki.ui.screens.buildMusicAdaptiveSections
import com.example.tsuki.ui.screens.creditedArtistKeys
import com.example.tsuki.ui.screens.dedupeFeedSections
import com.example.tsuki.ui.screens.diversifyCommunityPlaylists
import com.example.tsuki.ui.screens.feedDayStamp
import com.example.tsuki.ui.screens.localEpochDay
import com.example.tsuki.ui.screens.normalizeFeedKey
import com.example.tsuki.ui.screens.rankCommunityPlaylists
import com.example.tsuki.util.ConnectivityObserver
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Random

enum class FeedShelfKind { FORGOTTEN, KEEP_LISTENING, SECTION, TRENDING }

@Immutable
data class FeedShelf(
    val key: String,
    val kind: FeedShelfKind,
    val title: String,
    val tracks: List<MediaTrack>,
    val asList: Boolean
)

private val MediaTrack.feedKey: String get() = videoId ?: id

@Immutable
data class MusicFeedUiState(
    val personalizedSections: List<TSukiFeedSection> = MusicHomeMemory.sections,
    val isPersonalizedLoading: Boolean = false,
    val isPullRefreshing: Boolean = false,
    val userPlaylists: List<TSukiPlaylist> = MusicHomeMemory.playlists,
    val personalizedContinuation: String? = MusicHomeMemory.continuation,
    val similarSections: List<TSukiFeedSection> = MusicHomeMemory.similarSections,
    val likedTracks: List<MediaTrack> = MusicHomeMemory.likedTracks,
    val isSessionExpired: Boolean = false,
    val localHistorySnapshot: List<MediaTrack> = MusicHomeMemory.localHistorySnapshot,
    val liveHistoryTracks: List<MediaTrack> = emptyList(),
    val cloudHistoryTracks: List<MediaTrack> = MusicHomeMemory.history,
    val quickPicksTracks: List<MediaTrack> = MusicHomeMemory.quickPicks,
    val adaptiveSections: List<TSukiFeedSection> = MusicAdaptiveMemory.sections,
    val homeCommunityPlaylists: List<TSukiPlaylist> = MusicHomeMemory.homeCommunityPlaylists,
    val communityPlaylists: List<CommunityPlaylistEntry> = MusicHomeMemory.communityPlaylists,
    val homeArtists: List<MusicArtistItem> = MusicHomeMemory.homeArtists,
    val homeAlbums: List<MusicAlbumItem> = MusicHomeMemory.homeAlbums,
    val featuredArtists: List<MusicArtistItem> = MusicHomeMemory.featuredArtists,
    val featuredAlbums: List<MusicAlbumItem> = MusicHomeMemory.featuredAlbums,
    val forgottenTracks: List<MediaTrack> = MusicHomeMemory.forgottenTracks,
    val primaryFeedReady: Boolean = false,
    val cacheHydrated: Boolean = false,
    val diskCacheValidForSaver: Boolean = false,
    val headerWeeklyReport: WrappedPeriodReport? = MusicHomeMemory.headerWeeklyReport,
    val sessionRotationSeed: Long = MusicHomeMemory.sessionSeed,
    val errorMessage: String? = null,
    val aiFilter: AiFilterConfig = AiFilterConfig.OFF
) {
    private fun List<MediaTrack>.withoutAi(): List<MediaTrack> = AiContentFilter.filter(this, aiFilter)

    val effectiveHistoryTracks: List<MediaTrack>
        get() = (localHistorySnapshot + cloudHistoryTracks).distinctBy { it.videoId ?: it.id }

    val hasQuickPicks: Boolean
        get() = quickPicksTracks.isNotEmpty() || effectiveHistoryTracks.isNotEmpty()

    fun hasAnyFeedContent(trendingMusic: List<MediaTrack>): Boolean =
        personalizedSections.isNotEmpty() ||
            userPlaylists.isNotEmpty() ||
            quickPicksTracks.isNotEmpty() ||
            effectiveHistoryTracks.isNotEmpty() ||
            communityPlaylists.isNotEmpty() ||
            trendingMusic.isNotEmpty()

    fun heroTracks(trendingMusic: List<MediaTrack>): List<MediaTrack> {
        val picks = quickPicksTracks.withoutAi()
        return when {
            picks.isNotEmpty() -> picks
            effectiveHistoryTracks.isNotEmpty() -> effectiveHistoryTracks.take(20)
            else -> trendingMusic.withoutAi().take(20)
        }
    }

    fun recentTracks(heroTracks: List<MediaTrack>): List<MediaTrack> =
        recentFrom(heroTracks, (liveHistoryTracks + effectiveHistoryTracks).distinctBy { it.feedKey })

    fun rediscoverTracks(heroTracks: List<MediaTrack>): List<MediaTrack> {
        val shownIds = (heroTracks.take(8) + recentFrom(heroTracks, effectiveHistoryTracks)).map { it.id }.toSet()
        val rng = Random(sessionRotationSeed * 29L)
        return (
            forgottenTracks.shuffled(rng) +
                (effectiveHistoryTracks + likedTracks)
                    .distinctBy { it.id }
                    .filterNot { it.id in shownIds }
                    .shuffled(rng)
            ).distinctBy { it.id }.take(12)
    }

    fun trackShelves(heroTracks: List<MediaTrack>, trendingMusic: List<MediaTrack>): List<FeedShelf> {
        val seen = (heroTracks + recentFrom(heroTracks, effectiveHistoryTracks)).mapTo(mutableSetOf()) { it.feedKey }
        val candidates = buildList {
            val forgottenKind = if (forgottenTracks.isNotEmpty()) FeedShelfKind.FORGOTTEN else FeedShelfKind.KEEP_LISTENING
            add(FeedShelf("forgotten", forgottenKind, "", rediscoverTracks(heroTracks), asList = true))
            adaptiveSections.forEachIndexed { i, s -> add(FeedShelf("adaptive_$i", FeedShelfKind.SECTION, s.title, s.tracks.withoutAi(), asList = i % 2 == 1)) }
            similarSections.firstOrNull()?.let { add(FeedShelf("similar", FeedShelfKind.SECTION, it.title, it.tracks.withoutAi(), asList = true)) }
            personalizedSections.take(4).forEachIndexed { i, s -> add(FeedShelf("personal_$i", FeedShelfKind.SECTION, s.title, s.tracks.withoutAi(), asList = i % 2 == 1)) }
            add(FeedShelf("trending", FeedShelfKind.TRENDING, "", trendingMusic.withoutAi().take(20), asList = false))
        }
        return candidates.mapNotNull { shelf ->
            val fresh = shelf.tracks.filter { it.feedKey !in seen }.distinctBy { it.feedKey }
            if (fresh.size < 3) return@mapNotNull null
            fresh.mapTo(seen) { it.feedKey }
            shelf.copy(tracks = fresh)
        }
    }

    private fun recentFrom(heroTracks: List<MediaTrack>, history: List<MediaTrack>): List<MediaTrack> {
        if (quickPicksTracks.isEmpty()) return emptyList()
        val heroTopIds = heroTracks.take(8).map { it.feedKey }.toSet()
        return history.filterNot { it.feedKey in heroTopIds }.take(4)
    }
}

class MusicFeedViewModel(
    application: Application,
    private val authManager: YouTubeAuthManager,
    val innerTubeClient: TSukiInnerTubeClient,
    private val historyManager: WatchHistoryManager,
    private val localPlaylistManager: LocalPlaylistManager,
    private val favManager: FavoritesManager,
    private val tasteRepository: MusicTasteRepository,
    private val playerPrefs: PlayerPreferences,
    private val homePrefs: HomePreferences,
    private val connectivity: ConnectivityObserver
) : AndroidViewModel(application) {

    private val personalCacheFile = File(application.cacheDir, "tsuki_music_personalized.json")
    private val cacheMutex = Mutex()
    private val personalCacheJson = Json { ignoreUnknownKeys = true }

    val accounts: StateFlow<List<YouTubeAccount>> = authManager.accounts
    val activeAccount: StateFlow<YouTubeAccount?> = authManager.activeAccount
    val isLoggedIn: StateFlow<Boolean> = authManager.isLoggedIn.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val accountInfo: StateFlow<YouTubeAccountInfo?> = authManager.accountInfo.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val cookie: StateFlow<String?> = authManager.cookie.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val visitorData: StateFlow<String?> = authManager.visitorData.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val dataSyncId: StateFlow<String?> = authManager.dataSyncId.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val isOnline: StateFlow<Boolean> = connectivity.networkStatus.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), connectivity.isCurrentlyOnline())
    val syncLikedEnabled: StateFlow<Boolean> = playerPrefs.syncLikedEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val syncPlaylistsEnabled: StateFlow<Boolean> = playerPrefs.syncPlaylistsEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val syncHistoryEnabled: StateFlow<Boolean> = playerPrefs.syncHistoryEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val refreshSignal: StateFlow<Int> = MusicRefreshBus.refreshFlow

    private val _uiState = MutableStateFlow(initialState())
    val uiState: StateFlow<MusicFeedUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            historyManager.recentTracksFlow(limit = 20, audioOnly = true)
                .distinctUntilChanged()
                .catch { }
                .collect { tracks -> _uiState.update { it.copy(liveHistoryTracks = tracks) } }
        }
        viewModelScope.launch {
            homePrefs.aiFilterConfig.distinctUntilChanged()
                .collect { config -> _uiState.update { it.copy(aiFilter = config) } }
        }
    }

    fun refreshIfNewDay(currentAccountId: String, dataSaverActive: Boolean) {
        val loaded = MusicHomeMemory.quickPicksStamp
        if (loaded.isEmpty() || dataSaverActive || !connectivity.isCurrentlyOnline()) return
        if (MusicHomeMemory.quickPicksLoadedAccountId != currentAccountId || loaded == feedDayStamp(currentAccountId)) return
        rotateSeed(localEpochDay(System.currentTimeMillis()))
        MusicRefreshBus.trigger()
    }

    private fun rotateSeed(seed: Long) {
        MusicHomeMemory.sessionSeed = seed
        _uiState.update { it.copy(sessionRotationSeed = seed) }
    }

    private fun initialState(): MusicFeedUiState {
        val accountId = authManager.activeAccount.value?.id.orEmpty()
        val signal = MusicRefreshBus.refreshFlow.value
        val ready = !MusicFeedReloadPolicy.shouldReloadPrimary(
            sessionLoadedAccountId = MusicHomeMemory.sessionLoadedAccountId,
            currentAccountId = accountId,
            lastHandledRefreshSignal = MusicHomeMemory.lastHandledRefreshSignal,
            refreshSignal = signal
        )
        return MusicFeedUiState(
            primaryFeedReady = ready,
            cacheHydrated = MusicHomeMemory.sessionLoadedAccountId == accountId
        )
    }

    fun pendingWrappedWeekFlow(periodStartMs: Long?): Flow<Boolean> =
        if (periodStartMs != null) homePrefs.pendingWrappedWeek(periodStartMs) else flowOf(false)

    fun markWrappedOpened(periodStartMs: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            homePrefs.markWrappedOpened(periodStartMs)
        }
    }

    fun syncAccountInfoIfNeeded(currentAccountId: String, cookieVal: String?, visitorDataVal: String?) {
        if (cookieVal.isNullOrBlank() || currentAccountId.isBlank()) return
        val fetchKey = "$currentAccountId:${cookieVal.hashCode()}"
        if (MusicHomeMemory.accountInfoFetchedKey == fetchKey) return
        viewModelScope.launch {
            val fresh = withContext(Dispatchers.IO) {
                innerTubeClient.fetchAccountInfo(cookieVal, visitorDataVal)
            }
            if (fresh != null) {
                MusicHomeMemory.accountInfoFetchedKey = fetchKey
                authManager.updateActiveAccountInfo(fresh)
            }
        }
    }

    fun hydrateDiskCache(currentAccountId: String, dataSaverActive: Boolean) {
        if (MusicHomeMemory.sessionLoadedAccountId == currentAccountId) {
            _uiState.update { it.copy(cacheHydrated = true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(diskCacheValidForSaver = false) }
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
                _uiState.update { cur ->
                    val cleanedPlaylists = if (cur.userPlaylists.isEmpty() && cached.playlists.isNotEmpty()) {
                        cached.playlists.map { it.copy(subtitle = cleanCachedSubtitle(it.subtitle)) }
                    } else cur.userPlaylists
                    val cloudHist = if (cur.cloudHistoryTracks.isEmpty() && cached.history.isNotEmpty()) {
                        MusicHomeMemory.history = cached.history
                        cached.history
                    } else cur.cloudHistoryTracks
                    val liked = if (cur.likedTracks.isEmpty() && cached.likedTracks.isNotEmpty()) {
                        MusicHomeMemory.likedTracks = cached.likedTracks
                        cached.likedTracks
                    } else cur.likedTracks
                    val picks = if (cur.quickPicksTracks.isEmpty() && cached.quickPicks.isNotEmpty()) {
                        MusicHomeMemory.quickPicks = cached.quickPicks
                        cached.quickPicks
                    } else cur.quickPicksTracks
                    val community = if (cur.communityPlaylists.isEmpty() && cached.communityPlaylists.isNotEmpty()) {
                        val cleaned = cached.communityPlaylists.map { entry ->
                            entry.copy(playlist = entry.playlist.copy(subtitle = cleanCachedSubtitle(entry.playlist.subtitle)))
                        }
                        MusicHomeMemory.communityPlaylists = cleaned
                        cleaned
                    } else cur.communityPlaylists
                    val artists = if (cur.featuredArtists.isEmpty() && cached.featuredArtists.isNotEmpty()) {
                        MusicHomeMemory.featuredArtists = cached.featuredArtists
                        cached.featuredArtists
                    } else cur.featuredArtists
                    val albums = if (cur.featuredAlbums.isEmpty() && cached.featuredAlbums.isNotEmpty()) {
                        MusicHomeMemory.featuredAlbums = cached.featuredAlbums
                        cached.featuredAlbums
                    } else cur.featuredAlbums
                    if (MusicHomeMemory.sectionsStamp.isEmpty()) MusicHomeMemory.sectionsStamp = cached.sectionsStamp
                    if (MusicHomeMemory.quickPicksStamp.isEmpty()) MusicHomeMemory.quickPicksStamp = cached.quickPicksStamp
                    if (MusicHomeMemory.similarStamp.isEmpty()) MusicHomeMemory.similarStamp = cached.similarStamp
                    if (MusicHomeMemory.discoveryStamp.isEmpty()) MusicHomeMemory.discoveryStamp = cached.discoveryStamp
                    cur.copy(
                        personalizedSections = if (cur.personalizedSections.isEmpty() && cached.sections.isNotEmpty()) cached.sections else cur.personalizedSections,
                        userPlaylists = cleanedPlaylists,
                        cloudHistoryTracks = cloudHist,
                        personalizedContinuation = cur.personalizedContinuation ?: cached.continuation,
                        similarSections = if (cur.similarSections.isEmpty() && cached.similarSections.isNotEmpty()) cached.similarSections else cur.similarSections,
                        likedTracks = liked,
                        quickPicksTracks = picks,
                        communityPlaylists = community,
                        featuredArtists = artists,
                        featuredAlbums = albums,
                        diskCacheValidForSaver = cached.sections.isNotEmpty() && cached.version >= 6 && cached.accountId == currentAccountId,
                        isPersonalizedLoading = false,
                        cacheHydrated = true
                    )
                }
            } else {
                _uiState.update { it.copy(cacheHydrated = true) }
            }
        }
    }

    fun loadQuickPicks(currentAccountId: String, refreshSignalVal: Int, dataSaverActive: Boolean, visitorDataVal: String?) {
        val state = _uiState.value
        if (!state.primaryFeedReady) return
        if (!MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = MusicHomeMemory.quickPicksLoadedAccountId,
                currentAccountId = currentAccountId,
                loadedSignal = MusicHomeMemory.quickPicksLoadedSignal,
                refreshSignal = refreshSignalVal
            )
        ) {
            if (state.quickPicksTracks.isEmpty() && MusicHomeMemory.quickPicks.isNotEmpty()) {
                _uiState.update { it.copy(quickPicksTracks = MusicHomeMemory.quickPicks) }
            }
            return
        }
        val stamp = feedDayStamp(currentAccountId)
        if (state.quickPicksTracks.isNotEmpty() && MusicHomeMemory.quickPicksStamp == stamp) {
            MusicHomeMemory.quickPicks = state.quickPicksTracks
            MusicHomeMemory.quickPicksLoadedAccountId = currentAccountId
            MusicHomeMemory.quickPicksLoadedSignal = refreshSignalVal
            return
        }
        viewModelScope.launch {
            val cur = _uiState.value
            val provider = TsukiQuickPicksProvider(getApplication(), if (dataSaverActive) null else innerTubeClient)
            val likedIds = cur.likedTracks.mapNotNull { it.videoId ?: it.id }.toSet()
            val dynamicSeed = TsukiQuickPicksProvider.currentDailySeed() * 31L + cur.sessionRotationSeed * 17L + refreshSignalVal * 997L
            val extraCandidates = cur.personalizedSections.flatMap { it.tracks }.take(30) +
                cur.cloudHistoryTracks.take(20) +
                cur.likedTracks.take(20)
            val picks = provider.getQuickPicks(
                likedTrackIds = likedIds,
                visitorData = visitorDataVal,
                targetCount = 20,
                seed = dynamicSeed,
                extraCandidates = extraCandidates
            )
            if (picks.isNotEmpty() || cur.quickPicksTracks.isEmpty()) {
                _uiState.update { it.copy(quickPicksTracks = picks) }
                MusicHomeMemory.quickPicks = picks
            }
            MusicHomeMemory.quickPicksLoadedAccountId = currentAccountId
            MusicHomeMemory.quickPicksLoadedSignal = refreshSignalVal
            if (picks.isNotEmpty() && !dataSaverActive) {
                MusicHomeMemory.quickPicksStamp = stamp
                persistHomeCache(currentAccountId)
            }
        }
    }

    fun loadWeeklyWrapped(currentAccountId: String, refreshSignalVal: Int, showWrappedOverlay: Boolean) {
        if (showWrappedOverlay) return
        val state = _uiState.value
        if (!MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = MusicHomeMemory.weeklyLoadedAccountId,
                currentAccountId = currentAccountId,
                loadedSignal = MusicHomeMemory.weeklyLoadedSignal,
                refreshSignal = refreshSignalVal
            )
        ) {
            _uiState.update { cur ->
                cur.copy(
                    headerWeeklyReport = cur.headerWeeklyReport ?: MusicHomeMemory.headerWeeklyReport
                )
            }
            return
        }
        viewModelScope.launch {
            val closedWeek = withContext(Dispatchers.IO) { historyManager.getWeeklyWrappedReport(inProgress = false) }
            _uiState.update { it.copy(headerWeeklyReport = closedWeek) }
            MusicHomeMemory.headerWeeklyReport = closedWeek
            MusicHomeMemory.weeklyLoadedAccountId = currentAccountId
            MusicHomeMemory.weeklyLoadedSignal = refreshSignalVal
        }
    }

    fun loadForgottenFavorites(currentAccountId: String, refreshSignalVal: Int) {
        if (!MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = MusicHomeMemory.forgottenLoadedAccountId,
                currentAccountId = currentAccountId,
                loadedSignal = MusicHomeMemory.forgottenLoadedSignal,
                refreshSignal = refreshSignalVal
            )
        ) {
            if (_uiState.value.forgottenTracks.isEmpty() && MusicHomeMemory.forgottenTracks.isNotEmpty()) {
                _uiState.update { it.copy(forgottenTracks = MusicHomeMemory.forgottenTracks) }
            }
            return
        }
        viewModelScope.launch {
            val loadedForgotten = withContext(Dispatchers.IO) {
                runCatching { historyManager.getForgottenFavorites(limit = 12) }.getOrDefault(emptyList())
            }
            _uiState.update { it.copy(forgottenTracks = loadedForgotten) }
            MusicHomeMemory.forgottenTracks = loadedForgotten
            MusicHomeMemory.forgottenLoadedAccountId = currentAccountId
            MusicHomeMemory.forgottenLoadedSignal = refreshSignalVal
        }
    }

    fun loadDiscovery(
        isOnlineVal: Boolean,
        dataSaverActive: Boolean,
        currentAccountId: String,
        refreshSignalVal: Int,
        trendingMusic: List<MediaTrack>,
        cookieVal: String?,
        visitorDataVal: String?,
        dataSyncIdVal: String?
    ) {
        val cur = _uiState.value
        if (dataSaverActive || !isOnlineVal || !cur.primaryFeedReady) return
        if (!MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = MusicHomeMemory.discoveryLoadedAccountId,
                currentAccountId = currentAccountId,
                loadedSignal = MusicHomeMemory.discoveryLoadedSignal,
                refreshSignal = refreshSignalVal
            )
        ) return

        val stamp = feedDayStamp(currentAccountId)
        val discoveryStale = MusicHomeMemory.discoveryStamp != stamp
        val needCommunity = discoveryStale || cur.communityPlaylists.isEmpty()
        val needArtists = discoveryStale || cur.featuredArtists.isEmpty()
        val needAlbums = discoveryStale || cur.featuredAlbums.isEmpty()
        if (!needCommunity && !needArtists && !needAlbums) {
            MusicHomeMemory.discoveryLoadedAccountId = currentAccountId
            MusicHomeMemory.discoveryLoadedSignal = refreshSignalVal
            return
        }

        viewModelScope.launch {
            val rotationRng = Random(cur.sessionRotationSeed * 31L + refreshSignalVal * 997L)
            val (seedArtists, knownArtists) = withContext(Dispatchers.IO) {
                val nowMs = System.currentTimeMillis()
                val tasteArtists = runCatching {
                    MusicTasteEngine.artistCandidates(tasteRepository.snapshot(), nowMs).map { it.artist.trim() }.filter { it.isNotBlank() }
                }.getOrDefault(emptyList())
                val fromRecent = (cur.localHistorySnapshot.take(15) + cur.cloudHistoryTracks.take(15))
                    .mapNotNull { t -> ArtistNameNormalizer.extractPrimaryArtist(t.artist, t.album).trim().takeIf { it.isNotBlank() } }
                val fromHistory = historyManager.getTopArtists(limit = 12, fromTimestamp = nowMs - 30L * 24L * 3600L * 1000L)
                    .map { it.title.trim() }.filter { it.isNotBlank() }
                val fromAccount = (cur.likedTracks + cur.personalizedSections.flatMap { it.tracks })
                    .mapNotNull { t -> ArtistNameNormalizer.extractPrimaryArtist(t.artist, t.album).trim().takeIf { it.isNotBlank() } }
                val fromTrending = trendingMusic.mapNotNull { t ->
                    ArtistNameNormalizer.extractPrimaryArtist(t.artist, t.album).trim().takeIf { it.isNotBlank() }
                }
                val seen = mutableSetOf<String>()
                val userPool = (tasteArtists + fromHistory + fromAccount + fromRecent).filter { name ->
                    val key = normalizeFeedKey(name)
                    key.isNotBlank() && seen.add(key)
                }
                val fullPool = if (userPool.size >= 5) userPool else {
                    (userPool + fromTrending).filter { name ->
                        val key = normalizeFeedKey(name)
                        key.isNotBlank() && (userPool.any { normalizeFeedKey(it) == key } || seen.add(key))
                    }.distinctBy { normalizeFeedKey(it) }
                }
                val fromLiked = cur.likedTracks.map { ArtistNameNormalizer.extractPrimaryArtist(it.artist, it.album) }
                val known = (tasteArtists + fromHistory + fromLiked).flatMap { creditedArtistKeys(it) }.toSet()
                (fullPool.take(2) + fullPool.drop(2).shuffled(rotationRng)).take(6) to known
            }

            coroutineScope {
                if (needCommunity) launch {
                    val userPlaylistIds = _uiState.value.userPlaylists.map { it.id }.toSet()
                    val fromHome = _uiState.value.homeCommunityPlaylists.filter { it.id.isNotBlank() && it.id !in userPlaylistIds }.distinctBy { it.id }.shuffled(rotationRng)
                    val seedBuckets = if (seedArtists.isNotEmpty()) {
                        withContext(Dispatchers.IO) {
                            coroutineScope {
                                val jobs: List<Deferred<Pair<String, List<TSukiPlaylist>>>> = seedArtists.take(5).mapIndexed { idx, seed ->
                                    async {
                                        val partner = seedArtists[(idx + 1) % seedArtists.size]
                                        val query = if (idx % 2 == 0 && partner != seed) "$seed $partner" else "$seed mix"
                                        val list = runCatching {
                                            innerTubeClient.searchCommunityPlaylists(query, visitorDataVal, cookieVal)
                                        }.getOrDefault(emptyList()).shuffled(rotationRng)
                                        seed to list
                                    }
                                }
                                jobs.awaitAll()
                            }
                        }
                    } else emptyList()
                    val foundPlaylists = withContext(Dispatchers.Default) {
                        diversifyCommunityPlaylists(fromHome, seedBuckets, userPlaylistIds, 21)
                    }
                    if (foundPlaylists.isNotEmpty()) {
                        if (_uiState.value.communityPlaylists.isEmpty()) {
                            _uiState.update { it.copy(communityPlaylists = foundPlaylists.map { pl -> CommunityPlaylistEntry(playlist = pl) }) }
                        }
                        val ck = cookieVal.orEmpty()
                        val enrichable = foundPlaylists.filterNot { it.id.startsWith("RDCLAK") || it.id.startsWith("RDTMAK") }
                        if (AudioQualityPolicy.isActive()) {
                            val lite = foundPlaylists.map { CommunityPlaylistEntry(playlist = it, previewTracks = emptyList()) }
                            _uiState.update { it.copy(communityPlaylists = lite) }
                            MusicHomeMemory.communityPlaylists = lite
                        } else {
                            val enriched = enrichable.chunked(7).flatMap { enrichPlaylistsBatch(it, ck, visitorDataVal, dataSyncIdVal) }
                            val ranked = withContext(Dispatchers.Default) {
                                rankCommunityPlaylists(enriched, knownArtists, { ArtistNameNormalizer.extractPrimaryArtist(it.artist, it.album) })
                            }
                            if (ranked.isNotEmpty()) {
                                _uiState.update { it.copy(communityPlaylists = ranked) }
                                MusicHomeMemory.communityPlaylists = ranked
                            }
                        }
                    }
                }

                if (needArtists) launch {
                    val searchedArtists = if (seedArtists.isNotEmpty()) {
                        withContext(Dispatchers.IO) {
                            coroutineScope {
                                val jobs: List<Deferred<List<MusicArtistItem>>> = seedArtists.take(5).map { seed ->
                                    async { runCatching { innerTubeClient.searchArtists(seed, visitorDataVal, cookieVal).take(3) }.getOrDefault(emptyList()) }
                                }
                                jobs.awaitAll().flatten()
                            }
                        }
                    } else emptyList()
                    val seenIds = mutableSetOf<String>()
                    val seenNames = mutableSetOf<String>()
                    val combined = (searchedArtists.shuffled(rotationRng) + _uiState.value.homeArtists.shuffled(rotationRng)).filter { a ->
                        a.browseId.isNotBlank() && a.name.isNotBlank() && seenIds.add(a.browseId) && seenNames.add(normalizeFeedKey(a.name))
                    }.take(12)
                    if (combined.isNotEmpty()) {
                        _uiState.update { it.copy(featuredArtists = combined) }
                        MusicHomeMemory.featuredArtists = combined
                    }
                }

                if (needAlbums) launch {
                    val albumBuckets = if (seedArtists.isNotEmpty()) {
                        withContext(Dispatchers.IO) {
                            coroutineScope {
                                val jobs: List<Deferred<List<MusicAlbumItem>>> = seedArtists.take(5).map { seed ->
                                    async { runCatching { innerTubeClient.searchAlbums(seed, visitorDataVal, cookieVal).take(6).shuffled(rotationRng) }.getOrDefault(emptyList()) }
                                }
                                jobs.awaitAll()
                            }
                        }
                    } else emptyList()
                    val seenIds = mutableSetOf<String>()
                    val merged = mutableListOf<MusicAlbumItem>()
                    for (round in 0 until 2) {
                        if (merged.size >= 12) break
                        for (bucket in albumBuckets) {
                            if (merged.size >= 12) break
                            val pick = bucket.getOrNull(round) ?: continue
                            if (pick.browseId.isNotBlank() && pick.title.isNotBlank() && seenIds.add(pick.browseId)) merged.add(pick)
                        }
                    }
                    for (album in _uiState.value.homeAlbums.shuffled(rotationRng)) {
                        if (merged.size >= 12) break
                        if (album.browseId.isNotBlank() && album.title.isNotBlank() && seenIds.add(album.browseId)) merged.add(album)
                    }
                    if (merged.isNotEmpty()) {
                        _uiState.update { it.copy(featuredAlbums = merged) }
                        MusicHomeMemory.featuredAlbums = merged
                    }
                }
            }

            if (_uiState.value.communityPlaylists.any { it.previewTracks.isNotEmpty() }) MusicHomeMemory.discoveryStamp = stamp
            MusicHomeMemory.discoveryLoadedAccountId = currentAccountId
            MusicHomeMemory.discoveryLoadedSignal = refreshSignalVal
            persistHomeCache(currentAccountId)
        }
    }

    private suspend fun enrichPlaylistsBatch(
        batch: List<TSukiPlaylist>,
        ck: String,
        visitorDataVal: String?,
        dataSyncIdVal: String?
    ): List<CommunityPlaylistEntry> {
        if (batch.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            coroutineScope {
                val jobs: List<Deferred<CommunityPlaylistEntry>> = batch.map { pl ->
                    async {
                        val tracks = runCatching {
                            innerTubeClient.fetchPlaylistTracks(pl.id, ck, visitorDataVal, dataSyncIdVal, maxTracks = 20).take(20)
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
    }

    fun loadAdaptiveSections(
        isOnlineVal: Boolean,
        dataSaverActive: Boolean,
        currentAccountId: String,
        refreshSignalVal: Int,
        cookieVal: String?,
        visitorDataVal: String?
    ) {
        if (dataSaverActive || !isOnlineVal || !_uiState.value.primaryFeedReady) return
        if (!MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = MusicHomeMemory.adaptiveLoadedAccountId,
                currentAccountId = currentAccountId,
                loadedSignal = MusicHomeMemory.adaptiveLoadedSignal,
                refreshSignal = refreshSignalVal
            )
        ) {
            if (_uiState.value.adaptiveSections.isEmpty() && MusicAdaptiveMemory.sections.isNotEmpty()) {
                _uiState.update { it.copy(adaptiveSections = MusicAdaptiveMemory.sections) }
            }
            return
        }
        viewModelScope.launch {
            val similarSeedIds = MusicHomeMemory.similarSections.flatMap { it.tracks }.map { it.id }.toSet()
            val built = withContext(Dispatchers.IO) {
                runCatching {
                    buildMusicAdaptiveSections(getApplication(), visitorDataVal, cookieVal.orEmpty(), similarSeedIds)
                }.getOrDefault(emptyList())
            }
            if (built.isNotEmpty()) _uiState.update { it.copy(adaptiveSections = built) }
            MusicHomeMemory.adaptiveLoadedAccountId = currentAccountId
            MusicHomeMemory.adaptiveLoadedSignal = refreshSignalVal
        }
    }

    fun loadSimilarBlocks(
        isOnlineVal: Boolean,
        dataSaverActive: Boolean,
        currentAccountId: String,
        refreshSignalVal: Int,
        visitorDataVal: String?
    ) {
        val cur = _uiState.value
        if (dataSaverActive || !isOnlineVal || !cur.primaryFeedReady) return
        if (!MusicFeedReloadPolicy.shouldReloadSecondary(
                loadedAccountId = MusicHomeMemory.similarLoadedAccountId,
                currentAccountId = currentAccountId,
                loadedSignal = MusicHomeMemory.similarLoadedSignal,
                refreshSignal = refreshSignalVal
            )
        ) return
        val stamp = feedDayStamp(currentAccountId)
        if (cur.similarSections.isNotEmpty() && MusicHomeMemory.similarStamp == stamp) {
            MusicHomeMemory.similarLoadedAccountId = currentAccountId
            MusicHomeMemory.similarLoadedSignal = refreshSignalVal
            return
        }
        viewModelScope.launch {
            val rng = Random(cur.sessionRotationSeed * 19L + refreshSignalVal * 313L)
            val seeds = withContext(Dispatchers.IO) {
                val nowMs = System.currentTimeMillis()
                val tasteTracks = runCatching {
                    MusicTasteEngine.trackCandidates(tasteRepository.snapshot(), nowMs).map { c ->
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
                val sustained = runCatching { historyManager.getSustainedAudioTracks(limit = 12) }.getOrDefault(emptyList())
                (tasteTracks + sustained + cur.likedTracks.take(15) + cur.cloudHistoryTracks.take(10))
                    .filter { !it.isVideoItem }
                    .distinctBy { it.videoId ?: it.id }
                    .shuffled(rng)
                    .take(3)
            }
            if (seeds.isNotEmpty()) {
                val mapped = withContext(Dispatchers.IO) {
                    runCatching {
                        innerTubeClient.fetchSimilarBlocks(seeds, visitorDataVal, 1, 8).take(1).map { (title, tracks) -> TSukiFeedSection(title, tracks) }
                    }.getOrDefault(emptyList())
                }
                if (mapped.isNotEmpty()) {
                    _uiState.update { it.copy(similarSections = mapped) }
                    MusicHomeMemory.similarStamp = stamp
                    val updated = _uiState.value
                    MusicHomeMemory.storeAdvanced(updated.personalizedSections, updated.userPlaylists, updated.cloudHistoryTracks, updated.personalizedContinuation, mapped)
                    persistHomeCache(currentAccountId)
                }
            }
            MusicHomeMemory.similarLoadedAccountId = currentAccountId
            MusicHomeMemory.similarLoadedSignal = refreshSignalVal
        }
    }

    fun loadPrimaryFeed(
        isLoggedInVal: Boolean,
        cookieVal: String?,
        visitorDataVal: String?,
        dataSyncIdVal: String?,
        refreshSignalVal: Int,
        dataSaverActive: Boolean,
        currentAccountId: String,
        isOnlineVal: Boolean,
        syncLiked: Boolean,
        syncPlaylists: Boolean,
        syncHistory: Boolean
    ) {
        val cur = _uiState.value
        if (!cur.cacheHydrated) return
        val needsReload = MusicFeedReloadPolicy.shouldReloadPrimary(
            sessionLoadedAccountId = MusicHomeMemory.sessionLoadedAccountId,
            currentAccountId = currentAccountId,
            lastHandledRefreshSignal = MusicHomeMemory.lastHandledRefreshSignal,
            refreshSignal = refreshSignalVal
        )
        if (!needsReload) {
            _uiState.update {
                it.copy(
                    personalizedSections = MusicHomeMemory.sections,
                    userPlaylists = MusicHomeMemory.playlists,
                    personalizedContinuation = MusicHomeMemory.continuation,
                    similarSections = MusicHomeMemory.similarSections,
                    likedTracks = MusicHomeMemory.likedTracks.ifEmpty { it.likedTracks },
                    quickPicksTracks = MusicHomeMemory.quickPicks.ifEmpty { it.quickPicksTracks },
                    isPersonalizedLoading = false,
                    primaryFeedReady = true,
                    isPullRefreshing = false
                )
            }
            return
        }

        viewModelScope.launch {
            val app = getApplication<Application>()
            val snapshotHistory = withContext(Dispatchers.IO) {
                runCatching { historyManager.getRecentTracks(20).filter { !it.isVideoItem } }.getOrDefault(emptyList())
            }
            MusicHomeMemory.localHistorySnapshot = snapshotHistory
            _uiState.update { it.copy(localHistorySnapshot = snapshotHistory) }

            if (isLoggedInVal && !cookieVal.isNullOrBlank()) {
                val snap = _uiState.value
                if (dataSaverActive && snap.diskCacheValidForSaver && snap.personalizedSections.isNotEmpty() && !snap.isPullRefreshing && refreshSignalVal == 0) {
                    MusicHomeMemory.accountId = currentAccountId
                    MusicHomeMemory.sessionLoadedAccountId = currentAccountId
                    MusicHomeMemory.lastHandledRefreshSignal = refreshSignalVal
                    MusicHomeMemory.storeAdvanced(snap.personalizedSections, snap.userPlaylists, snap.cloudHistoryTracks, snap.personalizedContinuation, snap.similarSections)
                    _uiState.update { it.copy(isPersonalizedLoading = false, primaryFeedReady = true, isPullRefreshing = false) }
                    return@launch
                }
                if (snap.personalizedSections.isEmpty() && snap.quickPicksTracks.isEmpty()) {
                    _uiState.update { it.copy(isPersonalizedLoading = true) }
                }
                val loadedSignature = (snap.personalizedSections.flatMap { it.tracks } + snap.similarSections.flatMap { it.tracks }).joinToString(",") { it.id }
                val stamp = feedDayStamp(currentAccountId)
                val keepSections = snap.personalizedSections.isNotEmpty() && MusicHomeMemory.sectionsStamp == stamp
                var fetchSucceeded = false
                try {
                    if (dataSaverActive) {
                        val localPlaylists = loadLocalPlaylistsAsTSuki(app, R.string.music_source_local)
                        if (_uiState.value.userPlaylists.isEmpty() && localPlaylists.isNotEmpty()) {
                            _uiState.update { it.copy(userPlaylists = localPlaylists) }
                        }
                        if (_uiState.value.likedTracks.isEmpty()) {
                            val localFavs = withContext(Dispatchers.IO) { runCatching { favManager.getFavoriteTracks() }.getOrDefault(emptyList()) }
                            if (localFavs.isNotEmpty()) _uiState.update { it.copy(likedTracks = localFavs) }
                        }
                        val feed = withContext(Dispatchers.IO) { innerTubeClient.fetchMusicPersonalizedFeed(cookieVal, visitorDataVal, dataSyncIdVal, null) }
                        applyFeedDiscoveryMetadata(feed.communityPlaylists, feed.artists, feed.albums)
                        if (feed.sections.isNotEmpty()) {
                            if (!keepSections) {
                                val deduped = withContext(Dispatchers.Default) { dedupeFeedSections(feed.sections) }
                                _uiState.update { it.copy(personalizedSections = deduped, personalizedContinuation = feed.continuation) }
                                MusicHomeMemory.sectionsStamp = stamp
                            }
                            _uiState.update { it.copy(diskCacheValidForSaver = true) }
                            fetchSucceeded = true
                        }
                        _uiState.update { it.copy(isSessionExpired = false) }
                    } else {
                        coroutineScope {
                            val feedDeferred = async(Dispatchers.IO) { innerTubeClient.fetchMusicPersonalizedFeed(cookieVal, visitorDataVal, dataSyncIdVal, null) }
                            val playlistsJob = launch(Dispatchers.IO) {
                                val local = loadLocalPlaylistsAsTSuki(app, R.string.music_source_local)
                                if (local.isNotEmpty() && _uiState.value.userPlaylists.isEmpty()) {
                                    _uiState.update { it.copy(userPlaylists = local) }
                                }
                                val cloud = if (syncPlaylists && cookieVal.isNotBlank()) {
                                    runCatching { innerTubeClient.fetchUserPlaylists(cookieVal, visitorDataVal, dataSyncIdVal) }.getOrDefault(emptyList())
                                } else emptyList()
                                _uiState.update { it.copy(userPlaylists = local + cloud) }
                            }
                            val likedJob = launch(Dispatchers.IO) {
                                val liked = if (syncLiked && cookieVal.isNotBlank()) {
                                    val f = runCatching { innerTubeClient.fetchLikedMusicTracks(cookieVal, visitorDataVal, dataSyncIdVal) }.getOrDefault(emptyList())
                                    if (f.isNotEmpty()) f else favManager.getFavoriteTracks()
                                } else favManager.getFavoriteTracks()
                                MusicHomeMemory.likedTracks = liked
                                _uiState.update { it.copy(likedTracks = liked) }
                            }
                            val historyJob = launch(Dispatchers.IO) {
                                if (syncHistory && cookieVal.isNotBlank()) {
                                    val remoteHistory = runCatching { innerTubeClient.fetchMusicHistory(cookieVal, visitorDataVal, dataSyncIdVal) }.getOrDefault(emptyList())
                                    if (remoteHistory.isNotEmpty()) {
                                        MusicHomeMemory.history = remoteHistory
                                        _uiState.update { it.copy(cloudHistoryTracks = remoteHistory) }
                                    }
                                }
                            }
                            val feed = feedDeferred.await()
                            applyFeedDiscoveryMetadata(feed.communityPlaylists, feed.artists, feed.albums)
                            if (feed.sections.isNotEmpty()) {
                                if (!keepSections) {
                                    val deduped = withContext(Dispatchers.Default) { dedupeFeedSections(feed.sections) }
                                    _uiState.update { it.copy(personalizedSections = deduped, personalizedContinuation = feed.continuation) }
                                    MusicHomeMemory.sectionsStamp = stamp
                                }
                                fetchSucceeded = true
                            } else if (!keepSections) {
                                val fallback = innerTubeClient.fetchPersonalizedHomeFeed(cookieVal, visitorDataVal, dataSyncIdVal)
                                if (fallback.sections.isNotEmpty()) {
                                    val deduped = withContext(Dispatchers.Default) { dedupeFeedSections(fallback.sections) }
                                    _uiState.update { it.copy(personalizedSections = deduped) }
                                    fetchSucceeded = true
                                }
                            }
                            _uiState.update { it.copy(isPersonalizedLoading = false, primaryFeedReady = true) }
                            playlistsJob.join()
                            likedJob.join()
                            historyJob.join()
                        }
                        _uiState.update { it.copy(isSessionExpired = false) }
                    }
                } catch (e: Exception) {
                    if (e.message?.contains("401") == true || e.message?.contains("403") == true) {
                        _uiState.update { it.copy(isSessionExpired = true) }
                    }
                } finally {
                    _uiState.update { it.copy(isPersonalizedLoading = false, isPullRefreshing = false, primaryFeedReady = true) }
                }
                MusicHomeMemory.accountId = currentAccountId
                if (isOnlineVal && fetchSucceeded) {
                    MusicHomeMemory.sessionLoadedAccountId = currentAccountId
                    MusicHomeMemory.lastHandledRefreshSignal = refreshSignalVal
                }
                val after = _uiState.value
                MusicHomeMemory.storeAdvanced(after.personalizedSections, after.userPlaylists, after.cloudHistoryTracks, after.personalizedContinuation, after.similarSections)
                val freshSignature = (after.personalizedSections.flatMap { it.tracks } + after.similarSections.flatMap { it.tracks }).joinToString(",") { it.id }
                if (freshSignature != loadedSignature || after.communityPlaylists.isNotEmpty()) {
                    persistHomeCache(currentAccountId)
                }
            } else {
                _uiState.update { it.copy(personalizedSections = emptyList(), personalizedContinuation = null, similarSections = emptyList(), isSessionExpired = false) }
                try {
                    val localPlaylists = loadLocalPlaylistsAsTSuki(app, R.string.music_source_local_playlist, prefixLocalId = true)
                    val favs = withContext(Dispatchers.IO) { favManager.getFavoriteTracks() }
                    _uiState.update { it.copy(userPlaylists = localPlaylists, likedTracks = favs) }
                } catch (_: Exception) {} finally {
                    val after = _uiState.value
                    MusicHomeMemory.accountId = currentAccountId
                    MusicHomeMemory.playlists = after.userPlaylists
                    MusicHomeMemory.likedTracks = after.likedTracks
                    MusicHomeMemory.sessionLoadedAccountId = currentAccountId
                    MusicHomeMemory.lastHandledRefreshSignal = refreshSignalVal
                    _uiState.update { it.copy(primaryFeedReady = true, isPullRefreshing = false) }
                }
            }
        }
    }

    private suspend fun loadLocalPlaylistsAsTSuki(
        app: Application,
        sourceRes: Int,
        prefixLocalId: Boolean = false
    ): List<TSukiPlaylist> = withContext(Dispatchers.IO) {
        runCatching {
            localPlaylistManager.getPlaylistSummaries().map { pl ->
                TSukiPlaylist(
                    id = if (prefixLocalId) "local_${pl.id}" else pl.id.toString(),
                    title = pl.name,
                    subtitle = app.getString(
                        R.string.music_subtitle_source,
                        app.getString(sourceRes),
                        app.resources.getQuantityString(R.plurals.songs_count, pl.trackCount, pl.trackCount)
                    ),
                    thumbnailUrl = pl.firstTrackThumbnail
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun applyFeedDiscoveryMetadata(
        community: List<TSukiPlaylist>,
        artists: List<MusicArtistItem>,
        albums: List<MusicAlbumItem>
    ) {
        if (community.isNotEmpty()) {
            MusicHomeMemory.homeCommunityPlaylists = community
            _uiState.update { it.copy(homeCommunityPlaylists = community) }
        }
        if (artists.isNotEmpty()) {
            MusicHomeMemory.homeArtists = artists
            _uiState.update { it.copy(homeArtists = artists) }
        }
        if (albums.isNotEmpty()) {
            MusicHomeMemory.homeAlbums = albums
            _uiState.update { it.copy(homeAlbums = albums) }
        }
    }

    fun manualRefresh(dataSaverActive: Boolean, isLoggedInVal: Boolean, cookieVal: String?) {
        if (dataSaverActive && (!isLoggedInVal || cookieVal.isNullOrBlank())) {
            _uiState.update { it.copy(isPullRefreshing = false) }
            return
        }
        _uiState.update { it.copy(isPullRefreshing = true) }
        MusicHomeMemory.prepareForManualRefresh()
        rotateSeed(MusicHomeMemory.sessionSeed)
        MusicAdaptiveMemory.cacheKey = ""
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try { personalCacheFile.delete() } catch (_: Exception) {}
            }
            MusicRefreshBus.trigger()
        }
    }

    fun switchAccount(accountId: String, onSwitched: (Boolean) -> Unit) {
        viewModelScope.launch {
            val switched = authManager.switchAccount(accountId)
            if (switched) resetInMemoryFeedAndRefresh()
            onSwitched(switched)
        }
    }

    fun removeAccount(accountId: String) {
        viewModelScope.launch { authManager.removeAccount(accountId) }
    }

    fun signOut() {
        viewModelScope.launch {
            authManager.logout()
            resetInMemoryFeedAndRefresh()
        }
    }

    private fun resetInMemoryFeedAndRefresh() {
        MusicHomeMemory.invalidate()
        _uiState.update {
            it.copy(
                personalizedSections = emptyList(),
                userPlaylists = emptyList(),
                likedTracks = emptyList(),
                similarSections = emptyList(),
                quickPicksTracks = emptyList(),
                adaptiveSections = emptyList(),
                forgottenTracks = emptyList(),
                communityPlaylists = emptyList(),
                featuredArtists = emptyList(),
                featuredAlbums = emptyList(),
                personalizedContinuation = null
            )
        }
        MusicRefreshBus.trigger()
    }

    private suspend fun persistHomeCache(currentAccountId: String) = cacheMutex.withLock {
        val state = _uiState.value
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
                            sectionsStamp = MusicHomeMemory.sectionsStamp,
                            quickPicksStamp = MusicHomeMemory.quickPicksStamp,
                            similarStamp = MusicHomeMemory.similarStamp,
                            discoveryStamp = MusicHomeMemory.discoveryStamp,
                            sections = state.personalizedSections,
                            playlists = state.userPlaylists,
                            history = state.cloudHistoryTracks.take(40),
                            continuation = state.personalizedContinuation,
                            similarSections = state.similarSections,
                            likedTracks = state.likedTracks.take(60),
                            communityPlaylists = state.communityPlaylists,
                            featuredArtists = state.featuredArtists,
                            featuredAlbums = state.featuredAlbums,
                            quickPicks = state.quickPicksTracks.take(20)
                        )
                    )
                )
            } catch (_: Exception) {}
        }
    }
}
