package com.example.tsuki.ui.viewmodels

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiFeedSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicFeedUiStateTest {

    private fun track(id: String) = MediaTrack(
        id = id,
        title = "Title $id",
        artist = "Artist $id",
        artworkUrl = null,
        videoId = id
    )

    @Test
    fun heroTracks_prefersQuickPicksThenHistoryThenTrending() {
        val qp = listOf(track("q1"))
        val hist = listOf(track("h1"))
        val trending = listOf(track("t1"))

        assertEquals(qp, MusicFeedUiState(quickPicksTracks = qp, cloudHistoryTracks = hist).heroTracks(trending))
        assertEquals(hist, MusicFeedUiState(quickPicksTracks = emptyList(), cloudHistoryTracks = hist).heroTracks(trending))
        assertEquals(trending, MusicFeedUiState(quickPicksTracks = emptyList(), localHistorySnapshot = emptyList(), cloudHistoryTracks = emptyList()).heroTracks(trending))
    }

    @Test
    fun effectiveHistoryTracks_deduplicatesByVideoId() {
        val state = MusicFeedUiState(
            localHistorySnapshot = listOf(track("a"), track("b")),
            cloudHistoryTracks = listOf(track("b"), track("c"))
        )
        assertEquals(listOf("a", "b", "c"), state.effectiveHistoryTracks.map { it.id })
    }

    @Test
    fun rediscoverTracks_excludesTopHeroTracksAndStaysBounded() {
        val hero = (1..10).map { track("h$it") }
        val extra = (1..15).map { track("e$it") }
        val state = MusicFeedUiState(
            forgottenTracks = listOf(track("f1")),
            likedTracks = hero + extra,
            sessionRotationSeed = 42L
        )
        val rediscover = state.rediscoverTracks(hero, refreshSignal = 0)
        assertTrue(rediscover.size <= 12)
        assertTrue(rediscover.none { it.id in setOf("h1", "h2", "h3", "h4", "h5", "h6", "h7", "h8") })
        assertTrue(rediscover.any { it.id == "f1" })
    }

    @Test
    fun restAndExtraPersonalized_slicesSectionsCleanly() {
        val sections = (1..5).map { TSukiFeedSection("S$it", listOf(track("t$it"))) }
        val state = MusicFeedUiState(personalizedSections = sections)
        assertEquals(listOf("S1", "S2"), state.restSections.map { it.title })
        assertEquals(listOf("S3", "S4"), state.extraPersonalized.map { it.title })
        assertTrue(state.hasAnyFeedContent(emptyList()))
        assertFalse(
            MusicFeedUiState(
                personalizedSections = emptyList(),
                userPlaylists = emptyList(),
                quickPicksTracks = emptyList(),
                localHistorySnapshot = emptyList(),
                cloudHistoryTracks = emptyList(),
                communityPlaylists = emptyList()
            ).hasAnyFeedContent(emptyList())
        )
    }
}
