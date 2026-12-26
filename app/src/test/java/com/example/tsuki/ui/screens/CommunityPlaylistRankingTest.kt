package com.example.tsuki.ui.screens

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiPlaylist
import com.example.tsuki.ui.components.CommunityPlaylistEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class CommunityPlaylistRankingTest {

    private fun entry(id: String, artists: List<String>) = CommunityPlaylistEntry(
        playlist = TSukiPlaylist(id = id, title = id, subtitle = "", thumbnailUrl = null),
        previewTracks = artists.mapIndexed { i, a ->
            MediaTrack(id = "$id$i", title = "t$i", artist = a, artworkUrl = null, videoId = "$id$i")
        }
    )

    private val known = setOf("k1", "k2", "k3", "k4", "k5", "k6")

    private fun rank(vararg entries: CommunityPlaylistEntry) =
        rankCommunityPlaylists(entries.toList(), known, { it.artist }).map { it.playlist.id }

    @Test
    fun prefersPlaylistsWithArtistsTheUserKnows() {
        val unknown = entry("unknown", (1..10).map { "n$it" })
        val mixed = entry("mixed", (1..6).map { "K$it" } + (1..4).map { "n$it" })
        assertEquals(listOf("mixed", "unknown"), rank(unknown, mixed))
    }

    @Test
    fun dropsShortAndSingleArtistPlaylists() {
        val short = entry("short", listOf("k1", "k2", "k3"))
        val single = entry("single", List(9) { "k1" } + "k2")
        val good = entry("good", (1..10).map { "n$it" })
        assertEquals(listOf("good"), rank(short, single, good))
    }

    @Test
    fun countsCollaborationsAsTheSameArtist() {
        val disguised = entry("disguised", (1..5).map { "k1" } + (1..5).map { "n$it, K1" })
        val good = entry("good", (1..10).map { "n$it" })
        assertEquals(listOf("good"), rank(disguised, good))
    }

    @Test
    fun hidesJunkTitlesButKeepsShortRealOnes() {
        listOf("C", "09876543", "raras", "", "🔥🔥", "aaaa", "LIL NAAY - PERRA ( VIDEO OFFICIAL)", "Song (Official Music Video)")
            .forEach { assertTrue(it, isJunkPlaylistTitle(it)) }
        listOf("R&B", "90s", "klk", "Reggaeton Old School", "Video Game Music", "夜曲")
            .forEach { assertFalse(it, isJunkPlaylistTitle(it)) }
    }

    @Test
    fun hidesNearDuplicatesByTitleOrTracks() {
        assertTrue(areSimilarPlaylistTitles("Sport Plus (Remix) - Clarent, Myke Towers", "Sport Plus (Remix) - \u202aMyke Towers\u202c, Clarent"))
        assertFalse(areSimilarPlaylistTitles("Reggaeton 2023", "Reggaeton 2024"))
        val original = entry("original", (1..10).map { "n$it" })
        val copy = original.copy(playlist = original.playlist.copy(id = "copy", title = "Otra cosa"))
        assertEquals(listOf("original"), rank(original, copy))
    }

    @Test
    fun junkAndDuplicateTitlesDoNotTakeCandidateSlots() {
        fun playlist(title: String, author: String) = TSukiPlaylist(id = title, title = title, subtitle = author, thumbnailUrl = null)
        val bucket = listOf(playlist("09876543", "a"), playlist("Trap Latino Mix", "b"), playlist("Mix Trap Latino", "c"), playlist("Perreo", "d"))
        val result = diversifyCommunityPlaylists(emptyList(), listOf("seed" to bucket), emptySet(), 4)
        assertEquals(listOf("Trap Latino Mix", "Perreo"), result.map { it.title })
    }

    @Test
    fun keepsWhatExistsWhenNothingPassesTheFilter() {
        assertEquals(listOf("short"), rank(entry("short", listOf("k1")), entry("empty", emptyList())))
    }

    @Test
    fun epochDayChangesAtLocalMidnight() {
        val zone = TimeZone.getTimeZone("GMT-05:00")
        val midnight = 5L * 3_600_000L
        assertEquals(localEpochDay(midnight, zone), localEpochDay(midnight + 86_399_999L, zone))
        assertNotEquals(localEpochDay(midnight - 1L, zone), localEpochDay(midnight, zone))
    }
}
