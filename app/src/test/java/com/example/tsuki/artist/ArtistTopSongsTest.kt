package com.example.tsuki.artist

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.ArtistCache
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistTopSongsTest {

    private fun track(id: String): MediaTrack = MediaTrack(
        id = id,
        title = "Title $id",
        artist = "Artist",
        videoId = id
    )

    private fun pageWith(shelfSongs: List<MediaTrack>, playlistId: String?): ArtistPage = ArtistPage(
        browseId = "UC_artist",
        name = "Artist",
        avatarUrl = null,
        subscriberText = null,
        monthlyListenersText = null,
        channelId = "UC_artist",
        topSongsPlaylistId = playlistId,
        radioPlaylistId = null,
        topSongs = shelfSongs,
        releases = emptyList()
    )

    @Test
    fun playlistOverridesShelfDeduplicatesAndCapsAt25() = runBlocking {
        val shelf = listOf(track("shelf_1"), track("shelf_2"))
        val playlist = (1..30).map { track("pl_$it") } + listOf(track("pl_1"), track("pl_2"))
        val fetcher = object : ArtistRemoteFetcher {
            override suspend fun fetchArtistBrowse(browseId: String, visitorData: String?, cookie: String?): ArtistBrowseOutcome =
                ArtistBrowseOutcome.Success(pageWith(shelf, "VL_top"))

            override suspend fun fetchTopSongsPlaylist(playlistId: String, visitorData: String?, cookie: String?): List<MediaTrack> =
                playlist
        }
        val loader = ArtistLoader(fetcher, ArtistCache())
        val result = loader.load("UC_artist", "acc", null, null, isOnline = true)

        assertTrue(result is ArtistLoadResult.Success)
        val songs = (result as ArtistLoadResult.Success).page.topSongs
        assertEquals(25, songs.size)
        assertEquals((1..25).map { "pl_$it" }, songs.map { it.id })
    }

    @Test
    fun fallsBackToShelfWhenPlaylistFailsOrReturnsEmpty() = runBlocking {
        val shelf = listOf(track("s1"), track("s2"), track("s1"), track("s3"))
        val throwingFetcher = object : ArtistRemoteFetcher {
            override suspend fun fetchArtistBrowse(browseId: String, visitorData: String?, cookie: String?): ArtistBrowseOutcome =
                ArtistBrowseOutcome.Success(pageWith(shelf, "VL_broken"))

            override suspend fun fetchTopSongsPlaylist(playlistId: String, visitorData: String?, cookie: String?): List<MediaTrack> {
                throw IllegalStateException("playlist failure")
            }
        }
        val loader1 = ArtistLoader(throwingFetcher, ArtistCache())
        val res1 = loader1.load("UC_artist", "acc", null, null, isOnline = true)
        assertEquals(listOf("s1", "s2", "s3"), (res1 as ArtistLoadResult.Success).page.topSongs.map { it.id })

        val emptyFetcher = object : ArtistRemoteFetcher {
            override suspend fun fetchArtistBrowse(browseId: String, visitorData: String?, cookie: String?): ArtistBrowseOutcome =
                ArtistBrowseOutcome.Success(pageWith(shelf, "VL_empty"))

            override suspend fun fetchTopSongsPlaylist(playlistId: String, visitorData: String?, cookie: String?): List<MediaTrack> =
                emptyList()
        }
        val loader2 = ArtistLoader(emptyFetcher, ArtistCache())
        val res2 = loader2.load("UC_artist", "acc", null, null, isOnline = true)
        assertEquals(listOf("s1", "s2", "s3"), (res2 as ArtistLoadResult.Success).page.topSongs.map { it.id })
    }
}
