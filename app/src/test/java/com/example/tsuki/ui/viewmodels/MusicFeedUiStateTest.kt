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
    fun trackShelves_showEachTrackOnceAndHideThinShelves() {
        val hero = listOf(track("h1"))
        val state = MusicFeedUiState(
            quickPicksTracks = hero,
            adaptiveSections = listOf(TSukiFeedSection("Because", listOf("h1", "a", "b", "c").map(::track))),
            similarSections = listOf(TSukiFeedSection("Thin", listOf("a", "b", "d").map(::track))),
            personalizedSections = listOf(TSukiFeedSection("Mix", listOf("c", "d", "e", "f").map(::track)))
        )
        val shelves = state.trackShelves(hero, trendingMusic = listOf("e", "x", "y", "z").map(::track))
        assertEquals(listOf("adaptive_0", "personal_0", "trending"), shelves.map { it.key })
        val ids = shelves.flatMap { it.tracks }.map { it.id }
        assertEquals(listOf("a", "b", "c", "d", "e", "f", "x", "y", "z"), ids)
    }

    @Test
    fun liveHistory_updatesRecentsWithoutRemovingShelfTracks() {
        val hero = listOf(track("h1"))
        val state = MusicFeedUiState(
            quickPicksTracks = hero,
            adaptiveSections = listOf(TSukiFeedSection("Because", listOf("a", "b", "c").map(::track))),
            liveHistoryTracks = listOf(track("a"))
        )
        assertEquals(listOf("a"), state.recentTracks(hero).map { it.id })
        assertEquals(listOf("a", "b", "c"), state.trackShelves(hero, emptyList()).single().tracks.map { it.id })
    }

    @Test
    fun recentTracks_skipsHeroAndIsNotRepeatedInRediscover() {
        val hero = listOf(track("h1"))
        val state = MusicFeedUiState(
            quickPicksTracks = hero,
            localHistorySnapshot = listOf(track("h1")) + (1..6).map { track("r$it") }
        )
        assertEquals(listOf("r1", "r2", "r3", "r4"), state.recentTracks(hero).map { it.id })
        assertEquals(setOf("r5", "r6"), state.rediscoverTracks(hero).map { it.id }.toSet())
        assertTrue(state.copy(quickPicksTracks = emptyList()).recentTracks(hero).isEmpty())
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
        val rediscover = state.rediscoverTracks(hero)
        assertTrue(rediscover.size <= 12)
        assertTrue(rediscover.none { it.id in setOf("h1", "h2", "h3", "h4", "h5", "h6", "h7", "h8") })
        assertTrue(rediscover.any { it.id == "f1" })
    }

    @Test
    fun hasAnyFeedContent_detectsSections() {
        val sections = (1..5).map { TSukiFeedSection("S$it", listOf(track("t$it"))) }
        val state = MusicFeedUiState(personalizedSections = sections)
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
