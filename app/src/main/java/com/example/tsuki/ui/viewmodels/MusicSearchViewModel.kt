package com.example.tsuki.ui.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.data.local.SearchHistoryStore
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicAlbumItem
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.MusicMoodGenreItem
import com.example.tsuki.network.MusicPlaylistItem
import com.example.tsuki.network.MusicSearchFilter
import com.example.tsuki.network.MusicSearchResult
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
import com.example.tsuki.search.SearchSuggestionItemType
import com.example.tsuki.search.SearchTopResultRanker
import com.example.tsuki.search.SongResultRanker
import com.example.tsuki.util.ConnectivityObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
    val videos: List<MediaTrack> = emptyList(),
    val albums: List<MusicAlbumItem> = emptyList(),
    val artists: List<MusicArtistItem> = emptyList(),
    val playlists: List<MusicPlaylistItem> = emptyList(),
    val featuredPlaylists: List<MusicPlaylistItem> = emptyList(),
    val podcasts: List<MusicPlaylistItem> = emptyList(),
    val topResult: MusicSearchResult? = null,
    val didYouMean: String? = null,
    val moodsAndGenres: List<MusicMoodGenreItem> = emptyList(),
    val moodArtworks: Map<String, String> = emptyMap(),
    val isLoadingMoods: Boolean = false,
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
        get() = songs.isNotEmpty() ||
            videos.isNotEmpty() ||
            albums.isNotEmpty() ||
            artists.isNotEmpty() ||
            playlists.isNotEmpty() ||
            featuredPlaylists.isNotEmpty() ||
            podcasts.isNotEmpty() ||
            topResult != null

    val activeFilterForPagination: MusicSearchFilter
        get() = selectedChip ?: MusicSearchFilter.SONGS

    val canLoadMore: Boolean
        get() = selectedChip != null && !continuations[activeFilterForPagination].isNullOrBlank()

    fun bucketSize(filter: MusicSearchFilter): Int = when (filter) {
        MusicSearchFilter.SONGS -> songs.size
        MusicSearchFilter.VIDEOS -> videos.size
        MusicSearchFilter.ALBUMS -> albums.size
        MusicSearchFilter.ARTISTS -> artists.size
        MusicSearchFilter.PLAYLISTS -> playlists.size
        MusicSearchFilter.FEATURED_PLAYLISTS -> featuredPlaylists.size
        MusicSearchFilter.PODCASTS -> podcasts.size
    }
}

class MusicSearchViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val connectivity: ConnectivityObserver,
    private val historyStore: SearchHistoryStore,
    private val authManager: YouTubeAuthManager,
    private val innerTubeClient: TSukiInnerTubeClient,
    private val suggestClient: SearchSuggestClient,
    extractor: YouTubeExtractor,
    private val favoritesManager: FavoritesManager,
    private val localPlaylistManager: LocalPlaylistManager
) : ViewModel() {

    private val coordinator = SearchRequestCoordinator(viewModelScope)

    @Volatile
    private var authContext = SearchAuthContext()

    private val engine = MusicSearchEngine(
        DefaultMusicSearchDataSource(
            innerTubeClient = innerTubeClient,
            extractor = extractor,
            authProvider = { authContext }
        )
    )

    private var globalQuery: String? = null
    private var priorityFilterJob: Job? = null
    private var moodsLoaded = false
    private var favoriteSuggestions = emptyList<SearchSuggestion>()
    private val requestedMoodArtworkParams = mutableSetOf<String>()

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

        viewModelScope.launch {
            favoritesManager.favoritesVersion.collect {
                favoriteSuggestions = favoritesManager.getFavoriteTracks()
                    .filter { !it.isLocal }
                    .map { track ->
                        SearchSuggestion(
                            text = track.title,
                            itemType = SearchSuggestionItemType.SONG,
                            subtitle = track.artist,
                            thumbnailUrl = track.artworkUrl,
                            videoId = track.videoId ?: track.id
                        )
                    }
            }
        }
        viewModelScope.launch { localPlaylistManager.refresh() }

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
        priorityFilterJob?.cancel()
        priorityFilterJob = null
    }

    fun onOpen() {
        persistState(isActive = true)
        _uiState.update { it.copy(isActive = true) }
        loadMoodsIfNeeded()
    }

    fun loadMoodsIfNeeded() {
        if (moodsLoaded || !_uiState.value.isOnline) return
        moodsLoaded = true
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoods = true) }
            val items = try {
                innerTubeClient.fetchMoodsAndGenres(
                    visitorData = authContext.visitorData,
                    cookie = authContext.cookie
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                emptyList()
            }
            if (items.isEmpty()) {
                moodsLoaded = false
            }
            _uiState.update { it.copy(moodsAndGenres = items, isLoadingMoods = false) }
        }
    }

    fun loadMoodArtwork(params: String) {
        if (params.isBlank() || !_uiState.value.isOnline) return
        if (_uiState.value.moodArtworks.containsKey(params)) return
        if (!requestedMoodArtworkParams.add(params)) return
        viewModelScope.launch {
            val url = try {
                innerTubeClient.fetchMoodCategoryArtwork(
                    params = params,
                    visitorData = authContext.visitorData,
                    cookie = authContext.cookie
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (!url.isNullOrBlank()) {
                _uiState.update { state ->
                    state.copy(moodArtworks = state.moodArtworks + (params to url))
                }
            }
        }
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
                videos = emptyList(),
                albums = emptyList(),
                artists = emptyList(),
                playlists = emptyList(),
                featuredPlaylists = emptyList(),
                podcasts = emptyList(),
                topResult = null,
                didYouMean = null,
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
                videos = if (!canSuggest) emptyList() else state.videos,
                albums = if (!canSuggest) emptyList() else state.albums,
                artists = if (!canSuggest) emptyList() else state.artists,
                playlists = if (!canSuggest) emptyList() else state.playlists,
                featuredPlaylists = if (!canSuggest) emptyList() else state.featuredPlaylists,
                podcasts = if (!canSuggest) emptyList() else state.podcasts,
                topResult = if (!canSuggest) null else state.topResult,
                didYouMean = if (!canSuggest) null else state.didYouMean,
                continuations = if (!canSuggest) emptyMap() else state.continuations,
                loadedFilters = if (!canSuggest) emptySet() else state.loadedFilters,
                failedFilters = if (!canSuggest) emptySet() else state.failedFilters,
                suggestions = if (!canSuggest) {
                    emptyList()
                } else {
                    mergedSuggestions(normalized, state.history, suggestClient.cachedMusic(normalized).orEmpty())
                },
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
            onResult = { _, list -> showSuggestionsFor(normalized, list) },
            onFallback = { q -> showSuggestionsFor(q, emptyList()) }
        )
    }

    fun onFillQueryFromSuggestion(text: String) = onQueryChange(text)

    private fun showSuggestionsFor(query: String, remote: List<SearchSuggestion>) {
        _uiState.update { state ->
            if (SearchQueryPolicy.normalize(state.query) == query && state.showSuggestions) {
                state.copy(
                    suggestions = mergedSuggestions(query, state.history, remote),
                    isLoadingSuggestions = false
                )
            } else {
                state
            }
        }
    }

    private fun mergedSuggestions(
        query: String,
        history: List<String>,
        remote: List<SearchSuggestion>
    ): List<SearchSuggestion> {
        val playlists = localPlaylistManager.playlists.value.map {
            SearchSuggestion(text = it.name, itemType = SearchSuggestionItemType.PLAYLIST)
        }
        return SearchQueryPolicy.mergeSuggestions(query, playlists + favoriteSuggestions, history, remote)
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
            if (globalQuery != activeQuery) executeSearch(rawQuery = activeQuery, saveToHistory = false)
            return
        }

        val alreadyLoaded = chip in _uiState.value.loadedFilters && chip !in _uiState.value.failedFilters
        if (alreadyLoaded) return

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

        val isGlobal = _uiState.value.selectedChip == null
        val initialFilter = _uiState.value.selectedChip ?: MusicSearchFilter.SONGS
        globalQuery = null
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
                        videos = emptyList(),
                        albums = emptyList(),
                        artists = emptyList(),
                        playlists = emptyList(),
                        featuredPlaylists = emptyList(),
                        podcasts = emptyList(),
                        topResult = null,
                        didYouMean = null,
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
                if (isGlobal) {
                    engine.searchGlobal(q)
                } else {
                    engine.searchPage(query = q, filter = initialFilter, continuation = null)
                }
            },
            onSuccess = { _, q, page ->
                if (page.isGlobal) globalQuery = q
                _uiState.update { current ->
                    val merged = if (page.isGlobal) {
                        applyGlobalPage(current, q, page)
                    } else {
                        applyPageMerge(current, page, isPagination = false)
                    }
                    merged.copy(
                        isSearching = false,
                        loadingFilters = current.loadingFilters - initialFilter,
                        loadedFilters = if (page.isGlobal) current.loadedFilters else current.loadedFilters + initialFilter,
                        failedFilters = current.failedFilters - initialFilter,
                        error = false,
                        hasSearched = true,
                        isFallback = page.isFallback
                    )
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

    private fun applyGlobalPage(
        state: MusicSearchUiState,
        query: String,
        page: MusicSearchPage
    ): MusicSearchUiState {
        fun <T> pick(filter: MusicSearchFilter, current: List<T>, global: List<T>) =
            if (filter in state.loadedFilters) current else global

        val songs = pick(MusicSearchFilter.SONGS, state.songs, page.songs)
        val albums = pick(MusicSearchFilter.ALBUMS, state.albums, page.albums)
        val artists = pick(MusicSearchFilter.ARTISTS, state.artists, page.artists)
        val playlists = pick(MusicSearchFilter.PLAYLISTS, state.playlists, page.playlists)
        return state.copy(
            songs = songs,
            videos = pick(MusicSearchFilter.VIDEOS, state.videos, page.videos),
            albums = albums,
            artists = artists,
            playlists = playlists,
            topResult = SearchTopResultRanker.resolveTopResult(query, page.topResult, artists, songs, albums, playlists),
            didYouMean = page.didYouMean
        )
    }

    private fun applyPageMerge(
        state: MusicSearchUiState,
        page: MusicSearchPage,
        isPagination: Boolean
    ): MusicSearchUiState {
        val nextSongs = if (page.filter == MusicSearchFilter.SONGS) {
            val combined = if (isPagination) state.songs + page.songs else page.songs
            SongResultRanker.collapse(SearchResultPolicy.deduplicateById(combined) { it.videoId ?: it.id })
        } else {
            state.songs
        }
        val nextVideos = if (page.filter == MusicSearchFilter.VIDEOS) {
            val combined = if (isPagination) state.videos + page.videos else page.videos
            SearchResultPolicy.deduplicateById(combined) { it.videoId ?: it.id }
        } else {
            state.videos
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
        val nextFeaturedPlaylists = if (page.filter == MusicSearchFilter.FEATURED_PLAYLISTS) {
            val combined = if (isPagination) state.featuredPlaylists + page.featuredPlaylists else page.featuredPlaylists
            SearchResultPolicy.deduplicateById(combined) { it.playlistId }
        } else {
            state.featuredPlaylists
        }
        val nextPodcasts = if (page.filter == MusicSearchFilter.PODCASTS) {
            val combined = if (isPagination) state.podcasts + page.podcasts else page.podcasts
            SearchResultPolicy.deduplicateById(combined) { it.playlistId }
        } else {
            state.podcasts
        }

        val addedCount = when (page.filter) {
            MusicSearchFilter.SONGS -> page.songs.size
            MusicSearchFilter.VIDEOS -> page.videos.size
            MusicSearchFilter.ALBUMS -> page.albums.size
            MusicSearchFilter.ARTISTS -> page.artists.size
            MusicSearchFilter.PLAYLISTS -> page.playlists.size
            MusicSearchFilter.FEATURED_PLAYLISTS -> page.featuredPlaylists.size
            MusicSearchFilter.PODCASTS -> page.podcasts.size
        }
        val nextToken = if (isPagination && addedCount == 0) null else page.continuation
        val nextContinuations = state.continuations.toMutableMap().apply {
            this[page.filter] = nextToken
        }
        val nextTopResult = if (!isPagination && state.topResult == null) page.topResult else state.topResult

        return state.copy(
            songs = nextSongs,
            videos = nextVideos,
            albums = nextAlbums,
            artists = nextArtists,
            playlists = nextPlaylists,
            featuredPlaylists = nextFeaturedPlaylists,
            podcasts = nextPodcasts,
            topResult = nextTopResult,
            continuations = nextContinuations
        )
    }

    override fun onCleared() {
        cancelSecondaryJobs()
        coordinator.cancelAll()
        super.onCleared()
    }

    companion object {
        private const val KEY_IS_ACTIVE = "music_search_active"
        private const val KEY_QUERY = "music_search_query"
        private const val KEY_SUBMITTED_QUERY = "music_search_submitted"
        private const val KEY_SELECTED_CHIP = "music_search_chip"
    }
}
