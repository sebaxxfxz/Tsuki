package com.example.tsuki.ui.viewmodels

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.data.local.SearchHistoryStore
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.MusicPlaylistItem
import com.example.tsuki.network.MusicSearchFilter
import com.example.tsuki.network.SearchResultPolicy
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.search.DefaultMusicSearchDataSource
import com.example.tsuki.search.MusicSearchEngine
import com.example.tsuki.search.MusicSearchPage
import com.example.tsuki.search.SearchAuthContext
import com.example.tsuki.search.SearchQueryPolicy
import com.example.tsuki.search.SearchRequestCoordinator
import com.example.tsuki.search.SearchSuggestClient
import com.example.tsuki.search.SearchSuggestion
import com.example.tsuki.util.ConnectivityObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class MusicSearchUiState(
    val isActive: Boolean = false,
    val query: String = "",
    val submittedQuery: String = "",
    val selectedChip: MusicSearchFilter? = null,
    val isOnline: Boolean = true,
    val suggestions: List<SearchSuggestion> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val history: List<String> = emptyList(),
    val songs: List<MediaTrack> = emptyList(),
    val albums: List<MusicAlbumItem> = emptyList(),
    val artists: List<MusicArtistItem> = emptyList(),
    val playlists: List<MusicPlaylistItem> = emptyList(),
    val continuations: Map<MusicSearchFilter, String?> = emptyMap(),
    val loadedFilters: Set<MusicSearchFilter> = emptySet(),
    val loadingFilters: Set<MusicSearchFilter> = emptySet(),
    val failedFilters: Set<MusicSearchFilter> = emptySet(),
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: Boolean = false,
    val partialError: Boolean = false,
    val loadMoreError: Boolean = false,
    val hasSearched: Boolean = false,
    val isFallback: Boolean = false,
    val showSuggestions: Boolean = false
) {
    val hasAnyResults: Boolean
        get() = songs.isNotEmpty() || albums.isNotEmpty() || artists.isNotEmpty() || playlists.isNotEmpty()

    val activeFilterForPagination: MusicSearchFilter
        get() = selectedChip ?: MusicSearchFilter.SONGS

    val canLoadMore: Boolean
        get() = !continuations[activeFilterForPagination].isNullOrBlank()

    fun bucketSize(filter: MusicSearchFilter): Int = when (filter) {
        MusicSearchFilter.SONGS -> songs.size
        MusicSearchFilter.ALBUMS -> albums.size
        MusicSearchFilter.ARTISTS -> artists.size
        MusicSearchFilter.PLAYLISTS -> playlists.size
    }
}

class MusicSearchViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    private val connectivity = ConnectivityObserver.getInstance(application)
    private val historyStore = SearchHistoryStore(application)
    private val authManager = YouTubeAuthManager(application)
    private val innerTubeClient = TSukiInnerTubeClient.getInstance()
    private val suggestClient = SearchSuggestClient(innerTubeClient)
    private val coordinator = SearchRequestCoordinator(viewModelScope)

    @Volatile
    private var authContext = SearchAuthContext()

    private val engine = MusicSearchEngine(
        DefaultMusicSearchDataSource(
            innerTubeClient = innerTubeClient,
            extractor = YouTubeExtractor(),
            authProvider = { authContext }
        )
    )

    private var prefetchJob: Job? = null
    private var priorityFilterJob: Job? = null

    private val _uiState = MutableStateFlow(restoreInitialState())
    val uiState: StateFlow<MusicSearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            connectivity.networkStatus.collect { online ->
                _uiState.update { it.copy(isOnline = online) }
                if (!online) {
                    cancelSecondaryJobs()
                    coordinator.cancelAll()
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            isLoadingMore = false,
                            isLoadingSuggestions = false,
                            loadingFilters = emptySet()
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            historyStore.history.collect { list ->
                _uiState.update { it.copy(history = list) }
            }
        }
        viewModelScope.launch {
            combine(
                authManager.visitorData,
                authManager.cookie,
                authManager.dataSyncId
            ) { visitor, cookie, syncId ->
                SearchAuthContext(visitorData = visitor, cookie = cookie, dataSyncId = syncId)
            }.collect { ctx ->
                authContext = ctx
            }
        }

        val initial = _uiState.value
        if (initial.isActive && SearchQueryPolicy.canSearch(initial.submittedQuery)) {
            executeSearch(rawQuery = initial.submittedQuery, saveToHistory = false)
        }
    }

    private fun restoreInitialState(): MusicSearchUiState {
        val isActive = savedStateHandle.get<Boolean>(KEY_IS_ACTIVE) ?: false
        val query = savedStateHandle.get<String>(KEY_QUERY).orEmpty()
        val submitted = savedStateHandle.get<String>(KEY_SUBMITTED_QUERY).orEmpty()
        val chip = savedStateHandle.get<String>(KEY_SELECTED_CHIP)
            ?.let { runCatching { MusicSearchFilter.valueOf(it) }.getOrNull() }
        return MusicSearchUiState(
            isActive = isActive,
            query = query,
            submittedQuery = submitted,
            selectedChip = chip,
            isOnline = connectivity.isCurrentlyOnline()
        )
    }

    private fun persistState(
        isActive: Boolean = _uiState.value.isActive,
        query: String = _uiState.value.query,
        submittedQuery: String = _uiState.value.submittedQuery,
        selectedChip: MusicSearchFilter? = _uiState.value.selectedChip
    ) {
        savedStateHandle[KEY_IS_ACTIVE] = isActive
        savedStateHandle[KEY_QUERY] = query
        savedStateHandle[KEY_SUBMITTED_QUERY] = submittedQuery
        savedStateHandle[KEY_SELECTED_CHIP] = selectedChip?.name
    }

    private fun cancelSecondaryJobs() {
        prefetchJob?.cancel()
        prefetchJob = null
        priorityFilterJob?.cancel()
        priorityFilterJob = null
    }

    fun onOpen() {
        persistState(isActive = true)
        _uiState.update { it.copy(isActive = true) }
    }

    fun onClose() {
        cancelSecondaryJobs()
        coordinator.cancelAll()
        persistState(
            isActive = false,
            query = "",
            submittedQuery = "",
            selectedChip = null
        )
        _uiState.update {
            it.copy(
                isActive = false,
                query = "",
                submittedQuery = "",
                selectedChip = null,
                suggestions = emptyList(),
                isLoadingSuggestions = false,
                songs = emptyList(),
                albums = emptyList(),
                artists = emptyList(),
                playlists = emptyList(),
                continuations = emptyMap(),
                loadedFilters = emptySet(),
                loadingFilters = emptySet(),
                failedFilters = emptySet(),
                isSearching = false,
                isLoadingMore = false,
                error = false,
                partialError = false,
                loadMoreError = false,
                hasSearched = false,
                isFallback = false,
                showSuggestions = false
            )
        }
    }

    fun onQueryChange(newQuery: String) {
        cancelSecondaryJobs()
        coordinator.cancelSearch()
        val normalized = SearchQueryPolicy.normalize(newQuery)
        val canSuggest = SearchQueryPolicy.canSearch(normalized)
        persistState(
            query = newQuery,
            submittedQuery = if (canSuggest) _uiState.value.submittedQuery else ""
        )
        _uiState.update { state ->
            state.copy(
                query = newQuery,
                submittedQuery = if (canSuggest) state.submittedQuery else "",
                isSearching = false,
                isLoadingMore = false,
                loadingFilters = emptySet(),
                error = false,
                partialError = false,
                loadMoreError = false,
                hasSearched = false,
                songs = if (!canSuggest) emptyList() else state.songs,
                albums = if (!canSuggest) emptyList() else state.albums,
                artists = if (!canSuggest) emptyList() else state.artists,
                playlists = if (!canSuggest) emptyList() else state.playlists,
                continuations = if (!canSuggest) emptyMap() else state.continuations,
                loadedFilters = if (!canSuggest) emptySet() else state.loadedFilters,
                failedFilters = if (!canSuggest) emptySet() else state.failedFilters,
                suggestions = if (!canSuggest) emptyList() else state.suggestions,
                showSuggestions = canSuggest
            )
        }
        if (!canSuggest) {
            coordinator.cancelSuggestions()
            return
        }
        coordinator.scheduleSuggestions(
            rawQuery = newQuery,
            isOnline = _uiState.value.isOnline,
            fetcher = { q -> suggestClient.suggestMusic(q) },
            onLoading = { loading ->
                _uiState.update { it.copy(isLoadingSuggestions = loading) }
            },
            onResult = { _, list ->
                _uiState.update {
                    if (SearchQueryPolicy.normalize(it.query) == normalized && it.showSuggestions) {
                        it.copy(suggestions = list, isLoadingSuggestions = false)
                    } else {
                        it
                    }
                }
            },
            onFallback = { q ->
                _uiState.update { state ->
                    if (SearchQueryPolicy.normalize(state.query) == q && state.showSuggestions) {
                        val local = SearchQueryPolicy.filterHistorySuggestions(state.history, q)
                        state.copy(suggestions = local, isLoadingSuggestions = false)
                    } else {
                        state
                    }
                }
            }
        )
    }

    fun onSubmit(rawQuery: String = _uiState.value.query) {
        val normalized = SearchQueryPolicy.normalize(rawQuery)
        if (!SearchQueryPolicy.canSearch(normalized)) {
            _uiState.update {
                it.copy(query = rawQuery, showSuggestions = false, suggestions = emptyList())
            }
            return
        }
        executeSearch(rawQuery = normalized, saveToHistory = true)
    }

    fun onSuggestionClick(text: String) {
        executeSearch(rawQuery = text, saveToHistory = true)
    }

    fun onHistoryClick(text: String) {
        executeSearch(rawQuery = text, saveToHistory = true)
    }

    fun onChipSelected(chip: MusicSearchFilter?) {
        val current = _uiState.value
        if (current.selectedChip == chip) return
        coordinator.cancelPagination()
        priorityFilterJob?.cancel()
        priorityFilterJob = null
        persistState(selectedChip = chip)
        _uiState.update {
            it.copy(
                selectedChip = chip,
                isLoadingMore = false,
                loadMoreError = false
            )
        }

        val activeQuery = _uiState.value.submittedQuery
        if (!current.hasSearched || !SearchQueryPolicy.canSearch(activeQuery) || !current.isOnline) {
            return
        }

        if (chip == null) {
            scheduleSequentialPrefetch(
                requestId = coordinator.currentSearchRequestId,
                query = activeQuery
            )
            return
        }

        prefetchJob?.cancel()
        prefetchJob = null

        val localCount = _uiState.value.bucketSize(chip)
        val alreadyLoaded = chip in _uiState.value.loadedFilters && chip !in _uiState.value.failedFilters
        if (localCount >= LOCAL_FILTER_THRESHOLD || alreadyLoaded) {
            return
        }

        fetchPriorityFilter(
            requestId = coordinator.currentSearchRequestId,
            query = activeQuery,
            filter = chip
        )
    }

    fun onRetry() {
        val activeQuery = _uiState.value.submittedQuery.ifBlank { _uiState.value.query }
        if (!SearchQueryPolicy.canSearch(activeQuery)) return
        val chip = _uiState.value.selectedChip
        if (chip != null && _uiState.value.hasAnyResults) {
            fetchPriorityFilter(
                requestId = coordinator.currentSearchRequestId,
                query = activeQuery,
                filter = chip
            )
        } else {
            executeSearch(rawQuery = activeQuery, saveToHistory = false)
        }
    }

    fun onLoadMore() {
        val state = _uiState.value
        val filter = state.activeFilterForPagination
        val token = state.continuations[filter] ?: return
        if (state.isSearching || state.isLoadingMore || !state.isOnline) return
        val query = state.submittedQuery
        if (query.isBlank()) return

        coordinator.loadMore(
            isOnline = state.isOnline,
            onStart = {
                _uiState.update { it.copy(isLoadingMore = true, loadMoreError = false) }
            },
            fetcher = { engine.searchPage(query = query, filter = filter, continuation = token) },
            onSuccess = { page ->
                _uiState.update { current ->
                    applyPageMerge(current, page, isPagination = true).copy(
                        isLoadingMore = false,
                        loadMoreError = false
                    )
                }
            },
            onError = {
                _uiState.update { it.copy(isLoadingMore = false, loadMoreError = true) }
            }
        )
    }

    fun onRemoveHistory(query: String) {
        viewModelScope.launch { historyStore.remove(query) }
    }

    fun onClearHistory() {
        viewModelScope.launch { historyStore.clear() }
    }

    private fun executeSearch(rawQuery: String, saveToHistory: Boolean) {
        val normalized = SearchQueryPolicy.normalize(rawQuery)
        if (!SearchQueryPolicy.canSearch(normalized)) return

        cancelSecondaryJobs()
        persistState(query = normalized, submittedQuery = normalized)

        if (saveToHistory) {
            SearchQueryPolicy.sanitizeHistoryEntry(normalized)?.let { entry ->
                viewModelScope.launch { historyStore.add(entry) }
            }
        }

        val initialFilter = _uiState.value.selectedChip ?: MusicSearchFilter.SONGS
        coordinator.submitSearch(
            rawQuery = normalized,
            isOnline = _uiState.value.isOnline,
            onOffline = { q ->
                _uiState.update {
                    it.copy(
                        query = q,
                        submittedQuery = q,
                        isSearching = false,
                        isLoadingMore = false,
                        isLoadingSuggestions = false,
                        loadingFilters = emptySet(),
                        showSuggestions = false,
                        suggestions = emptyList(),
                        error = false,
                        partialError = false,
                        loadMoreError = false,
                        hasSearched = true
                    )
                }
            },
            onStart = { _, q ->
                _uiState.update {
                    it.copy(
                        query = q,
                        submittedQuery = q,
                        isSearching = true,
                        isLoadingMore = false,
                        isLoadingSuggestions = false,
                        loadingFilters = setOf(initialFilter),
                        loadedFilters = emptySet(),
                        failedFilters = emptySet(),
                        continuations = emptyMap(),
                        songs = emptyList(),
                        albums = emptyList(),
                        artists = emptyList(),
                        playlists = emptyList(),
                        showSuggestions = false,
                        suggestions = emptyList(),
                        error = false,
                        partialError = false,
                        loadMoreError = false,
                        hasSearched = true,
                        isFallback = false
                    )
                }
            },
            fetcher = { q ->
                engine.searchPage(query = q, filter = initialFilter, continuation = null)
            },
            onSuccess = { reqId, q, page ->
                _uiState.update { current ->
                    applyPageMerge(current, page, isPagination = false).copy(
                        isSearching = false,
                        loadingFilters = current.loadingFilters - initialFilter,
                        loadedFilters = current.loadedFilters + initialFilter,
                        failedFilters = current.failedFilters - initialFilter,
                        error = false,
                        hasSearched = true,
                        isFallback = page.isFallback
                    )
                }
                if (_uiState.value.selectedChip == null && !page.isFallback) {
                    scheduleSequentialPrefetch(requestId = reqId, query = q)
                }
            },
            onError = { _, _, _ ->
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        loadingFilters = emptySet(),
                        failedFilters = setOf(initialFilter),
                        error = true,
                        hasSearched = true
                    )
                }
            }
        )
    }

    private fun scheduleSequentialPrefetch(requestId: Long, query: String) {
        prefetchJob?.cancel()
        if (!com.example.tsuki.network.DataSaverNetworkPolicy.shouldPrefetchSearchTabs(
                com.example.tsuki.network.AudioQualityPolicy.isActive()
            )
        ) return
        val pending = SECONDARY_PREFETCH_ORDER.filter { filter ->
            filter !in _uiState.value.loadedFilters && filter !in _uiState.value.loadingFilters
        }
        if (pending.isEmpty()) return

        prefetchJob = viewModelScope.launch {
            for (filter in pending) {
                delay(PREFETCH_DELAY_MS)
                if (!com.example.tsuki.network.DataSaverNetworkPolicy.shouldPrefetchSearchTabs(
                        com.example.tsuki.network.AudioQualityPolicy.isActive()
                    )
                ) return@launch
                if (!coordinator.isLatestSearch(requestId, query)) return@launch
                if (_uiState.value.selectedChip != null) return@launch
                if (!_uiState.value.isOnline) return@launch
                if (filter in _uiState.value.loadedFilters) continue

                _uiState.update { it.copy(loadingFilters = it.loadingFilters + filter) }
                try {
                    val page = engine.searchPage(query = query, filter = filter, continuation = null)
                    if (!coordinator.isLatestSearch(requestId, query)) return@launch
                    _uiState.update { current ->
                        applyPageMerge(current, page, isPagination = false).copy(
                            loadingFilters = current.loadingFilters - filter,
                            loadedFilters = current.loadedFilters + filter,
                            failedFilters = current.failedFilters - filter
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    if (!coordinator.isLatestSearch(requestId, query)) return@launch
                    _uiState.update { current ->
                        current.copy(
                            loadingFilters = current.loadingFilters - filter,
                            failedFilters = current.failedFilters + filter,
                            partialError = current.hasAnyResults
                        )
                    }
                }
            }
        }
    }

    private fun fetchPriorityFilter(
        requestId: Long,
        query: String,
        filter: MusicSearchFilter
    ) {
        priorityFilterJob?.cancel()
        priorityFilterJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    loadingFilters = it.loadingFilters + filter,
                    failedFilters = it.failedFilters - filter,
                    error = false
                )
            }
            try {
                val page = engine.searchPage(query = query, filter = filter, continuation = null)
                if (!coordinator.isLatestSearch(requestId, query)) return@launch
                _uiState.update { current ->
                    applyPageMerge(current, page, isPagination = false).copy(
                        loadingFilters = current.loadingFilters - filter,
                        loadedFilters = current.loadedFilters + filter,
                        failedFilters = current.failedFilters - filter,
                        partialError = (current.failedFilters - filter).isNotEmpty() && current.hasAnyResults
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (!coordinator.isLatestSearch(requestId, query)) return@launch
                _uiState.update { current ->
                    val failed = current.failedFilters + filter
                    current.copy(
                        loadingFilters = current.loadingFilters - filter,
                        failedFilters = failed,
                        error = current.bucketSize(filter) == 0 && !current.hasAnyResults,
                        partialError = current.hasAnyResults
                    )
                }
            }
        }
    }

    private fun applyPageMerge(
        state: MusicSearchUiState,
        page: MusicSearchPage,
        isPagination: Boolean
    ): MusicSearchUiState {
        val nextSongs = if (page.filter == MusicSearchFilter.SONGS) {
            val combined = if (isPagination) state.songs + page.songs else page.songs
            SearchResultPolicy.deduplicateById(combined) { it.videoId ?: it.id }
        } else {
            state.songs
        }
        val nextAlbums = if (page.filter == MusicSearchFilter.ALBUMS) {
            val combined = if (isPagination) state.albums + page.albums else page.albums
            SearchResultPolicy.deduplicateById(combined) { it.browseId }
        } else {
            state.albums
        }
        val nextArtists = if (page.filter == MusicSearchFilter.ARTISTS) {
            val combined = if (isPagination) state.artists + page.artists else page.artists
            SearchResultPolicy.deduplicateById(combined) { it.browseId }
        } else {
            state.artists
        }
        val nextPlaylists = if (page.filter == MusicSearchFilter.PLAYLISTS) {
            val combined = if (isPagination) state.playlists + page.playlists else page.playlists
            SearchResultPolicy.deduplicateById(combined) { it.playlistId }
        } else {
            state.playlists
        }

        val addedCount = when (page.filter) {
            MusicSearchFilter.SONGS -> page.songs.size
            MusicSearchFilter.ALBUMS -> page.albums.size
            MusicSearchFilter.ARTISTS -> page.artists.size
            MusicSearchFilter.PLAYLISTS -> page.playlists.size
        }
        val nextToken = if (isPagination && addedCount == 0) null else page.continuation
        val nextContinuations = state.continuations.toMutableMap().apply {
            this[page.filter] = nextToken
        }

        return state.copy(
            songs = nextSongs,
            albums = nextAlbums,
            artists = nextArtists,
            playlists = nextPlaylists,
            continuations = nextContinuations
        )
    }

    override fun onCleared() {
        cancelSecondaryJobs()
        coordinator.cancelAll()
        super.onCleared()
    }

    companion object {
        private const val LOCAL_FILTER_THRESHOLD = 8
        private const val PREFETCH_DELAY_MS = 300L
        private val SECONDARY_PREFETCH_ORDER = listOf(
            MusicSearchFilter.ALBUMS,
            MusicSearchFilter.ARTISTS,
            MusicSearchFilter.PLAYLISTS
        )
        private const val KEY_IS_ACTIVE = "music_search_active"
        private const val KEY_QUERY = "music_search_query"
        private const val KEY_SUBMITTED_QUERY = "music_search_submitted"
        private const val KEY_SELECTED_CHIP = "music_search_chip"
    }
}
