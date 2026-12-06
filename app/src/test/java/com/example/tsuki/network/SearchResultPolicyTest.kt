package com.example.tsuki.network

import com.example.tsuki.domain.model.MediaTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchResultPolicyTest {

    private fun track(id: String, title: String = "T-$id"): MediaTrack = MediaTrack(
        id = id,
        title = title,
        artist = "Artist",
        videoId = id
    )

    @Test
    fun `normalizeQuery trims and collapses repeated whitespace`() {
        assertEquals("daft punk", SearchResultPolicy.normalizeQuery("  daft   punk \n "))
        assertEquals("", SearchResultPolicy.normalizeQuery("   "))
    }

    @Test
    fun `isLatestRequest guards against stale request ids and edited queries`() {
        assertTrue(SearchResultPolicy.isLatestRequest(3L, 3L, "lofi  beats", " lofi beats "))
        assertFalse(SearchResultPolicy.isLatestRequest(2L, 3L, "lofi beats", "lofi beats"))
        assertFalse(SearchResultPolicy.isLatestRequest(3L, 3L, "lofi", "lofi beats"))
    }

    @Test
    fun `deduplicateById preserves first occurrence ranking`() {
        val items = listOf(track("a", "First"), track("b", "Second"), track("a", "Duplicate"), track("c", "Third"))
        val dedup = SearchResultPolicy.deduplicateById(items) { it.videoId ?: it.id }

        assertEquals(listOf("a", "b", "c"), dedup.map { it.id })
        assertEquals("First", dedup.first().title)
    }

    @Test
    fun `mergeTypedResults preserves primary filter ranking deduplicates and survives empty filters`() {
        val song1 = track("s1", "Primary Song 1")
        val song2 = track("s2", "Primary Song 2")
        val song1Dup = track("s1", "Secondary Song 1")
        val album1 = MusicAlbumItem("alb1", "Album 1", "A", "2024", emptyList(), 10)
        val album1Dup = MusicAlbumItem("alb1", "Album 1 Dup", "A", "2024", emptyList(), 10)
        val artist1 = MusicArtistItem("art1", "Artist 1", null, emptyList())
        val playlist1 = MusicPlaylistItem("pl1", "Playlist 1", "U", 20, emptyList())

        val merged = SearchResultPolicy.mergeTypedResults(
            listOf(
                MusicSearchFilter.ALBUMS to listOf(
                    MusicSearchResult.Song(song1Dup),
                    MusicSearchResult.Album(album1)
                ),
                MusicSearchFilter.SONGS to listOf(
                    MusicSearchResult.Song(song1),
                    MusicSearchResult.Song(song2),
                    MusicSearchResult.Album(album1Dup)
                ),
                MusicSearchFilter.ARTISTS to emptyList(),
                MusicSearchFilter.PLAYLISTS to listOf(
                    MusicSearchResult.Playlist(playlist1),
                    MusicSearchResult.Artist(artist1)
                )
            )
        )

        assertEquals(listOf("s1", "s2"), merged.songs.map { it.id })
        assertEquals("Primary Song 1", merged.songs.first().title)
        assertEquals(listOf("alb1"), merged.albums.map { it.browseId })
        assertEquals("Album 1", merged.albums.first().title)
        assertEquals(listOf("art1"), merged.artists.map { it.browseId })
        assertEquals(listOf("pl1"), merged.playlists.map { it.playlistId })
    }

    @Test
    fun `buildSearchPlaybackQueue keeps existing queue and inserts selected track after current`() {
        val existing = listOf(track("q1"), track("q2"), track("q3"))
        val selected = track("s9")

        val (queue, idx) = SearchResultPolicy.buildSearchPlaybackQueue(
            selected = selected,
            existingQueue = existing,
            existingIndex = 0,
            searchResults = listOf(selected, track("s10"))
        )

        assertEquals(listOf("q1", "s9", "q2", "q3"), queue.map { it.id })
        assertEquals(1, idx)
    }

    @Test
    fun `buildSearchPlaybackQueue jumps to existing track if already in queue`() {
        val existing = listOf(track("q1"), track("q2"), track("q3"))
        val (queue, idx) = SearchResultPolicy.buildSearchPlaybackQueue(
            selected = track("q3"),
            existingQueue = existing,
            existingIndex = 0,
            searchResults = listOf(track("q3"), track("s2"))
        )

        assertEquals(listOf("q1", "q2", "q3"), queue.map { it.id })
        assertEquals(2, idx)
    }

    @Test
    fun `buildSearchPlaybackQueue creates deduplicated context queue when queue is empty`() {
        val searchResults = listOf(track("s1"), track("s2"), track("s1"), track("s3"))
        val (queue, idx) = SearchResultPolicy.buildSearchPlaybackQueue(
            selected = track("s2"),
            existingQueue = emptyList(),
            existingIndex = 0,
            searchResults = searchResults
        )

        assertEquals(listOf("s1", "s2", "s3"), queue.map { it.id })
        assertEquals(1, idx)
    }
}
