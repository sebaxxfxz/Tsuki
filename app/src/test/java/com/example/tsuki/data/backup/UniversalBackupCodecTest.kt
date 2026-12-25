package com.example.tsuki.data.backup

import com.example.tsuki.data.local.WatchHistoryEntry
import com.example.tsuki.domain.model.MediaTrack
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UniversalBackupCodecTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun section(vararg keys: String): JsonObject = buildJsonObject {
        keys.forEach { key -> put(key, buildJsonObject { put("t", "s"); put("v", "x") }) }
    }

    private val track = MediaTrack(id = "aaaaaaaaaaa", videoId = "aaaaaaaaaaa", title = "Uno", artist = "A")

    private fun roundTrip(): BackupBundle {
        val zip = temp.newFile()
        BackupManager.writeTsukiZip(
            BackupBundle(
                sourceFormat = BackupSourceFormat.TSUKI_ZIP,
                exportedAt = 123L,
                playlists = listOf(BackupPlaylist("P1", listOf(track, track)), BackupPlaylist("P2", listOf(track))),
                favorites = listOf(track),
                watchHistory = listOf(WatchHistoryEntry("aaaaaaaaaaa", "Uno", "A", null, false, 2, 100L, 5_000L)),
                playEvents = listOf(BackupPlayEvent("aaaaaaaaaaa", "Uno", "A", null, 100L, 5_000L)),
                searchHistory = listOf("lofi"),
                settings = buildJsonObject {
                    put("home", section("theme", "yt_cookie"))
                    put("search", section("recent_searches"))
                    put("discord", section("status_name"))
                }
            ),
            zip.outputStream()
        )
        return BackupManager.parseBackupFile(temp.newFolder(), zip)
    }

    @Test
    fun `export preview reports real counts`() {
        val preview = BackupManager.previewOf(roundTrip())
        assertEquals(BackupSourceFormat.TSUKI_ZIP, preview.sourceFormat)
        assertEquals(123L, preview.exportedAt)
        assertEquals(2, preview.playlistsCount)
        assertEquals(3, preview.tracksCount)
        assertEquals(1, preview.favoritesCount)
        assertEquals(1, preview.historyCount)
        assertEquals(1, preview.playEventsCount)
        assertEquals(1, preview.searchHistoryCount)
        assertEquals(0, preview.lyricsCount)
        assertTrue(preview.hasSettings)
        assertTrue(preview.hasCredentials)
    }

    @Test
    fun `partial import keeps only selected categories`() {
        val partial = BackupManager.filterBundle(
            roundTrip(),
            BackupExportOptions(favorites = false, history = false, credentials = false)
        )
        assertEquals(2, partial.playlists.size)
        assertTrue(partial.favorites.isEmpty())
        assertTrue(partial.watchHistory.isEmpty())
        assertTrue(partial.playEvents.isEmpty())
        assertEquals(setOf("home"), partial.settings!!.keys)
        assertEquals(setOf("theme"), (partial.settings!!["home"] as JsonObject).keys)
        assertFalse(BackupManager.previewOf(partial).hasCredentials)
    }

    @Test
    fun `credentials only never carries general settings`() {
        val partial = BackupManager.filterBundle(roundTrip(), BackupExportOptions(settings = false))
        assertEquals(setOf("home", "discord"), partial.settings!!.keys)
        assertEquals(setOf("yt_cookie"), (partial.settings!!["home"] as JsonObject).keys)
        assertFalse(BackupManager.previewOf(partial).hasSettings)
    }
}
