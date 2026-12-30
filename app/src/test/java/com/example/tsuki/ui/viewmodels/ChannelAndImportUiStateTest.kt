package com.example.tsuki.ui.viewmodels

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.TSukiInnerTubeClient.ChannelTabKind
import com.example.tsuki.playlistimport.ImportedSong
import com.example.tsuki.playlistimport.ImportedSongResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelAndImportUiStateTest {

    @Test
    fun channelUiState_filtersVideosAndBuildsVisibleTabs() {
        val meta = TSukiInnerTubeClient.ChannelMetadata(
            title = "Studio Channel",
            availableTabs = listOf(
                TSukiInnerTubeClient.ChannelTabEndpoint(ChannelTabKind.VIDEOS, "Videos", "UC123", null),
                TSukiInnerTubeClient.ChannelTabEndpoint(ChannelTabKind.SHORTS, "Shorts", "UC123", "p1")
            )
        )
        val videos = listOf(
            MediaTrack(id = "v1", title = "Acoustic Session", artist = "Studio", artworkUrl = null),
            MediaTrack(id = "v2", title = "Rock Concert", artist = "Band", artworkUrl = null)
        )
        val state = ChannelUiState(channelId = "UC123", metadata = meta, videos = videos, isLoadingVideos = false)
        assertEquals(listOf(ChannelTabKind.HOME, ChannelTabKind.VIDEOS, ChannelTabKind.SHORTS, ChannelTabKind.ABOUT), state.visibleTabs)
        assertEquals(listOf("v1"), state.filteredVideos("acoustic").map { it.id })
        assertEquals("Studio Channel", state.effectiveName("Fallback"))
    }

    @Test
    fun channelUiState_replacesRawUcChannelIdWithFallbackLabel() {
        val state = ChannelUiState(channelId = "UC12345678901234567890", isLoadingVideos = false)
        assertEquals("Canal", state.effectiveName("UC12345678901234567890"))
    }

    @Test
    fun channelStatNumber_keepsCountAndUnitWithoutLabel() {
        assertEquals("1,23 M", channelStatNumber("1,23 M de suscriptores"))
        assertEquals("1.2M", channelStatNumber("1.2M subscribers"))
        assertEquals("15 mil", channelStatNumber("15 mil suscriptores"))
        assertEquals("12", channelStatNumber("12 videos"))
        assertEquals("5", channelStatNumber("5 miembros"))
        assertEquals("1.234.567", channelStatNumber("1.234.567 vistas"))
        assertEquals("Sin datos", channelStatNumber("Sin datos"))
    }

    @Test
    fun importPlaylistMapper_preMatches11CharVideoIdsAndKeepsOthersPending() {
        val songs = listOf(
            ImportedSong(title = "Known", artists = listOf("Artist A"), videoId = "dQw4w9WgXcQ"),
            ImportedSong(title = "Unknown", artists = listOf("Artist B"), videoId = null)
        )
        val results = ImportPlaylistMapper.buildInitialResults(songs)
        assertEquals(ImportedSongResult.Status.MATCHED, results[0].status)
        assertEquals("dQw4w9WgXcQ", results[0].resolved?.videoId)
        assertEquals(ImportedSongResult.Status.PENDING, results[1].status)
        assertEquals(null, results[1].resolved)
    }

    @Test
    fun importPlaylistMapper_extractValidVideoIds_filtersTo11Chars() {
        val tracks = listOf(
            MediaTrack(id = "local_1", title = "A", artist = "B", artworkUrl = null, videoId = "abcdefghijk"),
            MediaTrack(id = "12345678901", title = "C", artist = "D", artworkUrl = null, videoId = null),
            MediaTrack(id = "short", title = "E", artist = "F", artworkUrl = null, videoId = "bad")
        )
        assertEquals(listOf("abcdefghijk", "12345678901"), ImportPlaylistMapper.extractValidVideoIds(tracks))
        assertTrue(ImportPlaylistUiState(songResults = emptyList()).matchedTracks.isEmpty())
        assertFalse(ImportPlaylistUiState().isResolving)
    }
}
