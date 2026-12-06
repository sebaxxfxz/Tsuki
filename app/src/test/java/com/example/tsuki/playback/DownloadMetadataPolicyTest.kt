package com.example.tsuki.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadMetadataPolicyTest {

    @Test
    fun isPlaceholderDownloadMetadata_detectsCorruptedAndRealTracks() {
        assertTrue(isPlaceholderDownloadMetadata("Descargado • 4tuhr6qxfkg", "TSuki Offline", "4tuhr6qxfkg"))
        assertTrue(isPlaceholderDownloadMetadata("Canción", "tsuki offline", "4tuhr6qxfkg"))
        assertTrue(isPlaceholderDownloadMetadata("", "Omar Courtz", "4tuhr6qxfkg"))
        assertTrue(isPlaceholderDownloadMetadata("4tuhr6qxfkg", "Omar Courtz", "4tuhr6qxfkg"))
        assertFalse(isPlaceholderDownloadMetadata("Colores", "Omar Courtz", "4tuhr6qxfkg"))
    }

    @Test
    fun resolveDownloadMetadata_preservesRealTrackAndFallsBackFromPlaceholder() {
        val real = resolveDownloadMetadata(
            trackTitle = "Colores",
            trackArtist = "Omar Courtz",
            trackArtworkUrl = "https://img.example/art.jpg",
            trackDurationMs = 216_000L,
            fallbackTitle = "Otro",
            fallbackArtist = "Otro Artista",
            fallbackArtworkUrl = "https://img.example/fallback.jpg",
            fallbackDurationMs = 100_000L,
            videoId = "4tuhr6qxfkg"
        )
        assertEquals("Colores", real.title)
        assertEquals("Omar Courtz", real.artist)
        assertEquals("https://img.example/art.jpg", real.artworkUrl)
        assertEquals(216_000L, real.durationMs)

        val repaired = resolveDownloadMetadata(
            trackTitle = "Descargado • 4tuhr6qxfkg",
            trackArtist = "TSuki Offline",
            trackArtworkUrl = null,
            trackDurationMs = 0L,
            fallbackTitle = "Luces de Colores",
            fallbackArtist = "Omar Courtz",
            fallbackArtworkUrl = "https://img.example/yt.jpg",
            fallbackDurationMs = 216_000L,
            videoId = "4tuhr6qxfkg"
        )
        assertEquals("Luces de Colores", repaired.title)
        assertEquals("Omar Courtz", repaired.artist)
        assertEquals("https://img.example/yt.jpg", repaired.artworkUrl)
        assertEquals(216_000L, repaired.durationMs)

        val minimal = resolveDownloadMetadata(
            trackTitle = "",
            trackArtist = "Unknown Artist",
            trackArtworkUrl = "",
            trackDurationMs = 0L,
            fallbackTitle = null,
            fallbackArtist = null,
            fallbackArtworkUrl = null,
            fallbackDurationMs = 0L,
            videoId = "4tuhr6qxfkg"
        )
        assertEquals("Descargado • 4tuhr6qxfkg", minimal.title)
        assertEquals("TSuki Offline", minimal.artist)
        assertEquals("https://i.ytimg.com/vi/4tuhr6qxfkg/hqdefault.jpg", minimal.artworkUrl)
        assertEquals(0L, minimal.durationMs)
    }
}
