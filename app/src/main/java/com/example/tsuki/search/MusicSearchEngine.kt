package com.example.tsuki.search

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.MusicSearchFilter
import com.example.tsuki.network.SearchResultPolicy
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.YouTubeExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

interface MusicSearchDataSource {
    suspend fun searchMusicInnerTube(
        query: String,
        filter: MusicSearchFilter,
        continuation: String?
    ): MusicSearchPage

    suspend fun searchMusicFallback(query: String): List<MediaTrack>

    suspend fun searchMusicGlobal(query: String): MusicSearchPage =
        searchMusicInnerTube(query, MusicSearchFilter.SONGS, null)
}

class DefaultMusicSearchDataSource(
    private val innerTubeClient: TSukiInnerTubeClient = (com.example.tsuki.di.koinGetOrNull<TSukiInnerTubeClient>() ?: TSukiInnerTubeClient()),
    private val extractor: YouTubeExtractor = YouTubeExtractor(),
    private val authProvider: () -> SearchAuthContext = { SearchAuthContext() }
) : MusicSearchDataSource {

    override suspend fun searchMusicInnerTube(
        query: String,
        filter: MusicSearchFilter,
        continuation: String?
    ): MusicSearchPage {
        val auth = authProvider()
        return innerTubeClient.searchMusicPage(
            query = query,
            filter = filter,
            continuation = continuation,
            visitorData = auth.visitorData,
            cookie = auth.cookie
        )
    }

    override suspend fun searchMusicGlobal(query: String): MusicSearchPage {
        val auth = authProvider()
        return innerTubeClient.searchMusicGlobal(query, auth.visitorData, auth.cookie)
    }

    override suspend fun searchMusicFallback(query: String): List<MediaTrack> {
        return withTimeoutOrNull(5_000L) {
            extractor.searchMusic(query)
        }.orEmpty()
    }
}

class MusicSearchEngine(
    private val dataSource: MusicSearchDataSource
) {
    suspend fun searchGlobal(query: String): MusicSearchPage {
        val normalized = SearchQueryPolicy.normalize(query)
        val page = try {
            dataSource.searchMusicGlobal(normalized)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        if (page != null && !page.isEmpty) return page
        return searchPage(query = normalized, filter = MusicSearchFilter.SONGS)
    }

    suspend fun searchPage(
        query: String,
        filter: MusicSearchFilter,
        continuation: String? = null
    ): MusicSearchPage {
        val normalized = SearchQueryPolicy.normalize(query)
        if (continuation.isNullOrBlank() && !SearchQueryPolicy.canSearch(normalized)) {
            return MusicSearchPage(filter = filter)
        }

        var primaryError: Throwable? = null
        val page = try {
            dataSource.searchMusicInnerTube(
                query = normalized,
                filter = filter,
                continuation = continuation
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            primaryError = t
            null
        }

        if (page != null && (!page.isEmpty || filter != MusicSearchFilter.SONGS || !continuation.isNullOrBlank())) {
            return page
        }

        if (filter == MusicSearchFilter.SONGS && continuation.isNullOrBlank()) {
            val fallbackSongs = try {
                SearchResultPolicy.deduplicateById(
                    dataSource.searchMusicFallback(normalized)
                ) { it.videoId ?: it.id }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                emptyList()
            }
            if (fallbackSongs.isNotEmpty()) {
                return MusicSearchPage(
                    filter = MusicSearchFilter.SONGS,
                    songs = fallbackSongs,
                    continuation = null,
                    isFallback = true
                )
            }
        }

        if (primaryError != null) throw primaryError
        return page ?: MusicSearchPage(filter = filter)
    }
}
