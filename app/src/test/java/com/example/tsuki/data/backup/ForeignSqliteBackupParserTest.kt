package com.example.tsuki.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ForeignSqliteBackupParserTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class MemoryReader(private val tables: Map<String, List<Map<String, Any?>>>) : BackupTableReader {
        override fun tableNames(): Set<String> = tables.keys
        override fun columnNames(table: String): Set<String> = tables[table]?.firstOrNull()?.keys.orEmpty()
        override fun queryRows(sql: String): List<Map<String, Any?>> {
            val match = Regex("SELECT (.+) FROM (\\w+).*").matchEntire(sql.trim()) ?: error("SQL inesperado: $sql")
            val columns = match.groupValues[1].split(", ")
            val table = match.groupValues[2]
            check(columnNames(table).containsAll(columns)) { "Columna inexistente: $sql" }
            return tables.getValue(table).map { row -> columns.associateWith { row[it] } }
        }
    }

    private fun innerTune(vararg extra: Pair<String, List<Map<String, Any?>>>) = MemoryReader(
        mapOf(
            "song" to listOf(mapOf("id" to "aaaaaaaaaaa", "title" to "Uno", "liked" to 1L, "totalPlayTime" to 9_000L)),
            "playlist" to listOf(mapOf("id" to "p1", "name" to "Mix")),
            "playlist_song_map" to listOf(mapOf("playlistId" to "p1", "songId" to "aaaaaaaaaaa")),
            "event" to listOf(
                mapOf("songId" to "aaaaaaaaaaa", "timestamp" to 1_000L, "playTime" to 4_000L),
                mapOf("songId" to "aaaaaaaaaaa", "timestamp" to 2_000L, "playTime" to 5_000L)
            )
        ) + extra
    )

    @Test
    fun `detects each InnerTune app and tolerates missing columns`() {
        val cases = listOf(
            Triple(innerTune(), setOf("song.db", "settings.xml"), BackupSourceFormat.ARCHIVETUNE),
            Triple(
                innerTune("library_top_mix" to emptyList()),
                setOf("song.db", "settings.preferences_pb"),
                BackupSourceFormat.ARCHIVETUNE
            ),
            Triple(innerTune(), setOf("song.db", "backup.json", "settings.json"), BackupSourceFormat.METROLIST),
            Triple(innerTune("history_snapshot" to emptyList()), emptySet(), BackupSourceFormat.METROLIST),
            Triple(innerTune(), setOf("song.db", "settings.preferences_pb"), BackupSourceFormat.ECHO_MUSIC),
            Triple(
                innerTune("song_play_stats" to listOf(mapOf("videoId" to "bbbbbbbbbbb", "title" to "Dos"))),
                setOf("song.db"),
                BackupSourceFormat.ECHO_MUSIC
            )
        )
        cases.forEach { (reader, entries, expected) ->
            val bundle = ForeignSqliteBackupParser.parse(reader, entries)
            assertEquals(expected, bundle.sourceFormat)
            assertEquals("Uno", bundle.playlists.single().tracks.single().title)
            assertEquals(1, bundle.favorites.size)
            val history = bundle.watchHistory.first()
            assertEquals(2, history.playCount)
            assertEquals(2_000L, history.lastPlayedTimestamp)
            assertEquals(9_000L, history.watchDurationMs)
        }
    }

    @Test
    fun `parses SimpMusic followed artists playback events and json lyrics`() {
        val bundle = ForeignSqliteBackupParser.parse(
            MemoryReader(
                mapOf(
                    "song" to listOf(mapOf("videoId" to "simp1234567", "title" to "Dakiti", "artistName" to "[\"A\",\"B\"]")),
                    "playback_event" to listOf(
                        mapOf("videoId" to "simp1234567", "timestamp" to 5_000L, "listenedSecond" to 30L)
                    ),
                    "artist" to listOf(
                        mapOf("channelId" to "UC1", "name" to "A", "followed" to 1L),
                        mapOf("channelId" to "UC2", "name" to "B", "followed" to 0L)
                    ),
                    "lyrics" to listOf(
                        mapOf(
                            "videoId" to "simp1234567",
                            "lines" to """[{"startTimeMs":"61230","words":"Hola"},{"startTimeMs":"62000","words":"Mundo"}]"""
                        )
                    )
                )
            )
        )
        assertEquals(BackupSourceFormat.SIMPMUSIC, bundle.sourceFormat)
        assertEquals(listOf("UC1"), bundle.subscriptions.map { it.channelId })
        assertEquals(5_000L, bundle.watchHistory.single().lastPlayedTimestamp)
        assertEquals(30_000L, bundle.playEvents.single().playTimeMs)
        assertEquals("[01:01.23]Hola\n[01:02.00]Mundo", bundle.lyrics.single().lyricsRaw)
    }

    private val bitChord = """
        {
          "app": "bitchord", "version": 1, "versionName": "1.0", "exportedAt": "2026-05-01T10:00:00.123Z",
          "settings": {
            "theme": {"type": "string", "value": "dark"},
            "search_history": {"type": "string", "value": "[{\"id\":\"q:lofi\",\"title\":\"lofi\"}]"}
          },
          "listening": [
            {"month": "2026-03", "tracks": [
              {"id": "aaaaaaaaaaa", "title": "Uno", "artist": "A", "art": "https://i", "ms": 300000, "plays": 3,
               "last": 1772900000000, "days": {"2026-03-01": {"ms": 200000, "plays": 2}}}
            ]},
            {"month": "2026-04", "tracks": [
              {"id": "aaaaaaaaaaa", "title": "Uno", "artist": "A", "ms": 100000, "plays": 1, "last": 1775500000000},
              {"id": "bbbbbbbbbbb", "title": "Pod", "artist": "B", "ms": 900000, "plays": 1, "last": 1775500000000, "podcast": true}
            ]}
          ]
        }
    """.trimIndent()

    private fun assertBitChord(bundle: BackupBundle) {
        assertEquals(BackupSourceFormat.BITCHORD, bundle.sourceFormat)
        assertEquals(1_777_629_600_000L, bundle.exportedAt)
        assertEquals(2, bundle.watchHistory.size)
        val song = bundle.watchHistory.first()
        assertEquals(4, song.playCount)
        assertEquals(400_000L, song.watchDurationMs)
        assertEquals(1_775_500_000_000L, song.lastPlayedTimestamp)
        assertEquals("https://i", song.artworkUrl)
        assertEquals(4, bundle.playEvents.size)
        assertTrue(bundle.playEvents.all { it.videoId == "aaaaaaaaaaa" })
        assertEquals(400_000L, bundle.playEvents.sumOf { it.playTimeMs })
        assertEquals(4, bundle.playEvents.map { it.timestamp }.distinct().size)
        assertEquals(listOf("lofi"), bundle.searchHistory)
        assertEquals(null, bundle.settings)
    }

    @Test
    fun `parses BitChord backup as plain json and gzip`() {
        val plain = temp.newFile("plain.json").apply { writeText(bitChord) }
        assertBitChord(BackupManager.parseBackupFile(temp.newFolder(), plain))

        val gzip = temp.newFile("backup.json.gz")
        GZIPOutputStream(gzip.outputStream()).use { it.write(bitChord.toByteArray()) }
        assertBitChord(BackupManager.parseBackupFile(temp.newFolder(), gzip))
    }

    @Test
    fun `zip with many media files still finds the data entry`() {
        val zip = temp.newFile("big.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            repeat(100) {
                out.putNextEntry(ZipEntry("download/$it.exo"))
                out.write(byteArrayOf(1))
                out.closeEntry()
            }
            out.putNextEntry(ZipEntry("bitchord-backup.json"))
            out.write(bitChord.toByteArray())
            out.closeEntry()
        }
        val work = temp.newFolder()
        assertBitChord(BackupManager.parseBackupFile(work, zip))
        assertEquals(listOf("bitchord-backup.json"), File(work, "unzipped").list()?.toList())
    }

    @Test
    fun `rejects unrelated files`() {
        listOf("hola", "", "[1]", "{\"foo\":1}").forEach { content ->
            val file = temp.newFile().apply { writeText(content) }
            assertTrue(content, runCatching { BackupManager.parseBackupFile(temp.newFolder(), file) }.isFailure)
        }
    }
}
