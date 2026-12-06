package com.example.tsuki.ui.viewmodels

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.data.local.SearchHistoryStore
import com.example.tsuki.network.SearchResultPolicy
import com.example.tsuki.network.TSukiContentLocale
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.search.DefaultVideoSearchDataSource
import com.example.tsuki.search.SearchAuthContext
import com.example.tsuki.search.SearchQueryPolicy
import com.example.tsuki.search.SearchRequestCoordinator
import com.example.tsuki.search.SearchSuggestClient
import com.example.tsuki.search.SearchSuggestion
import com.example.tsuki.search.VideoDateFilter
import com.example.tsuki.search.VideoDurationFilter
import com.example.tsuki.search.VideoOrder
import com.example.tsuki.search.VideoSearchEngine
import com.example.tsuki.search.VideoSearchFilters
import com.example.tsuki.search.VideoSearchItem
import com.example.tsuki.search.VideoSearchType
import com.example.tsuki.util.ConnectivityObserver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class VideoSearchUiState(
    val isActive: Boolean = false,
    val query: String = "",
    val submittedQuery: String = "",
    val filters: VideoSearchFilters = VideoSearchFilters(),
    val isOnline: Boolean = true,
    val suggestions: List<SearchSuggestion> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val history: List<String> = emptyList(),
    val items: List<VideoSearchItem> = emptyList(),
    val didYouMean: String? = null,
    val continuation: String? = null,
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: Boolean = false,
    val loadMoreError: Boolean = false,
    val hasSearched: Boolean = false,
    val isFallback: Boolean = false,
    val showSuggestions: Boolean = false
) {
    val channels: List<VideoSearchItem.Channel>
        get() = items.filterIsInstance<VideoSearchItem.Channel>()

    val videos: List<VideoSearchItem.Video>
        get() = items.filterIsInstance<VideoSearchItem.Video>()

    val playlists: List<VideoSearchItem.Playlist>
        get() = items.filterIsInstance<VideoSearchItem.Playlist>()
}

