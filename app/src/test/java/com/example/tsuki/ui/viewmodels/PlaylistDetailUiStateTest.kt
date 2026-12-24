package com.example.tsuki.ui.viewmodels

import com.example.tsuki.domain.model.MediaTrack
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistDetailUiStateTest {

    private val tracks = listOf(
        MediaTrack(id = "1", title = "Delta", artist = "Zeta", artworkUrl = null, durationMs = 120_000L),
        MediaTrack(id = "2", title = "Alpha", artist = "Beta", artworkUrl = null, durationMs = 300_000L),
        MediaTrack(id = "1", title = "Delta Live", artist = "Zeta", artworkUrl = null, durationMs = 240_000L)
    )

    @Test
    fun visibleTracks_filtersAndSortsByTitleArtistAndDuration() {
        val state = PlaylistDetailUiState(tracks = tracks)
        assertEquals(listOf("Delta", "Delta Live"), state.visibleTracks("delta", PlaylistSort.RECENT).map { it.title })
        assertEquals(listOf("Alpha", "Delta", "Delta Live"), state.visibleTracks("", PlaylistSort.TITLE).map { it.title })
        assertEquals(listOf("Beta", "Zeta", "Zeta"), state.visibleTracks("", PlaylistSort.ARTIST).map { it.artist })
        assertEquals(listOf(300, 240, 120), state.visibleTracks("", PlaylistSort.DURATION).map { it.effectiveDurationSeconds })
    }

    @Test
    fun totalDurationText_formatsSecondsMinutesAndHours() {
        assertEquals("", PlaylistDetailUiState().totalDurationText())
        assertEquals("45 s", PlaylistDetailUiState(tracks = listOf(MediaTrack(id = "a", title = "A", artist = "B", artworkUrl = null, durationMs = 45_000L))).totalDurationText())
        assertEquals("11 min", PlaylistDetailUiState(tracks = tracks).totalDurationText())
        assertEquals("1 h 5 min", PlaylistDetailUiState(tracks = listOf(MediaTrack(id = "a", title = "A", artist = "B", artworkUrl = null, durationMs = 3_900_000L))).totalDurationText())
    }

    @Test
    fun buildItemKeys_disambiguatesDuplicateTrackIds() {
        val state = PlaylistDetailUiState(tracks = tracks)
        assertEquals(listOf("1_#0", "2_#0", "1_#1"), state.buildItemKeys(tracks))
    }
}
