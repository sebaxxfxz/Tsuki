package com.example.tsuki.playlistimport

import com.example.tsuki.domain.model.MediaTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistExportersTest {

    @Test
    fun csvExportPrependsUtf8Bom() {
        val tracks = listOf(
            MediaTrack(
                id = "id1",
                title = "Canción de Prueba",
                artist = "Artista",
                durationMs = 180000,
                videoId = "vid1"
            )
        )
        val csv = PlaylistExporters.exportToCsv(tracks)
        assertTrue(csv.startsWith("\uFEFFTitle,Artist,Album,Duration (ms),Video ID\n"))
    }

    @Test
    fun csvExportEscapesFormulaPrefixes() {
        val tracks = listOf(
            MediaTrack(
                id = "id1",
                title = "=1+1",
                artist = "+Artista",
                album = "-Álbum",
                durationMs = 120000,
                videoId = "@channel"
            )
        )
        val csv = PlaylistExporters.exportToCsv(tracks)
        assertTrue(csv.contains("\"'=1+1\""))
        assertTrue(csv.contains("\"'+Artista\""))
        assertTrue(csv.contains("\"'-Álbum\""))
        assertTrue(csv.contains("\"'@channel\""))
    }

    @Test
    fun csvExportHandlesCommasAndQuotes() {
        val tracks = listOf(
            MediaTrack(
                id = "id1",
                title = "Song, \"The Greatest\"",
                artist = "Artist, Featuring Someone",
                durationMs = 210000,
                videoId = "vid123"
            )
        )
        val csv = PlaylistExporters.exportToCsv(tracks)
        assertTrue(csv.contains("\"Song, \"\"The Greatest\"\"\""))
        assertTrue(csv.contains("\"Artist, Featuring Someone\""))
    }
}
