package com.example.tsuki.data.backup

import com.example.tsuki.data.local.RecognitionEntry
import com.example.tsuki.data.local.TrackTagEntry
import com.example.tsuki.data.local.WatchHistoryEntry
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.ui.screens.formatImportSnackbarMessage
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class UniversalBackupTest {

    private class FakeBackupTableReader(
        private val columns: Map<String, Set<String>>,
        private val queryHandler: (String) -> List<Map<String, Any?>>
    ) : BackupTableReader {
        override fun tableNames(): Set<String> = columns.keys
        override fun columnNames(table: String): Set<String> = columns[table].orEmpty()
        override fun queryRows(sql: String): List<Map<String, Any?>> = queryHandler(sql)
    }

    @Test
    fun `parses ArchiveTune sqlite with multiple playlists favorites events lyrics and search history`() {
        val reader = FakeBackupTableReader(
            columns = mapOf(
                "song" to setOf("id", "title", "duration", "thumbnailUrl", "albumName", "liked", "totalPlayTime", "isMusicVideo"),
                "artist" to setOf("id", "name"),
                "song_artist_map" to setOf("songId", "artistId", "position"),
                "playlist" to setOf("id", "name"),
                "playlist_song_map" to setOf("id", "playlistId", "songId", "position"),
                "event" to setOf("id", "songId", "timestamp", "playTime"),
                "lyrics" to setOf("id", "lyrics", "source"),
                "search_history" to setOf("id", "query")
            )
        ) { sql ->
            when {
                "FROM artist" in sql -> listOf(
                    mapOf("id" to "ar1", "name" to "Bad Bunny"),
                    mapOf("id" to "ar2", "name" to "Feid")
                )
                "FROM song_artist_map" in sql -> listOf(
                    mapOf("songId" to "s1", "artistId" to "ar1", "position" to 0L),
                    mapOf("songId" to "s2", "artistId" to "ar1", "position" to 0L),
                    mapOf("songId" to "s2", "artistId" to "ar2", "position" to 1L)
                )
                "FROM song" in sql -> listOf(
                    mapOf("id" to "s1", "title" to "Monaco", "duration" to 267L, "thumbnailUrl" to "https://img/1", "albumName" to "Nadie Sabe", "liked" to 1L, "totalPlayTime" to 500L, "isMusicVideo" to 0L),
                    mapOf("id" to "s2", "title" to "PERRO NEGRO", "duration" to 162L, "thumbnailUrl" to "https://img/2", "albumName" to "Nadie Sabe", "liked" to 0L, "totalPlayTime" to 0L, "isMusicVideo" to 0L)
                )
                "FROM playlist_song_map" in sql -> listOf(
                    mapOf("playlistId" to "p1", "songId" to "s1", "position" to 0L),
                    mapOf("playlistId" to "p1", "songId" to "s2", "position" to 1L),
                    mapOf("playlistId" to "p2", "songId" to "s2", "position" to 0L)
                )
                "FROM playlist" in sql -> listOf(
                    mapOf("id" to "p1", "name" to "Gym"),
                    mapOf("id" to "p2", "name" to "Chill")
                )
                "FROM event" in sql -> listOf(
                    mapOf("songId" to "s1", "timestamp" to 1_700_000_000_000L, "playTime" to 180_000L)
                )
                "FROM lyrics" in sql -> listOf(
                    mapOf("id" to "s1", "lyrics" to "[00:10.00]Hola", "source" to "LRCLIB")
                )
                "FROM search_history" in sql -> listOf(
                    mapOf("query" to "bad bunny")
                )
                else -> emptyList()
            }
        }

        val bundle = ForeignSqliteBackupParser.parse(reader, setOf("settings.xml", "song.db"))
        assertEquals(BackupSourceFormat.ARCHIVETUNE, bundle.sourceFormat)
        assertEquals(2, bundle.playlists.size)
        assertEquals("Gym", bundle.playlists[0].name)
        assertEquals(listOf("Monaco", "PERRO NEGRO"), bundle.playlists[0].tracks.map { it.title })
        assertEquals("Bad Bunny, Feid", bundle.playlists[0].tracks[1].artist)
        assertEquals(1, bundle.favorites.size)
        assertEquals("s1", bundle.favorites[0].id)
        assertEquals(1, bundle.playEvents.size)
        assertEquals(1, bundle.lyrics.size)
        assertEquals(listOf("bad bunny"), bundle.searchHistory)
    }

    @Test
    fun `parses Echo Music and Metrolist specific tables`() {
        val echoReader = FakeBackupTableReader(
            columns = mapOf(
                "song" to setOf("id", "title", "duration", "liked"),
                "beat_info" to setOf("songId", "bpm"),
                "song_play_stats" to setOf("trackKey", "title", "artist", "videoId", "artworkUrl", "totalPlayTimeMs", "playCount", "lastPlayedAtMillis"),
                "recognition_history" to setOf("id", "title", "artist", "album", "coverArtUrl", "shazamUrl", "recognizedAt")
            )
        ) { sql ->
            when {
                "FROM song_play_stats" in sql -> listOf(
                    mapOf("videoId" to "v1", "title" to "Song 1", "artist" to "Artist 1", "artworkUrl" to "", "totalPlayTimeMs" to 90_000L, "playCount" to 3L, "lastPlayedAtMillis" to 1234L)
                )
                "FROM recognition_history" in sql -> listOf(
                    mapOf("title" to "Shazam Track", "artist" to "Artist X", "album" to "Alb", "coverArtUrl" to "https://c", "shazamUrl" to "https://s", "recognizedAt" to 555L)
                )
                else -> emptyList()
            }
        }
        val echoBundle = ForeignSqliteBackupParser.parse(echoReader, setOf("song.db"))
        assertEquals(BackupSourceFormat.ECHO_MUSIC, echoBundle.sourceFormat)
        assertEquals(1, echoBundle.watchHistory.size)
        assertEquals(3, echoBundle.watchHistory[0].playCount)
        assertEquals(1, echoBundle.recognitions.size)

        val metroReader = FakeBackupTableReader(
            columns = mapOf(
                "song" to setOf("id", "title", "duration", "liked"),
                "history_snapshot" to setOf("eventId", "title")
            )
        ) { emptyList() }
        val metroBundle = ForeignSqliteBackupParser.parse(metroReader, setOf("backup.json", "song.db"))
        assertEquals(BackupSourceFormat.METROLIST, metroBundle.sourceFormat)
    }

    @Test
    fun `parses SimpMusic sqlite with JSON artistName local playlists and playback events`() {
        val reader = FakeBackupTableReader(
            columns = mapOf(
                "song" to setOf("videoId", "title", "artistName", "albumName", "durationSeconds", "thumbnails", "liked", "totalPlayTime", "videoType"),
                "local_playlist" to setOf("id", "title", "tracks"),
                "pair_song_local_playlist" to setOf("id", "playlistId", "songId", "position"),
                "playback_event" to setOf("eventId", "timestamp", "videoId", "listenedSecond")
            )
        ) { sql ->
            when {
                "FROM song" in sql -> listOf(
                    mapOf("videoId" to "simp1234567", "title" to "Dakiti", "artistName" to "[\"Bad Bunny\",\"Jhayco\"]", "albumName" to "El Último Tour", "durationSeconds" to 205L, "thumbnails" to "https://t", "liked" to 1L, "totalPlayTime" to 400L, "videoType" to "SONG")
                )
                "FROM pair_song_local_playlist" in sql -> listOf(
                    mapOf("playlistId" to 10L, "songId" to "simp1234567", "position" to 0L)
                )
                "FROM local_playlist" in sql -> listOf(
                    mapOf("id" to 10L, "title" to "Simp Mix", "tracks" to "[]")
                )
                "FROM playback_event" in sql -> listOf(
                    mapOf("videoId" to "simp1234567", "timestamp" to 1_700_000_000_000L, "listenedSecond" to 150L)
                )
                else -> emptyList()
            }
        }

        val bundle = ForeignSqliteBackupParser.parse(reader, setOf("Music Database", "settings.preferences_pb"))
        assertEquals(BackupSourceFormat.SIMPMUSIC, bundle.sourceFormat)
        assertEquals(1, bundle.playlists.size)
        assertEquals("Simp Mix", bundle.playlists[0].name)
        assertEquals("Bad Bunny, Jhayco", bundle.playlists[0].tracks[0].artist)
        assertEquals(205_000L, bundle.playlists[0].tracks[0].durationMs)
        assertEquals(1, bundle.favorites.size)
        assertEquals(1, bundle.playEvents.size)
        assertEquals(150_000L, bundle.playEvents[0].playTimeMs)
    }

    @Test
    fun `parses SimpMusic JSON v1 and TSuki JSON v2 round trip and rejects zip slip`() {
        val simpJson = """
            {
              "songs": [
                {"videoId": "abc12345678", "title": "Song A", "artistName": ["Art 1", "Art 2"], "durationSeconds": 180}
              ],
              "playlists": [
                {"title": "Exported", "videoIds": ["abc12345678"]}
              ]
            }
        """.trimIndent()
        val parsedSimp = UniversalBackupCodec.parseJson(simpJson)
        assertNotNull(parsedSimp)
        assertEquals(BackupSourceFormat.SIMPMUSIC_JSON, parsedSimp!!.sourceFormat)
        assertEquals("Art 1, Art 2", parsedSimp.playlists[0].tracks[0].artist)

        val original = BackupBundle(
            sourceFormat = BackupSourceFormat.TSUKI_JSON,
            exportedAt = 1_700_000_000_000L,
            playlists = listOf(BackupPlaylist("Roadtrip", listOf(MediaTrack(id = "v1", videoId = "v1", title = "T1", artist = "A1", durationMs = 120_000L)))),
            favorites = listOf(MediaTrack(id = "v1", videoId = "v1", title = "T1", artist = "A1")),
            watchHistory = listOf(WatchHistoryEntry("v1", "T1", "A1", null, false, 4, 999L, 300_000L)),
            playEvents = listOf(BackupPlayEvent("v1", "T1", "A1", null, 999L, 60_000L)),
            recognitions = listOf(RecognitionEntry("T1", "A1", "Alb", null, null, 888L)),
            trackTags = listOf(TrackTagEntry("v1", "T1", "A1", "Energetic", 777L)),
            lyrics = listOf(BackupLyricsEntry("v1", "T1", "A1", "[00:01.00]Hi", "LRCLIB", 150)),
            searchHistory = listOf("bad bunny"),
            subscriptions = listOf(BackupSubscription("UC123", "Channel", null))
        )
        val encoded = UniversalBackupCodec.encodeTsukiJson(original)
        val decoded = UniversalBackupCodec.parseJson(encoded)!!
        assertEquals(original.playlists.size, decoded.playlists.size)
        assertEquals("Roadtrip", decoded.playlists[0].name)
        assertEquals(1, decoded.playEvents.size)
        assertEquals(150, decoded.lyrics[0].offsetMs)
        assertEquals(listOf("bad bunny"), decoded.searchHistory)
        assertEquals("UC123", decoded.subscriptions[0].channelId)

        assertFalse(UniversalBackupCodec.validateZipEntryPath("../../evil.db"))
        assertFalse(UniversalBackupCodec.validateZipEntryPath("/etc/passwd"))
        assertTrue(UniversalBackupCodec.validateZipEntryPath("song.db"))
    }

    @Test
    fun `encodeTsukiJson round trip preserves all blocks including settings and discord section`() {
        val settingsObj = buildJsonObject {
            put("player", buildJsonObject {
                put("audio_quality", buildJsonObject { put("t", "s"); put("v", "HIGH") })
            })
            put("discord", buildJsonObject {
                put("discord_token", buildJsonObject { put("t", "s"); put("v", "secret.token") })
            })
        }
        val original = BackupBundle(
            sourceFormat = BackupSourceFormat.TSUKI_JSON,
            exportedAt = 1_710_000_000_000L,
            playlists = listOf(BackupPlaylist("Focus", listOf(MediaTrack(id = "vid12345678", videoId = "vid12345678", title = "Song", artist = "Artist", durationMs = 200_000L)))),
            favorites = listOf(MediaTrack(id = "vid12345678", videoId = "vid12345678", title = "Song", artist = "Artist")),
            watchHistory = listOf(WatchHistoryEntry("vid12345678", "Song", "Artist", null, false, 7, 12345L, 420_000L)),
            playEvents = listOf(BackupPlayEvent("vid12345678", "Song", "Artist", null, 12345L, 95_000L)),
            recognitions = listOf(RecognitionEntry("Song", "Artist", "Alb", null, null, 222L)),
            trackTags = listOf(TrackTagEntry("vid12345678", "Song", "Artist", "Chill", 333L)),
            lyrics = listOf(BackupLyricsEntry("vid12345678", "Song", "Artist", "[00:05.00]Line", "LRCLIB", -250)),
            searchHistory = listOf("lofi", "synthwave"),
            subscriptions = listOf(BackupSubscription("UC999", "Artist Channel", "https://img")),
            settings = settingsObj
        )

        val decoded = UniversalBackupCodec.parseJson(UniversalBackupCodec.encodeTsukiJson(original))
        assertNotNull(decoded)
        val parsed = decoded!!
        assertEquals(original.playlists.size, parsed.playlists.size)
        assertEquals(original.favorites.size, parsed.favorites.size)
        assertEquals(original.watchHistory.size, parsed.watchHistory.size)
        assertEquals(7, parsed.watchHistory[0].playCount)
        assertEquals(original.playEvents.size, parsed.playEvents.size)
        assertEquals(original.recognitions.size, parsed.recognitions.size)
        assertEquals(original.trackTags.size, parsed.trackTags.size)
        assertEquals(original.lyrics.size, parsed.lyrics.size)
        assertEquals(-250, parsed.lyrics[0].offsetMs)
        assertEquals(original.searchHistory, parsed.searchHistory)
        assertEquals(original.subscriptions, parsed.subscriptions)
        val parsedSettings = parsed.settings
        assertNotNull(parsedSettings)
        assertEquals(
            "secret.token",
            parsedSettings!!["discord"]!!.jsonObject["discord_token"]!!.jsonObject["v"]!!.jsonPrimitive.content
        )
    }

    @Test
    fun `filterBundle respects each BackupExportOptions toggle`() {
        val full = BackupBundle(
            sourceFormat = BackupSourceFormat.TSUKI_ZIP,
            playlists = listOf(BackupPlaylist("P1", emptyList())),
            favorites = listOf(MediaTrack(id = "v1", title = "T1", artist = "A1")),
            watchHistory = listOf(WatchHistoryEntry("v1", "T1", "A1", null, false, 2, 100L, 50_000L)),
            playEvents = listOf(BackupPlayEvent("v1", "T1", "A1", null, 100L, 50_000L)),
            recognitions = listOf(RecognitionEntry("T1", "A1", null, null, null, 100L)),
            trackTags = listOf(TrackTagEntry("v1", "T1", "A1", "Mood", 100L)),
            lyrics = listOf(BackupLyricsEntry("v1", "T1", "A1", "[00:01.00]Hi", "LRCLIB", 0)),
            searchHistory = listOf("query"),
            subscriptions = listOf(BackupSubscription("UC1", "Ch", null)),
            settings = JsonObject(emptyMap())
        )

        val none = BackupExportOptions(
            playlists = false,
            favorites = false,
            history = false,
            lyrics = false,
            tags = false,
            recognitions = false,
            searchHistory = false,
            subscriptions = false,
            settings = false,
            credentials = false
        )
        assertFalse(none.hasAnySelection)
        val stripped = BackupManager.filterBundle(full, none)
        assertTrue(stripped.playlists.isEmpty())
        assertTrue(stripped.favorites.isEmpty())
        assertTrue(stripped.watchHistory.isEmpty())
        assertTrue(stripped.playEvents.isEmpty())
        assertTrue(stripped.lyrics.isEmpty())
        assertTrue(stripped.trackTags.isEmpty())
        assertTrue(stripped.recognitions.isEmpty())
        assertTrue(stripped.searchHistory.isEmpty())
        assertTrue(stripped.subscriptions.isEmpty())
        assertNull(stripped.settings)

        val onlyLyricsAndCreds = BackupManager.filterBundle(full, none.copy(lyrics = true, credentials = true))
        assertEquals(1, onlyLyricsAndCreds.lyrics.size)
        assertNotNull(onlyLyricsAndCreds.settings)
        assertTrue(onlyLyricsAndCreds.playlists.isEmpty())
        assertTrue(onlyLyricsAndCreds.favorites.isEmpty())
    }

    @Test
    fun `writeTsukiZip contains only tsuki_backup json and omits legacy compatibility entries`() {
        val bundle = BackupBundle(
            sourceFormat = BackupSourceFormat.TSUKI_ZIP,
            playlists = listOf(BackupPlaylist("Mix", listOf(MediaTrack(id = "abc12345678", videoId = "abc12345678", title = "Track", artist = "Art")))),
            lyrics = listOf(BackupLyricsEntry("abc12345678", "Track", "Art", "[00:02.00]Hello", "LRCLIB", 100))
        )
        val out = ByteArrayOutputStream()
        BackupManager.writeTsukiZip(bundle, out)

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        assertEquals(setOf("tsuki_backup.json"), entries.keys)
        assertFalse(entries.containsKey("backup.json"))
        assertFalse(entries.containsKey("song.db"))

        val decoded = UniversalBackupCodec.parseJson(entries["tsuki_backup.json"]!!)
        assertNotNull(decoded)
        assertEquals("Mix", decoded!!.playlists[0].name)
        assertEquals(100, decoded.lyrics[0].offsetMs)
    }

    @Test
    fun `formatImportSnackbarMessage omits sourceFormat name`() {
        val summary = ImportSummary(
            playlistsImported = 2,
            tracksImported = 10,
            favoritesImported = 5,
            watchHistoryImported = 3,
            recognitionsImported = 1,
            tagsImported = 1,
            sourceFormat = BackupSourceFormat.ARCHIVETUNE
        )
        val message = formatImportSnackbarMessage("Importadas 2 playlists", summary)
        assertEquals("Importadas 2 playlists", message)
        assertFalse(message.contains("ARCHIVETUNE", ignoreCase = true))
    }
}