class VideoSearchViewModel(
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

    private val engine = VideoSearchEngine(
        DefaultVideoSearchDataSource(
            innerTubeClient = innerTubeClient,
            extractor = YouTubeExtractor(),
            authProvider = { authContext }
        )
    )

    private val _uiState = MutableStateFlow(restoreInitialState())
    val uiState: StateFlow<VideoSearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            connectivity.networkStatus.collect { online ->
                _uiState.update { it.copy(isOnline = online) }
                if (!online) {
                    coordinator.cancelAll()
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            isLoadingMore = false,
                            isLoadingSuggestions = false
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
            executeSearch(
                rawQuery = initial.submittedQuery,
                filters = initial.filters,
                saveToHistory = false
            )
        }
    }

    private fun restoreInitialState(): VideoSearchUiState {
        val isActive = savedStateHandle.get<Boolean>(KEY_IS_ACTIVE) ?: false
        val query = savedStateHandle.get<String>(KEY_QUERY).orEmpty()
        val submitted = savedStateHandle.get<String>(KEY_SUBMITTED_QUERY).orEmpty()
        val type = savedStateHandle.get<String>(KEY_FILTER_TYPE)
            ?.let { runCatching { VideoSearchType.valueOf(it) }.getOrNull() }
            ?: VideoSearchType.ALL
        val date = savedStateHandle.get<String>(KEY_FILTER_DATE)
            ?.let { runCatching { VideoDateFilter.valueOf(it) }.getOrNull() }
        val duration = savedStateHandle.get<String>(KEY_FILTER_DURATION)
            ?.let { runCatching { VideoDurationFilter.valueOf(it) }.getOrNull() }
        val order = savedStateHandle.get<String>(KEY_FILTER_ORDER)
            ?.let { runCatching { VideoOrder.valueOf(it) }.getOrNull() }
            ?: VideoOrder.RELEVANCE
        return VideoSearchUiState(
            isActive = isActive,
            query = query,
            submittedQuery = submitted,
            filters = VideoSearchFilters(type = type, date = date, duration = duration, order = order),
            isOnline = connectivity.isCurrentlyOnline()
        )
    }

    private fun persistState(
        isActive: Boolean = _uiState.value.isActive,
        query: String = _uiState.value.query,
        submittedQuery: String = _uiState.value.submittedQuery,
        filters: VideoSearchFilters = _uiState.value.filters
    ) {
        savedStateHandle[KEY_IS_ACTIVE] = isActive
        savedStateHandle[KEY_QUERY] = query
        savedStateHandle[KEY_SUBMITTED_QUERY] = submittedQuery
        savedStateHandle[KEY_FILTER_TYPE] = filters.type.name
        savedStateHandle[KEY_FILTER_DATE] = filters.date?.name
        savedStateHandle[KEY_FILTER_DURATION] = filters.duration?.name
        savedStateHandle[KEY_FILTER_ORDER] = filters.order.name
    }

    fun onOpen() {
        persistState(isActive = true)
        _uiState.update { it.copy(isActive = true) }
    }

    fun onClose() {
        coordinator.cancelAll()
        engine.clearSessionTokens()
        val clearedFilters = VideoSearchFilters()
        persistState(
            isActive = false,
            query = "",
            submittedQuery = "",
            filters = clearedFilters
        )
        _uiState.update {
            it.copy(
                isActive = false,
                query = "",
                submittedQuery = "",
                filters = clearedFilters,
                suggestions = emptyList(),
                isLoadingSuggestions = false,
                items = emptyList(),
                didYouMean = null,
                continuation = null,
                isSearching = false,
                isLoadingMore = false,
                error = false,
                loadMoreError = false,
                hasSearched = false,
                isFallback = false,
                showSuggestions = false
            )
        }
    }

    fun onQueryChange(newQuery: String) {
        coordinator.cancelSearch()
        val normalized = SearchQueryPolicy.normalize(newQuery)
        val canSuggest = SearchQueryPolicy.canSearch(normalized)
        persistState(query = newQuery, submittedQuery = if (canSuggest) _uiState.value.submittedQuery else "")
        _uiState.update { state ->
            state.copy(
                query = newQuery,
                submittedQuery = if (canSuggest) state.submittedQuery else "",
                isSearching = false,
                isLoadingMore = false,
                error = false,
                loadMoreError = false,
                hasSearched = if (!canSuggest) false else false,
                items = if (!canSuggest) emptyList() else state.items,
                continuation = if (!canSuggest) null else state.continuation,
                didYouMean = if (!canSuggest) null else state.didYouMean,
                suggestions = if (!canSuggest) emptyList() else state.suggestions,
                showSuggestions = canSuggest
            )
        }
        if (!canSuggest) {
            coordinator.cancelSuggestions()
            return
        }
        val isOnline = _uiState.value.isOnline
        coordinator.scheduleSuggestions(
            rawQuery = newQuery,
            isOnline = isOnline,
            fetcher = { q -> suggestClient.suggestVideo(q, TSukiContentLocale.hl()) },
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
                it.copy(
                    query = rawQuery,
                    showSuggestions = false,
                    suggestions = emptyList()
                )
            }
            return
        }
        executeSearch(
            rawQuery = normalized,
            filters = _uiState.value.filters,
            saveToHistory = true
        )
    }

    fun onSuggestionClick(text: String) {
        executeSearch(
            rawQuery = text,
            filters = _uiState.value.filters,
            saveToHistory = true
        )
    }

    fun onHistoryClick(text: String) {
        executeSearch(
            rawQuery = text,
            filters = _uiState.value.filters,
            saveToHistory = true
        )
    }

    fun onDidYouMeanClick(text: String) {
        executeSearch(
            rawQuery = text,
            filters = _uiState.value.filters,
            saveToHistory = true
        )
    }

    fun onTypeChange(type: VideoSearchType) {
        val current = _uiState.value.filters
        if (current.type == type) return
        val updated = current.copy(type = type)
        applyFilters(updated)
    }

    fun onFiltersChange(filters: VideoSearchFilters) {
        if (_uiState.value.filters == filters) return
        applyFilters(filters)
    }

    fun onClearFilters() {
        val cleared = VideoSearchFilters(type = _uiState.value.filters.type)
        if (_uiState.value.filters == cleared) return
        applyFilters(cleared)
    }

    private fun applyFilters(filters: VideoSearchFilters) {
        persistState(filters = filters)
        _uiState.update {
            it.copy(
                filters = filters,
                items = emptyList(),
                continuation = null,
                didYouMean = null,
                loadMoreError = false
            )
        }
        val activeQuery = _uiState.value.submittedQuery.ifBlank { _uiState.value.query }
        if (SearchQueryPolicy.canSearch(activeQuery) && _uiState.value.hasSearched) {
            executeSearch(
                rawQuery = activeQuery,
                filters = filters,
                saveToHistory = false
            )
        }
    }

    fun onRetry() {
        val activeQuery = _uiState.value.submittedQuery.ifBlank { _uiState.value.query }
        if (!SearchQueryPolicy.canSearch(activeQuery)) return
        executeSearch(
            rawQuery = activeQuery,
            filters = _uiState.value.filters,
            saveToHistory = false
        )
    }

    fun onLoadMore() {
        val state = _uiState.value
        val token = state.continuation ?: return
        if (state.isSearching || state.isLoadingMore || !state.isOnline) return
        coordinator.loadMore(
            isOnline = state.isOnline,
            onStart = {
                _uiState.update { it.copy(isLoadingMore = true, loadMoreError = false) }
            },
            fetcher = { engine.loadNextPage(token) },
            onSuccess = { page ->
                _uiState.update { current ->
                    val merged = SearchResultPolicy.deduplicateById(
                        current.items + page.items
                    ) { it.stableKey }
                    val nextToken = if (page.items.isEmpty()) null else page.continuation
                    current.copy(
                        items = merged,
                        continuation = nextToken,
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
        viewModelScope.launch {
            historyStore.remove(query)
        }
    }

    fun onClearHistory() {
        viewModelScope.launch {
            historyStore.clear()
        }
    }

    private fun executeSearch(
        rawQuery: String,
        filters: VideoSearchFilters,
        saveToHistory: Boolean
    ) {
        val normalized = SearchQueryPolicy.normalize(rawQuery)
        if (!SearchQueryPolicy.canSearch(normalized)) return

        persistState(query = normalized, submittedQuery = normalized, filters = filters)

        if (saveToHistory) {
            SearchQueryPolicy.sanitizeHistoryEntry(normalized)?.let { entry ->
                viewModelScope.launch { historyStore.add(entry) }
            }
        }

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
                        showSuggestions = false,
                        suggestions = emptyList(),
                        error = false,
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
                        showSuggestions = false,
                        suggestions = emptyList(),
                        items = emptyList(),
                        didYouMean = null,
                        continuation = null,
                        error = false,
                        loadMoreError = false,
                        hasSearched = true,
                        isFallback = false
                    )
                }
            },
            fetcher = { q -> engine.searchFirstPage(q, filters) },
            onSuccess = { _, _, page ->
                _uiState.update {
                    it.copy(
                        items = page.items,
                        continuation = page.continuation,
                        didYouMean = page.didYouMean?.takeIf { d ->
                            !d.equals(normalized, ignoreCase = true)
                        },
                        isSearching = false,
                        error = false,
                        hasSearched = true,
                        isFallback = page.isNewPipeFallback
                    )
                }
            },
            onError = { _, _, _ ->
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        error = true,
                        hasSearched = true
                    )
                }
            }
        )
    }

    override fun onCleared() {
        coordinator.cancelAll()
        engine.clearSessionTokens()
        super.onCleared()
    }

    companion object {
        private const val KEY_IS_ACTIVE = "video_search_active"
        private const val KEY_QUERY = "video_search_query"
        private const val KEY_SUBMITTED_QUERY = "video_search_submitted"
        private const val KEY_FILTER_TYPE = "video_search_type"
        private const val KEY_FILTER_DATE = "video_search_date"
        private const val KEY_FILTER_DURATION = "video_search_duration"
        private const val KEY_FILTER_ORDER = "video_search_order"
    }
}
