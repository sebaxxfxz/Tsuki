package com.example.tsuki.network

import com.example.tsuki.artist.ArtistPage
import com.example.tsuki.domain.model.MediaTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ArtistCacheTest {

    private fun samplePage(id: String, withSong: Boolean = true): ArtistPage = ArtistPage(
        browseId = id,
        name = "Artist $id",
        avatarUrl = null,
        subscriberText = null,
        monthlyListenersText = null,
        channelId = id,
        topSongsPlaylistId = null,
        radioPlaylistId = null,
        topSongs = if (withSong) listOf(MediaTrack(id = "v_$id", title = "Song", artist = "Artist $id", videoId = "v_$id")) else emptyList(),
        releases = emptyList()
    )

    @Test
    fun expiresEntriesAfterTtl() {
        var now = 1_000L
        val cache = ArtistCache(maxEntries = 30, ttlMs = 30L * 60L * 1000L, clockMs = { now })
        val page = samplePage("UC1")
        cache.put("UC1", "accA", page)

        now += 29L * 60L * 1000L
        assertNotNull(cache.get("UC1", "accA"))

        now += 2L * 60L * 1000L
        assertNull(cache.get("UC1", "accA"))
    }

    @Test
    fun evictsLeastRecentlyUsedOverCapacity() {
        var now = 1_000L
        val cache = ArtistCache(maxEntries = 3, ttlMs = 60_000L, clockMs = { now })
        cache.put("UC1", "acc", samplePage("UC1"))
        cache.put("UC2", "acc", samplePage("UC2"))
        cache.put("UC3", "acc", samplePage("UC3"))

        assertNotNull(cache.get("UC1", "acc"))
        cache.put("UC4", "acc", samplePage("UC4"))

        assertEquals(3, cache.size())
        assertNotNull(cache.get("UC1", "acc"))
        assertNull(cache.get("UC2", "acc"))
        assertNotNull(cache.get("UC3", "acc"))
        assertNotNull(cache.get("UC4", "acc"))
    }

    @Test
    fun isolatesEntriesByAccountKeyAndSupportsInvalidation() {
        val cache = ArtistCache()
        val pageA = samplePage("UC1").copy(name = "Artist A")
        val pageB = samplePage("UC1").copy(name = "Artist B")

        cache.put("UC1", "accA", pageA)
        cache.put("UC1", "accB", pageB)

        assertEquals("Artist A", cache.get("UC1", "accA")?.name)
        assertEquals("Artist B", cache.get("UC1", "accB")?.name)

        cache.invalidate("UC1")
        assertNull(cache.get("UC1", "accA"))
        assertNull(cache.get("UC1", "accB"))
    }

    @Test
    fun ignoresEmptyPagesAndClearsAll() {
        val cache = ArtistCache()
        cache.put("UC_EMPTY", "acc", samplePage("UC_EMPTY", withSong = false))
        assertNull(cache.get("UC_EMPTY", "acc"))

        cache.put("UC1", "acc", samplePage("UC1"))
        cache.clear()
        assertEquals(0, cache.size())
        assertNull(cache.get("UC1", "acc"))
    }
}
