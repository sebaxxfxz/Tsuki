package com.example.tsuki.search

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.YouTubeExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.Page
import java.util.concurrent.atomic.AtomicInteger

class SearchRequestCoordinatorTest {

    @Test
    fun submitCancelsPreviousAndDiscardsStaleResponse() = runBlocking {
        val coordinator = SearchRequestCoordinator(this, suggestDebounceMs = 0L)
        val firstGate = CompletableDeferred<Unit>()
        val delivered = mutableListOf<String>()
        val errors = mutableListOf<Throwable>()

        coordinator.submitSearch(
            rawQuery = "first query",
            isOnline = true,
            onOffline = {},
            onStart = { _, _ -> },
            fetcher = {
                firstGate.await()
                "first"
            },
            onSuccess = { _, _, res -> delivered.add(res) },
            onError = { _, _, t -> errors.add(t) }
        )

        coordinator.submitSearch(
            rawQuery = "second query",
            isOnline = true,
            onOffline = {},
            onStart = { _, _ -> },
            fetcher = { "second" },
            onSuccess = { _, _, res -> delivered.add(res) },
            onError = { _, _, t -> errors.add(t) }
        )

        firstGate.complete(Unit)
        delay(50L)

        assertEquals(listOf("second"), delivered)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun offlineDoesNotLaunchJob() = runBlocking {
        val coordinator = SearchRequestCoordinator(this, suggestDebounceMs = 0L)
        val fetcherCalls = AtomicInteger(0)
        var offlineCalled = false

        coordinator.submitSearch(
            rawQuery = "daft punk",
            isOnline = false,
            onOffline = { offlineCalled = true },
            onStart = { _, _ -> },
            fetcher = {
                fetcherCalls.incrementAndGet()
                "ok"
            },
            onSuccess = { _, _, _ -> },
            onError = { _, _, _ -> }
        )

        delay(20L)
        assertTrue(offlineCalled)
        assertEquals(0, fetcherCalls.get())
    }

    @Test
    fun cancellationIsNotReportedAsError() = runBlocking {
        val coordinator = SearchRequestCoordinator(this, suggestDebounceMs = 0L)
        var errorCalled = false

        coordinator.submitSearch(
            rawQuery = "radiohead",
            isOnline = true,
            onOffline = {},
            onStart = { _, _ -> },
            fetcher = {
                delay(200L)
                "ok"
            },
            onSuccess = { _, _, _ -> },
            onError = { _, _, _ -> errorCalled = true }
        )

        delay(20L)
        coordinator.cancelSearch()
        delay(30L)
        assertFalse(errorCalled)
    }

    @Test
    fun videoSearchEngineUsesSingleInnerTubeRequestForFirstPage() = runBlocking {
        val innerTubeCalls = AtomicInteger(0)
        val newPipeCalls = AtomicInteger(0)
        val fakeDataSource = object : VideoSearchDataSource {
            override suspend fun searchInnerTube(
                query: String,
                params: String?,
                continuation: String?
            ): VideoSearchPage {
                innerTubeCalls.incrementAndGet()
                return VideoSearchPage(
                    items = listOf(VideoSearchItem.Video(MediaTrack(id = "v1", title = "Song", artist = "Artist", videoId = "v1"))),
                    continuation = "tok1"
                )
            }

            override suspend fun searchNewPipeFallback(
                query: String,
                typeFilter: VideoSearchType,
                nextPage: Page?
            ): YouTubeExtractor.NewPipeSearchPage {
                newPipeCalls.incrementAndGet()
                return YouTubeExtractor.NewPipeSearchPage(emptyList(), null)
            }
        }

        val engine = VideoSearchEngine(fakeDataSource)
        val page = engine.searchFirstPage("daft punk", VideoSearchFilters())

        assertEquals(1, innerTubeCalls.get())
        assertEquals(0, newPipeCalls.get())
        assertEquals(1, page.items.size)
        assertEquals("tok1", page.continuation)
    }

    @Test
    fun videoSearchEngineUsesSingleNewPipeFallbackWhenInnerTubeFailsWithoutSecondaryFilters() = runBlocking {
        val innerTubeCalls = AtomicInteger(0)
        val newPipeCalls = AtomicInteger(0)
        val fakeDataSource = object : VideoSearchDataSource {
            override suspend fun searchInnerTube(
                query: String,
                params: String?,
                continuation: String?
            ): VideoSearchPage {
                innerTubeCalls.incrementAndGet()
                throw IllegalStateException("network error")
            }

            override suspend fun searchNewPipeFallback(
                query: String,
                typeFilter: VideoSearchType,
                nextPage: Page?
            ): YouTubeExtractor.NewPipeSearchPage {
                newPipeCalls.incrementAndGet()
                return YouTubeExtractor.NewPipeSearchPage(
                    items = listOf(VideoSearchItem.Video(MediaTrack(id = "v2", title = "Fallback", artist = "Artist", videoId = "v2"))),
                    nextPage = null
                )
            }
        }

        val engine = VideoSearchEngine(fakeDataSource)
        val page = engine.searchFirstPage("daft punk", VideoSearchFilters())

        assertEquals(1, innerTubeCalls.get())
        assertEquals(1, newPipeCalls.get())
        assertTrue(page.isNewPipeFallback)
        assertEquals(1, page.items.size)
    }

    @Test
    fun videoSearchEngineDoesNotFallbackWhenSecondaryFiltersActive() = runBlocking {
        val newPipeCalls = AtomicInteger(0)
        val fakeDataSource = object : VideoSearchDataSource {
            override suspend fun searchInnerTube(
                query: String,
                params: String?,
                continuation: String?
            ): VideoSearchPage {
                throw IllegalStateException("fail")
            }

            override suspend fun searchNewPipeFallback(
                query: String,
                typeFilter: VideoSearchType,
                nextPage: Page?
            ): YouTubeExtractor.NewPipeSearchPage {
                newPipeCalls.incrementAndGet()
                return YouTubeExtractor.NewPipeSearchPage(emptyList(), null)
            }
        }

        val engine = VideoSearchEngine(fakeDataSource)
        var threw = false
        try {
            engine.searchFirstPage("daft punk", VideoSearchFilters(date = VideoDateFilter.TODAY))
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue(threw)
        assertEquals(0, newPipeCalls.get())
    }
}
