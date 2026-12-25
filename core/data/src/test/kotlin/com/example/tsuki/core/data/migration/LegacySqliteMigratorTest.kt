package com.example.tsuki.core.data.migration

import com.example.tsuki.core.data.db.entities.DownloadedTrackEntity
import com.example.tsuki.core.data.db.entities.FavoriteEntity
import com.example.tsuki.core.data.db.entities.LocalPlaylistEntity
import com.example.tsuki.core.data.db.entities.LocalPlaylistSongEntity
import com.example.tsuki.core.data.db.entities.LyricsEntity
import com.example.tsuki.core.data.db.entities.LyricsSyncOffsetEntity
import com.example.tsuki.core.data.db.entities.MonthlyRollupEntity
import com.example.tsuki.core.data.db.entities.PendingScrobbleEntity
import com.example.tsuki.core.data.db.entities.PlayEventEntity
import com.example.tsuki.core.data.db.entities.RecognitionHistoryEntity
import com.example.tsuki.core.data.db.entities.TrackTagEntity
import com.example.tsuki.core.data.db.entities.WatchHistoryEntity
import com.example.tsuki.core.data.db.migration.LegacyMigrationStateStore
import com.example.tsuki.core.data.db.migration.LegacyMigrationTarget
import com.example.tsuki.core.data.db.migration.LegacySqliteMigrator
import com.example.tsuki.core.data.db.migration.LegacyTableSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacySqliteMigratorTest {

    @After
    fun tearDown() {
        LegacySqliteMigrator.enabled = true
    }

    @Test
    fun migratesAllEightLegacyDatabasesAndTwelveTables() {
        val source = FakeLegacyTableSource(
            databases = mapOf(
                LegacySqliteMigrator.DB_FAVORITES to mapOf(
                    "favorites" to listOf(
                        mapOf(
                            "video_id" to "vid1",
                            "title" to "Song 1",
                            "artist" to "Artist 1",
                            "artwork_url" to "https://img/1.jpg",
                            "is_video" to 0L,
                            "added_timestamp" to 1000L
                        )
                    )
                ),
                LegacySqliteMigrator.DB_PLAYLISTS to mapOf(
                    "local_playlists" to listOf(
                        mapOf("id" to 7L, "name" to "Roadtrip", "created_at" to 2000L)
                    ),
                    "local_playlist_songs" to listOf(
                        mapOf("playlist_id" to 7L, "position" to 0L, "track_json" to "{\"id\":\"vid1\"}")
                    )
                ),
                LegacySqliteMigrator.DB_TAGS to mapOf(
                    "track_tags" to listOf(
                        mapOf("video_id" to "vid1", "title" to "Song 1", "artist" to "Artist 1", "mood" to "chill", "updated" to 3000L)
                    )
                ),
                LegacySqliteMigrator.DB_LYRICS to mapOf(
                    "lyrics" to listOf(
                        mapOf(
                            "video_id" to "vid1",
                            "track_title" to "Song 1",
                            "artist" to "Artist 1",
                            "lyrics_raw" to "[00:01.00]Hello",
                            "source" to "LRCLIB",
                            "cached_timestamp" to 4000L
                        ),
                        mapOf(
                            "video_id" to "vid_missing",
                            "track_title" to "Missing",
                            "artist" to "Nobody",
                            "lyrics_raw" to "LYRICS_NOT_FOUND",
                            "source" to "REMOTE",
                            "cached_timestamp" to 4001L
                        )
                    ),
                    "lyrics_sync_offset" to listOf(
                        mapOf("video_id" to "vid1", "offset_ms" to 9999L, "updated_at" to 4100L)
                    )
                ),
                LegacySqliteMigrator.DB_RECOGNITION to mapOf(
                    "recognition_history" to listOf(
                        mapOf("id" to 1L, "title" to "Found", "artist" to "Band", "album" to "LP", "cover_url" to null, "shazam_url" to "https://shazam", "created_at" to 5000L)
                    )
                ),
                LegacySqliteMigrator.DB_DOWNLOADS to mapOf(
                    "downloaded_tracks" to listOf(
                        mapOf(
                            "video_id" to "vid1",
                            "title" to "Song 1",
                            "artist" to "Artist 1",
                            "artwork_url" to null,
                            "duration_ms" to 180000L,
                            "file_path" to "/tmp/song.m4a",
                            "media_type" to "LOCAL_AUDIO",
                            "is_video" to 0L,
                            "file_size" to 4096L,
                            "downloaded_at" to 6000L
                        )
                    )
                ),
                LegacySqliteMigrator.DB_HISTORY to mapOf(
                    "watch_history" to listOf(
                        mapOf(
                            "video_id" to "vid1",
                            "title" to "Song 1",
                            "artist" to "Artist 1",
                            "artwork_url" to null,
                            "is_video" to 0L,
                            "play_count" to 5L,
                            "last_played" to 7000L,
                            "watch_duration" to 90000L
                        )
                    ),
                    "play_events" to listOf(
                        mapOf(
                            "id" to 11L,
                            "video_id" to "vid1",
                            "title" to "Song 1",
                            "artist" to "Artist 1",
                            "artwork_url" to null,
                            "timestamp" to 7100L,
                            "play_time_ms" to 60000L
                        )
                    ),
                    "monthly_rollups" to listOf(
                        mapOf(
                            "month_start_ms" to 1704067200000L,
                            "total_time_ms" to 120000L,
                            "total_plays" to 2L,
                            "unique_songs" to 1L,
                            "unique_artists" to 1L,
                            "top_songs_json" to "[]",
                            "top_artists_json" to "[]",
                            "updated_at_ms" to 7200L
                        )
                    )
                ),
                LegacySqliteMigrator.DB_SCROBBLES to mapOf(
                    "pending_scrobbles" to listOf(
                        mapOf(
                            "id" to 3L,
                            "service" to "LASTFM",
                            "title" to "Song 1",
                            "artist" to "Artist 1",
                            "album" to null,
                            "duration_seconds" to 180L,
                            "timestamp_seconds" to 1700000000L,
                            "retry_count" to 1L,
                            "created_at_ms" to 8000L
                        )
                    )
                )
            )
        )
        val target = FakeLegacyMigrationTarget()
        val stateStore = FakeStateStore()

        val report = LegacySqliteMigrator.migrateAll(source, target, stateStore)

        assertEquals(8, report.migratedDatabases.size)
        assertTrue(report.failedDatabases.isEmpty())
        assertEquals(12, report.totalRowsImported)
        assertEquals(1, target.favorites.size)
        assertEquals(1, target.playlists.size)
        assertEquals(1, target.playlistSongs.size)
        assertEquals(1, target.trackTags.size)
        assertEquals(1, target.lyrics.size)
        assertEquals(5000L, target.lyricsOffsets.single().offsetMs)
        assertEquals(1, target.recognitions.size)
        assertEquals(1, target.downloads.size)
        assertEquals(1, target.watchHistory.size)
        assertEquals(1, target.playEvents.size)
        assertEquals("", target.playEvents.single().album)
        assertEquals(null, target.playEvents.single().sessionId)
        assertEquals(1, target.rollups.size)
        assertEquals(1, target.scrobbles.size)

        val secondRun = LegacySqliteMigrator.migrateAll(source, target, stateStore)
        assertTrue(secondRun.migratedDatabases.isEmpty())
        assertEquals(8, secondRun.skippedDatabases.size)
        assertEquals(0, secondRun.totalRowsImported)
    }

    @Test
    fun isolatesCorruptedLegacyDatabaseAndMigratesHealthyOnes() {
        val source = FakeLegacyTableSource(
            databases = mapOf(
                LegacySqliteMigrator.DB_FAVORITES to mapOf(
                    "favorites" to listOf(
                        mapOf("video_id" to "v1", "title" to "T", "artist" to "A", "added_timestamp" to 1L)
                    )
                ),
                LegacySqliteMigrator.DB_TAGS to mapOf("track_tags" to emptyList())
            ),
            failingDatabases = setOf(LegacySqliteMigrator.DB_TAGS)
        )
        val target = FakeLegacyMigrationTarget()
        val stateStore = FakeStateStore()

        val report = LegacySqliteMigrator.migrateAll(source, target, stateStore)

        assertTrue(LegacySqliteMigrator.DB_FAVORITES in report.migratedDatabases)
        assertTrue(LegacySqliteMigrator.DB_TAGS in report.failedDatabases)
        assertFalse(stateStore.isMigrated(LegacySqliteMigrator.DB_TAGS))
        assertTrue(stateStore.isMigrated(LegacySqliteMigrator.DB_FAVORITES))
        assertEquals(1, target.favorites.size)
    }

    @Test
    fun respectsDisabledFlag() {
        LegacySqliteMigrator.enabled = false
        val source = FakeLegacyTableSource(
            databases = mapOf(
                LegacySqliteMigrator.DB_FAVORITES to mapOf(
                    "favorites" to listOf(mapOf("video_id" to "v1", "title" to "T", "artist" to "A", "added_timestamp" to 1L))
                )
            )
        )
        val target = FakeLegacyMigrationTarget()
        val stateStore = FakeStateStore()

        val report = LegacySqliteMigrator.migrateAll(source, target, stateStore)

        assertTrue(report.migratedDatabases.isEmpty())
        assertTrue(target.favorites.isEmpty())
        assertFalse(stateStore.isMigrated(LegacySqliteMigrator.DB_FAVORITES))
    }

    private class FakeLegacyTableSource(
        private val databases: Map<String, Map<String, List<Map<String, Any?>>>>,
        private val failingDatabases: Set<String> = emptySet()
    ) : LegacyTableSource {
        override fun hasDatabase(dbName: String): Boolean = dbName in databases

        override fun readTable(dbName: String, tableName: String): List<Map<String, Any?>> {
            if (dbName in failingDatabases) throw IllegalStateException("Corrupt DB $dbName")
            return databases[dbName]?.get(tableName).orEmpty()
        }
    }

    private class FakeStateStore : LegacyMigrationStateStore {
        private val migrated = mutableSetOf<String>()
        override fun isMigrated(dbName: String): Boolean = dbName in migrated
        override fun markMigrated(dbName: String) {
            migrated.add(dbName)
        }
    }

    private class FakeLegacyMigrationTarget : LegacyMigrationTarget {
        val favorites = mutableListOf<FavoriteEntity>()
        val playlists = mutableListOf<LocalPlaylistEntity>()
        val playlistSongs = mutableListOf<LocalPlaylistSongEntity>()
        val trackTags = mutableListOf<TrackTagEntity>()
        val lyrics = mutableListOf<LyricsEntity>()
        val lyricsOffsets = mutableListOf<LyricsSyncOffsetEntity>()
        val recognitions = mutableListOf<RecognitionHistoryEntity>()
        val downloads = mutableListOf<DownloadedTrackEntity>()
        val watchHistory = mutableListOf<WatchHistoryEntity>()
        val playEvents = mutableListOf<PlayEventEntity>()
        val rollups = mutableListOf<MonthlyRollupEntity>()
        val scrobbles = mutableListOf<PendingScrobbleEntity>()

        override fun runInTransaction(block: () -> Unit) = block()
        override fun insertFavoritesIgnore(rows: List<FavoriteEntity>) { favorites.addAll(rows) }
        override fun insertPlaylistsIgnore(rows: List<LocalPlaylistEntity>) { playlists.addAll(rows) }
        override fun insertPlaylistSongsIgnore(rows: List<LocalPlaylistSongEntity>) { playlistSongs.addAll(rows) }
        override fun insertTrackTagsIgnore(rows: List<TrackTagEntity>) { trackTags.addAll(rows) }
        override fun insertLyricsIgnore(rows: List<LyricsEntity>) { lyrics.addAll(rows) }
        override fun insertLyricsOffsetsIgnore(rows: List<LyricsSyncOffsetEntity>) { lyricsOffsets.addAll(rows) }
        override fun insertRecognitionsIgnore(rows: List<RecognitionHistoryEntity>) { recognitions.addAll(rows) }
        override fun insertDownloadsIgnore(rows: List<DownloadedTrackEntity>) { downloads.addAll(rows) }
        override fun insertWatchHistoryIgnore(rows: List<WatchHistoryEntity>) { watchHistory.addAll(rows) }
        override fun insertPlayEventsIgnore(rows: List<PlayEventEntity>) { playEvents.addAll(rows) }
        override fun insertMonthlyRollupsIgnore(rows: List<MonthlyRollupEntity>) { rollups.addAll(rows) }
        override fun insertPendingScrobblesIgnore(rows: List<PendingScrobbleEntity>) { scrobbles.addAll(rows) }
    }
}
