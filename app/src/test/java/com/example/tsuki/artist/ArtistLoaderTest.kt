package com.example.tsuki.artist

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.ArtistCache
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistLoaderTest {

    private fun track(id: String): MediaTrack = MediaTrack(
        id = id,
        title = "Song $id",
        artist = "Artist",
        videoId = id
    )

    private fun validPage(id: String = "UC1"): ArtistPage = ArtistPage(
        browseId = id,
        name = "Artist",
        avatarUrl = "https://example.com/a.jpg",
        subscriberText = "1M subscribers",
        monthlyListenersText = null,
        channelId = id,
        topSongsPlaylistId = "VL_top",
        radioPlaylistId = "RD_radio",
        topSongs = listOf(track("t1")),
        releases = emptyList()
    )

    @Test
    fun returnsSuccessAndCachesResultThenInvalidatesOnForceRefresh() = runBlocking {
        var browseCalls = 0
        var playlistCalls = 0
        val fetcher = object : ArtistRemoteFetcher {
            override suspend fun fetchArtistBrowse(browseId: String, visitorData: String?, cookie: String?): ArtistBrowseOutcome {
                browseCalls++
                return ArtistBrowseOutcome.Success(validPage(browseId))
            }

            override suspend fun fetchTopSongsPlaylist(playlistId: String, visitorData: String?, cookie: String?): List<MediaTrack> {
                playlistCalls++
                return listOf(track("p1"), track("p2"))
            }
        }
        val loader = ArtistLoader(fetcher, ArtistCache())

        val first = loader.load("UC1", "acc", null, null, isOnline = true, forceRefresh = false)
        assertTrue(first is ArtistLoadResult.Success)
        assertFalse((first as ArtistLoadResult.Success).fromCache)
        assertEquals(1, browseCalls)
        assertEquals(1, playlistCalls)

        val second = loader.load("UC1", "acc", null, null, isOnline = true, forceRefresh = false)
        assertTrue(second is ArtistLoadResult.Success)
        assertTrue((second as ArtistLoadResult.Success).fromCache)
        assertEquals(1, browseCalls)
        assertEquals(1, playlistCalls)

        val refreshed = loader.load("UC1", "acc", null, null, isOnline = true, forceRefresh = true)
        assertTrue(refreshed is ArtistLoadResult.Success)
        assertFalse((refreshed as ArtistLoadResult.Success).fromCache)
        assertEquals(2, browseCalls)
        assertEquals(2, playlistCalls)
    }

    @Test
    fun offlineWithoutCacheSkipsNetworkAndReturnsNetworkError() = runBlocking {
        var calls = 0
        val fetcher = object : ArtistRemoteFetcher {
            override suspend fun fetchArtistBrowse(browseId: String, visitorData: String?, cookie: String?): ArtistBrowseOutcome {
                calls++
                return ArtistBrowseOutcome.Success(validPage(browseId))
            }

            override suspend fun fetchTopSongsPlaylist(playlistId: String, visitorData: String?, cookie: String?): List<MediaTrack> =
                emptyList()
        }
        val loader = ArtistLoader(fetcher, ArtistCache())

        val result = loader.load("UC1", "acc", null, null, isOnline = false)
        assertEquals(ArtistLoadResult.Failure(ArtistError.NETWORK), result)
        assertEquals(0, calls)
    }

    @Test
    fun returnsParseNetworkAndEmptyErrorsWithoutCaching() = runBlocking {
        val cache = ArtistCache()
        val parseLoader = ArtistLoader(object : ArtistRemoteFetcher {
            override suspend fun fetchArtistBrowse(browseId: String, visitorData: String?, cookie: String?): ArtistBrowseOutcome =
                ArtistBrowseOutcome.ParseError

            override suspend fun fetchTopSongsPlaylist(playlistId: String, visitorData: String?, cookie: String?): List<MediaTrack> =
                emptyList()
        }, cache)
        assertEquals(ArtistLoadResult.Failure(ArtistError.PARSE), parseLoader.load("UC1", "acc", null, null, isOnline = true))
        assertEquals(0, cache.size())

        val emptyLoader = ArtistLoader(object : ArtistRemoteFetcher {
            override suspend fun fetchArtistBrowse(browseId: String, visitorData: String?, cookie: String?): ArtistBrowseOutcome =
                ArtistBrowseOutcome.Success(validPage(browseId).copy(topSongs = emptyList(), topSongsPlaylistId = null))

            override suspend fun fetchTopSongsPlaylist(playlistId: String, visitorData: String?, cookie: String?): List<MediaTrack> =
                emptyList()
        }, cache)
        assertEquals(ArtistLoadResult.Failure(ArtistError.EMPTY), emptyLoader.load("UC1", "acc", null, null, isOnline = true))
        assertEquals(0, cache.size())
    }
}
