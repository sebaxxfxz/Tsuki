package com.example.tsuki.search

import com.example.tsuki.network.SearchResultPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SearchRequestCoordinator(
    private val scope: CoroutineScope,
    private val suggestDebounceMs: Long = 200L
) {
    private var searchRequestId: Long = 0L
    private var suggestRequestId: Long = 0L
    private var activeSearchQuery: String = ""
    private var searchJob: Job? = null
    private var suggestJob: Job? = null
    private var paginationJob: Job? = null

    val currentSearchRequestId: Long
        get() = searchRequestId

    fun isLatestSearch(requestId: Long, query: String): Boolean =
        SearchResultPolicy.isLatestRequest(
            requestId = requestId,
            latestRequestId = searchRequestId,
            requestedQuery = query,
            currentQuery = activeSearchQuery
        )

    fun cancelSuggestions() {
        suggestJob?.cancel()
        suggestJob = null
        suggestRequestId += 1L
    }

    fun cancelSearch() {
        searchJob?.cancel()
        searchJob = null
        paginationJob?.cancel()
        paginationJob = null
        searchRequestId += 1L
        activeSearchQuery = ""
    }

    fun cancelPagination() {
        paginationJob?.cancel()
        paginationJob = null
    }

    fun cancelAll() {
        cancelSuggestions()
        cancelSearch()
    }

    fun scheduleSuggestions(
        rawQuery: String,
        isOnline: Boolean,
        fetcher: suspend (String) -> List<SearchSuggestion>,
        onLoading: (Boolean) -> Unit,
        onResult: (String, List<SearchSuggestion>) -> Unit,
        onFallback: (String) -> Unit
    ) {
        cancelSuggestions()
        val normalized = SearchQueryPolicy.normalize(rawQuery)
        if (!SearchQueryPolicy.canSearch(normalized)) {
            onLoading(false)
            return
        }
        if (!isOnline) {
            onLoading(false)
            onFallback(normalized)
            return
        }
        val requestId = suggestRequestId
        onLoading(true)
        suggestJob = scope.launch {
            if (suggestDebounceMs > 0L) {
                delay(suggestDebounceMs)
            }
            if (requestId != suggestRequestId) return@launch
            try {
                val results = fetcher(normalized)
                if (requestId != suggestRequestId) return@launch
                onLoading(false)
                if (results.isNotEmpty()) {
                    onResult(normalized, results)
                } else {
                    onFallback(normalized)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (requestId != suggestRequestId) return@launch
                onLoading(false)
                onFallback(normalized)
            }
        }
    }

    fun <T> submitSearch(
        rawQuery: String,
        isOnline: Boolean,
        onShortQuery: () -> Unit = {},
        onOffline: (String) -> Unit,
        onStart: (Long, String) -> Unit,
        fetcher: suspend (String) -> T,
        onSuccess: (Long, String, T) -> Unit,
        onError: (Long, String, Throwable) -> Unit
    ): Long? {
        cancelSuggestions()
        searchJob?.cancel()
        searchJob = null
        paginationJob?.cancel()
        paginationJob = null

        val normalized = SearchQueryPolicy.normalize(rawQuery)
        if (!SearchQueryPolicy.canSearch(normalized)) {
            searchRequestId += 1L
            activeSearchQuery = ""
            onShortQuery()
            return null
        }
        if (!isOnline) {
            searchRequestId += 1L
            activeSearchQuery = normalized
            onOffline(normalized)
            return null
        }

        searchRequestId += 1L
        val requestId = searchRequestId
        activeSearchQuery = normalized
        onStart(requestId, normalized)
        searchJob = scope.launch {
            try {
                val result = fetcher(normalized)
                if (!isLatestSearch(requestId, normalized)) return@launch
                onSuccess(requestId, normalized, result)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (!isLatestSearch(requestId, normalized)) return@launch
                onError(requestId, normalized, t)
            }
        }
        return requestId
    }

    fun <T> loadMore(
        isOnline: Boolean,
        onStart: () -> Unit,
        fetcher: suspend () -> T,
        onSuccess: (T) -> Unit,
        onError: (Throwable) -> Unit
    ): Boolean {
        if (!isOnline) return false
        if (paginationJob?.isActive == true) return false
        val capturedRequestId = searchRequestId
        val capturedQuery = activeSearchQuery
        if (capturedQuery.isEmpty()) return false
        onStart()
        paginationJob = scope.launch {
            try {
                val result = fetcher()
                if (!isLatestSearch(capturedRequestId, capturedQuery)) return@launch
                onSuccess(result)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (!isLatestSearch(capturedRequestId, capturedQuery)) return@launch
                onError(t)
            }
        }
        return true
    }
}
