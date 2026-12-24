package com.example.tsuki.ui.viewmodels

import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.domain.model.MediaTrack
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryUiStateTest {

    private val summaries = listOf(
        LocalPlaylistManager.PlaylistSummary(1L, "Rock Classics", 12, null),
        LocalPlaylistManager.PlaylistSummary(2L, "Ambient Focus", 30, null),
        LocalPlaylistManager.PlaylistSummary(3L, "Chill Rock", 5, null)
    )

    private val tracks = listOf(
        MediaTrack(id = "1", title = "Zebra Song", artist = "Beta Artist", artworkUrl = null),
        MediaTrack(id = "2", title = "Alpha Song", artist = "Gamma Artist", artworkUrl = null),
        MediaTrack(id = "3", title = "Middle Track", artist = "Alpha Artist", artworkUrl = null)
    )

    @Test
    fun filteredPlaylists_filtersAndSortsByRecentNameAndCount() {
        val state = LibraryUiState(playlistSummaries = summaries)
        assertEquals(listOf("Rock Classics", "Chill Rock"), state.filteredPlaylists("rock", LibraryPlaylistSort.RECENT).map { it.name })
        assertEquals(listOf("Ambient Focus", "Chill Rock", "Rock Classics"), state.filteredPlaylists("", LibraryPlaylistSort.NAME).map { it.name })
        assertEquals(listOf("Ambient Focus", "Rock Classics", "Chill Rock"), state.filteredPlaylists("", LibraryPlaylistSort.COUNT).map { it.name })
    }

    @Test
    fun filteredTracks_filtersByTitleOrArtistAndSorts() {
        val state = LibraryUiState()
        assertEquals(listOf("2", "3"), state.filteredTracks(tracks, "alpha", LibraryTrackSort.ORIGINAL).map { it.id })
        assertEquals(listOf("2", "3", "1"), state.filteredTracks(tracks, "", LibraryTrackSort.TITLE).map { it.id })
        assertEquals(listOf("3", "1", "2"), state.filteredTracks(tracks, "", LibraryTrackSort.ARTIST).map { it.id })
    }
}
