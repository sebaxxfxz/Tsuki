package com.example.tsuki.search

import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.YouTubeExtractor
import kotlinx.coroutines.CancellationException
import org.schabi.newpipe.extractor.Page
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

data class SearchAuthContext(
    val visitorData: String? = null,
    val cookie: String? = null,
    val dataSyncId: String? = null
)

interface VideoSearchDataSource {
    suspend fun searchInnerTube(
        query: String,
        params: String?,
        continuation: String?
    ): VideoSearchPage

    suspend fun searchNewPipeFallback(
        query: String,
        typeFilter: VideoSearchType,
        nextPage: Page?
    ): YouTubeExtractor.NewPipeSearchPage
}

class DefaultVideoSearchDataSource(
    private val innerTubeClient: TSukiInnerTubeClient = (com.example.tsuki.di.koinGetOrNull<TSukiInnerTubeClient>() ?: TSukiInnerTubeClient()),
    private val extractor: YouTubeExtractor = YouTubeExtractor(),
    private val authProvider: () -> SearchAuthContext = { SearchAuthContext() }
) : VideoSearchDataSource {

    override suspend fun searchInnerTube(
        query: String,
        params: String?,
        continuation: String?
    ): VideoSearchPage {
        val auth = authProvider()
        return innerTubeClient.searchVideosWeb(
            query = query,
            params = params,
            continuation = continuation,
            visitorData = auth.visitorData,
            cookie = auth.cookie,
            dataSyncId = auth.dataSyncId
        )
    }

    override suspend fun searchNewPipeFallback(
        query: String,
        typeFilter: VideoSearchType,
        nextPage: Page?
    ): YouTubeExtractor.NewPipeSearchPage {
        return extractor.searchAll(
            query = query,
            typeFilter = typeFilter,
            nextPage = nextPage
        )
    }
}

class VideoSearchEngine(
    private val dataSource: VideoSearchDataSource
) {
    private val fallbackPages = ConcurrentHashMap<String, FallbackPaginationState>()
    private val tokenCounter = AtomicLong(0L)

    private data class FallbackPaginationState(
        val query: String,
        val typeFilter: VideoSearchType,
        val page: Page
    )

    fun clearSessionTokens() {
        fallbackPages.clear()
    }

    suspend fun searchFirstPage(
        query: String,
        filters: VideoSearchFilters
    ): VideoSearchPage {
        fallbackPages.clear()
        val normalized = SearchQueryPolicy.normalize(query)
        if (!SearchQueryPolicy.canSearch(normalized)) {
            return VideoSearchPage(emptyList(), null)
        }
        val params = YouTubeSearchParams.encode(filters)
        var primaryError: Throwable? = null
        val primaryPage = try {
            dataSource.searchInnerTube(
                query = normalized,
                params = params,
                continuation = null
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            primaryError = t
            null
        }

        if (primaryPage != null && primaryPage.items.isNotEmpty()) {
            return primaryPage
        }

        if (filters.hasSecondaryFilters) {
            if (primaryError != null) throw primaryError
            return primaryPage ?: VideoSearchPage(emptyList(), null)
        }

        val fallback = try {
            dataSource.searchNewPipeFallback(
                query = normalized,
                typeFilter = filters.type,
                nextPage = null
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (primaryError != null) throw primaryError
            throw t
        }

        val token = fallback.nextPage?.let { page ->
            val id = "$NEWPIPE_TOKEN_PREFIX${tokenCounter.incrementAndGet()}"
            fallbackPages[id] = FallbackPaginationState(normalized, filters.type, page)
            id
        }
        return VideoSearchPage(
            items = fallback.items,
            continuation = token,
            didYouMean = fallback.didYouMean ?: primaryPage?.didYouMean,
            isNewPipeFallback = true
        )
    }

    suspend fun loadNextPage(continuation: String): VideoSearchPage {
        if (continuation.startsWith(NEWPIPE_TOKEN_PREFIX)) {
            val state = fallbackPages.remove(continuation)
                ?: return VideoSearchPage(emptyList(), null, isNewPipeFallback = true)
            val fallback = dataSource.searchNewPipeFallback(
                query = state.query,
                typeFilter = state.typeFilter,
                nextPage = state.page
            )
            val nextToken = fallback.nextPage?.let { page ->
                val id = "$NEWPIPE_TOKEN_PREFIX${tokenCounter.incrementAndGet()}"
                fallbackPages[id] = FallbackPaginationState(state.query, state.typeFilter, page)
                id
            }
            return VideoSearchPage(
                items = fallback.items,
                continuation = nextToken,
                isNewPipeFallback = true
            )
        }
        return dataSource.searchInnerTube(
            query = "",
            params = null,
            continuation = continuation
        )
    }

    companion object {
        private const val NEWPIPE_TOKEN_PREFIX = "np_cont:"
    }
}
