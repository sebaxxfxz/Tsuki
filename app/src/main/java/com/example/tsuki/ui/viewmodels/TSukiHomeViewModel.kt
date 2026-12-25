package com.example.tsuki.ui.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.auth.YouTubeAccount
import com.example.tsuki.network.YouTubeAccountInfo
import com.example.tsuki.data.local.HomeLayoutMode
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.data.recommendation.TSukiBrain
import com.example.tsuki.data.recommendation.TSukiInteractionType
import com.example.tsuki.data.recommendation.TSukiNeuroEngine
import com.example.tsuki.data.recommendation.TSukiPersona
import com.example.tsuki.data.repository.TSukiFeedRepository
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiFeedSection
import com.example.tsuki.util.ConnectivityObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun nextHomeLayoutMode(current: HomeLayoutMode): HomeLayoutMode = when (current) {
    HomeLayoutMode.IMMERSIVE -> HomeLayoutMode.GRID
    HomeLayoutMode.GRID -> HomeLayoutMode.COMPACT
    HomeLayoutMode.COMPACT -> HomeLayoutMode.IMMERSIVE
}

@Immutable
data class TSukiHomeUiState(
    val isLoading              : Boolean               = true,
    val sections               : List<TSukiFeedSection> = emptyList(),
    val errorMessage           : String?               = null,
    val isRefreshing           : Boolean               = false,
    val persona                : TSukiPersona          = TSukiPersona.INITIATE,
    val hasCompletedOnboarding : Boolean               = false,
    val isLoadingMore          : Boolean               = false,
    val isOfflineMode          : Boolean               = false,
    val downloadedTracks       : List<MediaTrack>      = emptyList(),
    val resumeWatching         : List<com.example.tsuki.data.local.WatchHistoryEntry> = emptyList(),
    val selectedCategory       : String                = "Todos",
    val forYouContinuation     : String?               = null,
    val availableCategories     : List<String>          = listOf("Todos", "Suscripciones", "Shorts", "Música", "Gaming", "Podcasts", "Tendencias"),
    val feedChips              : List<com.example.tsuki.network.YouTubeFeedChip> = emptyList(),
    val selectedChipTitle      : String?               = null,
    val isChipLoading          : Boolean               = false,
    val isPersonalizedFeed     : Boolean               = false
)

class TSukiHomeViewModel(
    private val feedRepository: TSukiFeedRepository,
    private val historyManager: WatchHistoryManager,
    private val downloadEngine: com.example.tsuki.playback.DownloadEngine,
    private val authManager: com.example.tsuki.auth.YouTubeAuthManager,
    private val homePreferences: com.example.tsuki.data.local.HomePreferences,
    private val neuroEngine: TSukiNeuroEngine,
    private val connectivity: ConnectivityObserver
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = connectivity.networkStatus
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), connectivity.isCurrentlyOnline())
    val layoutMode: StateFlow<HomeLayoutMode> = homePreferences.homeLayoutMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeLayoutMode.IMMERSIVE)
    val shortsEnabled: StateFlow<Boolean> = homePreferences.shortsRecommendationsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val homeMusicOnly: StateFlow<Boolean> = homePreferences.contentMode
        .map { it == com.example.tsuki.data.local.HomePreferences.CONTENT_MODE_MUSIC_ONLY }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val accounts: StateFlow<List<YouTubeAccount>> = authManager.accounts
    val activeAccount: StateFlow<YouTubeAccount?> = authManager.activeAccount
    val isLoggedIn: StateFlow<Boolean> = authManager.isLoggedIn
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val accountInfo: StateFlow<YouTubeAccountInfo?> = authManager.accountInfo
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val cookie: StateFlow<String?> = authManager.cookie
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val visitorData: StateFlow<String?> = authManager.visitorData
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val dataSyncId: StateFlow<String?> = authManager.dataSyncId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun toggleLayoutMode() {
        val nextMode = nextHomeLayoutMode(layoutMode.value)
        viewModelScope.launch { homePreferences.setHomeLayoutMode(nextMode) }
    }

    fun switchAccount(accountId: String, onSwitched: (Boolean) -> Unit) {
        viewModelScope.launch {
            val switched = authManager.switchAccount(accountId)
            loadFeed()
            onSwitched(switched)
        }
    }

    fun removeAccount(accountId: String) {
        viewModelScope.launch { authManager.removeAccount(accountId) }
    }

    fun signOut() {
        viewModelScope.launch {
            authManager.logout()
            loadFeed()
        }
    }

    private var initialFeedLoaded  = false

    private val _uiState = MutableStateFlow(TSukiHomeUiState())
    val uiState: StateFlow<TSukiHomeUiState> = _uiState.asStateFlow()

    private var basePersonalizedSections: List<TSukiFeedSection> = emptyList()
    private var baseForYouContinuation: String? = null

    init {
        viewModelScope.launch {
            homePreferences.contentMode.collect { mode ->
                val isMusicOnly = mode == com.example.tsuki.data.local.HomePreferences.CONTENT_MODE_MUSIC_ONLY
                if (!isMusicOnly && !initialFeedLoaded) {
                    initialFeedLoaded = true
                    loadFeed()
                }
            }
        }
        viewModelScope.launch {
            authManager.awaitInitialized()
            var lastAccountKey: String? = authManager.activeAccount.value?.id
            authManager.activeAccount.collect { account ->
                val newKey = account?.id
                if (newKey != lastAccountKey) {
                    lastAccountKey = newKey
                    basePersonalizedSections = emptyList()
                    baseForYouContinuation = null
                    _uiState.value = _uiState.value.copy(selectedChipTitle = null)
                    if (initialFeedLoaded) {
                        refresh()
                    }
                }
            }
        }
        viewModelScope.launch {
            downloadEngine.offlineTracks.collect { downloaded ->
                val current = _uiState.value
                if (downloaded != current.downloadedTracks) {
                    val sectionsWithDownloads = buildList {
                        if (downloaded.isNotEmpty()) add(TSukiFeedSection("Tus Descargas (Offline)", downloaded))
                        addAll(current.sections.filterNot { it.title == "Tus Descargas (Offline)" })
                    }
                    _uiState.value = current.copy(sections = sectionsWithDownloads, downloadedTracks = downloaded)
                }
            }
        }
    }

    fun selectCategory(category: String) {
        _uiState.value = _uiState.value.copy(selectedCategory = category)
    }

    fun selectFeedChip(chip: com.example.tsuki.network.YouTubeFeedChip) {
        val current = _uiState.value
        if (chip.title == current.selectedChipTitle && !current.isChipLoading) return
        val isDefaultChip = chip.continuationToken == null || chip == current.feedChips.firstOrNull()
        if (isDefaultChip && basePersonalizedSections.isNotEmpty()) {
            _uiState.value = current.copy(
                sections = basePersonalizedSections,
                forYouContinuation = baseForYouContinuation,
                selectedChipTitle = chip.title,
                isChipLoading = false
            )
            return
        }
        _uiState.value = current.copy(selectedChipTitle = chip.title, isChipLoading = true)
        viewModelScope.launch {
            try {
                val page = feedRepository.loadFeedForChip(chip)
                if (page != null && (page.tracks.isNotEmpty() || page.shorts.isNotEmpty())) {
                    val inlineShorts = page.tracks.filter {
                        it.isShort || (it.durationSeconds in 1..65) || it.title.contains("#shorts", ignoreCase = true)
                    }.map { it.copy(isShort = true) }
                    val combinedShorts = (page.shorts + inlineShorts).distinctBy { it.id }
                    val shortIds = combinedShorts.map { it.id }.toSet()
                    val mainTracks = page.tracks.filterNot { it.id in shortIds }
                    val downloaded = _uiState.value.downloadedTracks
                    val chipSections = buildList {
                        if (downloaded.isNotEmpty()) add(TSukiFeedSection("Tus Descargas (Offline)", downloaded))
                        if (mainTracks.isNotEmpty()) add(TSukiFeedSection("Para ti", mainTracks))
                        if (combinedShorts.isNotEmpty()) add(TSukiFeedSection("Shorts y Videos Cortos", combinedShorts, isShorts = true))
                    }
                    _uiState.value = _uiState.value.copy(
                        sections = chipSections,
                        forYouContinuation = page.continuation,
                        isChipLoading = false
                    )
                } else {
                    _uiState.value = _uiState.value.copy(isChipLoading = false)
                    if (isDefaultChip) refresh()
                }
            } catch (_: Exception) {
                _uiState.value = _uiState.value.copy(isChipLoading = false)
            }
        }
    }

    fun loadMoreForYou() {
        if (_uiState.value.isLoadingMore) return
        val continuation = _uiState.value.forYouContinuation
        _uiState.value = _uiState.value.copy(isLoadingMore = true)
        viewModelScope.launch {
            try {
                var appended = false
                if (continuation != null) {
                    val page = feedRepository.loadMoreForYou(continuation)
                    if (page != null && page.tracks.isNotEmpty()) {
                        appended = appendToParaTi(page.tracks)
                        _uiState.value = _uiState.value.copy(forYouContinuation = page.continuation)
                    }
                }
                if (!appended && !com.example.tsuki.network.AudioQualityPolicy.isActive()) {
                    val state = _uiState.value
                    val existingIds = state.sections
                        .filter { it.title == "Para ti" }
                        .flatMapTo(mutableSetOf()) { it.tracks.map { track -> track.id } }
                    val batch = feedRepository.loadDiscoveryBatch(existingIds)
                    if (batch.isNotEmpty()) appendToParaTi(batch)
                }
            } catch (_: Exception) {
            } finally {
                _uiState.value = _uiState.value.copy(isLoadingMore = false)
            }
        }
    }

    private fun varyParaTiOrder(sections: List<TSukiFeedSection>): List<TSukiFeedSection> {
        val offset = java.util.Random().nextInt(7)
        return sections.map { section ->
            if (section.title == "Para ti" && section.tracks.size > 6) {
                val rotated = section.tracks.drop(offset) + section.tracks.take(offset)
                section.copy(tracks = rotated)
            } else section
        }
    }

    private fun appendToParaTi(newTracks: List<MediaTrack>): Boolean {        if (newTracks.isEmpty()) return false
        val state = _uiState.value
        var added = false
        var sections = state.sections.map { section ->
            if (section.title == "Para ti") {
                val existing = section.tracks.map { it.id }.toSet()
                val fresh = newTracks.filterNot { it.id in existing }
                if (fresh.isNotEmpty()) {
                    added = true
                    section.copy(tracks = section.tracks + fresh)
                } else section
            } else section
        }.toMutableList()
        if (!added) {
            added = true
            sections.add(TSukiFeedSection("Para ti", newTracks))
        }
        if (added) _uiState.value = state.copy(sections = sections)
        return added
    }

    fun loadFeed() {
        viewModelScope.launch {
            val downloaded = withContext(Dispatchers.IO) { downloadEngine.getDownloadedTracks() }
            val cached = feedRepository.getCachedFeed()
            val history = try { historyManager.getRecentHistory(15) } catch (_: Exception) { emptyList() }
            val resumeItems = history.filter { it.watchDurationMs > 3000L }
            val brain = TSukiNeuroEngine.getBrainSnapshot()
            val persona = TSukiNeuroEngine.getPersona(brain)

            if (cached != null && cached.sections.isNotEmpty()) {
                val sectionsWithDownloads = buildList {
                    if (downloaded.isNotEmpty()) {
                        add(TSukiFeedSection("Tus Descargas (Offline)", downloaded))
                    }
                    addAll(cached.sections)
                }
                val resolvedSections = if (feedRepository.lastFeedWasPersonalized) sectionsWithDownloads else varyParaTiOrder(sectionsWithDownloads)
                val cachedChips = feedRepository.lastFeedChips
                val defaultChipTitle = cachedChips.firstOrNull { it.isSelected }?.title ?: cachedChips.firstOrNull()?.title
                basePersonalizedSections = resolvedSections
                baseForYouContinuation = feedRepository.lastForYouContinuation
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    sections = resolvedSections,
                    persona = persona,
                    hasCompletedOnboarding = brain.hasCompletedOnboarding,
                    downloadedTracks = downloaded,
                    resumeWatching = resumeItems,
                    forYouContinuation = feedRepository.lastForYouContinuation,
                    feedChips = cachedChips,
                    selectedChipTitle = _uiState.value.selectedChipTitle ?: defaultChipTitle,
                    isPersonalizedFeed = feedRepository.lastFeedWasPersonalized
                )
                if (com.example.tsuki.network.DataSaverNetworkPolicy.shouldSkipAutoNetwork(
                        isDataSaver = com.example.tsuki.network.AudioQualityPolicy.isActive(),
                        isManualRefresh = false,
                        hasValidCache = true
                    )
                ) {
                    return@launch
                }
            } else {
                _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            }

            try {
                val feed = feedRepository.loadFeed()
                android.util.Log.d("TSukiHomeViewModel", "feed loaded sections=${feed.sections.size} cont=${feedRepository.lastForYouContinuation != null}")
                val sectionsWithDownloads = buildList {
                    if (downloaded.isNotEmpty()) {
                        add(TSukiFeedSection("Tus Descargas (Offline)", downloaded))
                    }
                    addAll(feed.sections)
                }
                val resolvedSections = if (feedRepository.lastFeedWasPersonalized) sectionsWithDownloads else varyParaTiOrder(sectionsWithDownloads)
                val chips = feedRepository.lastFeedChips
                val defaultChipTitle = chips.firstOrNull { it.isSelected }?.title ?: chips.firstOrNull()?.title
                basePersonalizedSections = resolvedSections
                baseForYouContinuation = feedRepository.lastForYouContinuation
                _uiState.value = TSukiHomeUiState(
                    isLoading              = false,
                    sections               = resolvedSections,
                    persona                = persona,
                    hasCompletedOnboarding = brain.hasCompletedOnboarding,
                    isOfflineMode          = false,
                    downloadedTracks       = downloaded,
                    resumeWatching         = resumeItems,
                    selectedCategory       = _uiState.value.selectedCategory,
                    forYouContinuation     = feedRepository.lastForYouContinuation,
                    feedChips              = chips,
                    selectedChipTitle      = defaultChipTitle,
                    isPersonalizedFeed     = feedRepository.lastFeedWasPersonalized
                )
            } catch (e: Exception) {
                if (_uiState.value.sections.isNotEmpty()) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isOfflineMode = true,
                        errorMessage = null,
                        resumeWatching = resumeItems
                    )
                } else if (downloaded.isNotEmpty()) {
                    _uiState.value = TSukiHomeUiState(
                        isLoading = false,
                        sections = listOf(TSukiFeedSection("Tus Descargas (Offline)", downloaded)),
                        isOfflineMode = true,
                        downloadedTracks = downloaded,
                        resumeWatching = resumeItems
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        isLoading    = false,
                        errorMessage = "No se pudo cargar el feed. Toca para reintentar."
                    )
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRefreshing = true, errorMessage = null)
            val downloaded = withContext(Dispatchers.IO) { downloadEngine.getDownloadedTracks() }
            val history = try { historyManager.getRecentHistory(15) } catch (_: Exception) { emptyList() }
            val resumeItems = history.filter { it.watchDurationMs > 3000L }

            try {
                val feed   = feedRepository.loadFeed(forceRefresh = true)
                val brain  = TSukiNeuroEngine.getBrainSnapshot()
                val persona = TSukiNeuroEngine.getPersona(brain)
                val sectionsWithDownloads = buildList {
                    if (downloaded.isNotEmpty()) {
                        add(TSukiFeedSection("Tus Descargas (Offline)", downloaded))
                    }
                    addAll(feed.sections)
                }
                val chips = feedRepository.lastFeedChips
                val defaultChipTitle = chips.firstOrNull { it.isSelected }?.title ?: chips.firstOrNull()?.title
                basePersonalizedSections = sectionsWithDownloads
                baseForYouContinuation = feedRepository.lastForYouContinuation
                _uiState.value = _uiState.value.copy(
                    isRefreshing = false,
                    sections     = sectionsWithDownloads,
                    persona      = persona,
                    isOfflineMode = false,
                    downloadedTracks = downloaded,
                    resumeWatching = resumeItems,
                    forYouContinuation = feedRepository.lastForYouContinuation,
                    feedChips = chips,
                    selectedChipTitle = defaultChipTitle,
                    isChipLoading = false,
                    isPersonalizedFeed = feedRepository.lastFeedWasPersonalized
                )
            } catch (_: Exception) {
                _uiState.value = _uiState.value.copy(
                    isRefreshing = false,
                    isOfflineMode = true,
                    resumeWatching = resumeItems
                )
            }
        }
    }

    fun onTrackClicked(track: MediaTrack) {
        viewModelScope.launch {
            historyManager.recordPlayback(track)
            TSukiNeuroEngine.onTrackInteraction(track, TSukiInteractionType.CLICK)
        }
    }

    fun onTrackWatched(track: MediaTrack, watchedMs: Long) {
        viewModelScope.launch {
            historyManager.recordPlayback(track, watchedMs)
            val percent = if (track.durationMs > 0)
                (watchedMs.toFloat() / track.durationMs).coerceIn(0f, 1f) else 0f
            TSukiNeuroEngine.onTrackInteraction(track, TSukiInteractionType.WATCHED, percent)
        }
    }

    fun onTrackLiked(track: MediaTrack) {
        viewModelScope.launch {
            TSukiNeuroEngine.onTrackInteraction(track, TSukiInteractionType.LIKED)
        }
    }

    fun onTrackSkipped(track: MediaTrack) {
        viewModelScope.launch {
            TSukiNeuroEngine.onTrackInteraction(track, TSukiInteractionType.SKIPPED)
        }
    }

    fun onNotInterested(track: MediaTrack) {
        viewModelScope.launch {
            TSukiNeuroEngine.onTrackInteraction(track, TSukiInteractionType.NOT_INTERESTED)
            val updated = _uiState.value.sections.map { section ->
                section.copy(tracks = section.tracks.filter { it.id != track.id })
            }.filter { it.tracks.isNotEmpty() }
            _uiState.value = _uiState.value.copy(sections = updated)
        }
    }

    fun onFeedImpression(videoId: String) {
        viewModelScope.launch {
            neuroEngine.recordFeedImpression(videoId)
        }
    }

    suspend fun getBrainSnapshot(): TSukiBrain = TSukiNeuroEngine.getBrainSnapshot()

    fun onOnboardingCompleted(selectedTopics: Set<String>) {
        viewModelScope.launch {
            TSukiNeuroEngine.completeOnboarding(selectedTopics)
            loadFeed()
        }
    }
}
