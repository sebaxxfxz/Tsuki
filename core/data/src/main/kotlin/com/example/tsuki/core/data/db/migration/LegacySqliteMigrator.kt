package com.example.tsuki.core.data.db.migration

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

interface LegacyTableSource {
    fun hasDatabase(dbName: String): Boolean
    fun readTable(dbName: String, tableName: String): List<Map<String, Any?>>
}

interface LegacyMigrationStateStore {
    fun isMigrated(dbName: String): Boolean
    fun markMigrated(dbName: String)
}

interface LegacyMigrationTarget {
    fun runInTransaction(block: () -> Unit)
    fun insertFavoritesIgnore(rows: List<FavoriteEntity>)
    fun insertPlaylistsIgnore(rows: List<LocalPlaylistEntity>)
    fun insertPlaylistSongsIgnore(rows: List<LocalPlaylistSongEntity>)
    fun insertTrackTagsIgnore(rows: List<TrackTagEntity>)
    fun insertLyricsIgnore(rows: List<LyricsEntity>)
    fun insertLyricsOffsetsIgnore(rows: List<LyricsSyncOffsetEntity>)
    fun insertRecognitionsIgnore(rows: List<RecognitionHistoryEntity>)
    fun insertDownloadsIgnore(rows: List<DownloadedTrackEntity>)
    fun insertWatchHistoryIgnore(rows: List<WatchHistoryEntity>)
    fun insertPlayEventsIgnore(rows: List<PlayEventEntity>)
    fun insertMonthlyRollupsIgnore(rows: List<MonthlyRollupEntity>)
    fun insertPendingScrobblesIgnore(rows: List<PendingScrobbleEntity>)
}

data class LegacyMigrationReport(
    val migratedDatabases: Set<String>,
    val skippedDatabases: Set<String>,
    val failedDatabases: Set<String>,
    val totalRowsImported: Int
)

object LegacySqliteMigrator {
    const val DB_FAVORITES = "tsuki_favorites.db"
    const val DB_PLAYLISTS = "tsuki_playlists.db"
    const val DB_TAGS = "tsuki_tags.db"
    const val DB_LYRICS = "lyrics.db"
    const val DB_RECOGNITION = "tsuki_recognition.db"
    const val DB_DOWNLOADS = "tsuki_downloads.db"
    const val DB_HISTORY = "tsuki_history.db"
    const val DB_SCROBBLES = "tsuki_scrobbles.db"

    val ALL_LEGACY_DATABASES: List<String> = listOf(
        DB_FAVORITES,
        DB_PLAYLISTS,
        DB_TAGS,
        DB_LYRICS,
        DB_RECOGNITION,
        DB_DOWNLOADS,
        DB_HISTORY,
        DB_SCROBBLES
    )

    @Volatile
    var enabled: Boolean = true

    fun migrateAll(
        source: LegacyTableSource,
        target: LegacyMigrationTarget,
        stateStore: LegacyMigrationStateStore
    ): LegacyMigrationReport {
        if (!enabled) {
            return LegacyMigrationReport(emptySet(), ALL_LEGACY_DATABASES.toSet(), emptySet(), 0)
        }
        val migrated = LinkedHashSet<String>()
        val skipped = LinkedHashSet<String>()
        val failed = LinkedHashSet<String>()
        var importedCount = 0

        for (dbName in ALL_LEGACY_DATABASES) {
            if (stateStore.isMigrated(dbName)) {
                skipped.add(dbName)
                continue
            }
            if (!source.hasDatabase(dbName)) {
                stateStore.markMigrated(dbName)
                skipped.add(dbName)
                continue
            }
            val result = runCatching { migrateSingle(dbName, source, target) }
            if (result.isSuccess) {
                stateStore.markMigrated(dbName)
                migrated.add(dbName)
                importedCount += result.getOrDefault(0)
            } else {
                failed.add(dbName)
            }
        }

        return LegacyMigrationReport(
            migratedDatabases = migrated,
            skippedDatabases = skipped,
            failedDatabases = failed,
            totalRowsImported = importedCount
        )
    }

    private fun migrateSingle(
        dbName: String,
        source: LegacyTableSource,
        target: LegacyMigrationTarget
    ): Int {
        return when (dbName) {
            DB_FAVORITES -> {
                val rows = source.readTable(dbName, "favorites").mapNotNull { row ->
                    val videoId = row.str("video_id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    FavoriteEntity(
                        videoId = videoId,
                        title = row.str("title").orEmpty(),
                        artist = row.str("artist").orEmpty(),
                        artworkUrl = row.str("artwork_url"),
                        isVideo = row.int("is_video", 0),
                        addedTimestamp = row.long("added_timestamp", 0L)
                    )
                }
                target.runInTransaction { target.insertFavoritesIgnore(rows) }
                rows.size
            }
            DB_PLAYLISTS -> {
                val playlists = source.readTable(dbName, "local_playlists").mapNotNull { row ->
                    val id = row.longOrNull("id") ?: return@mapNotNull null
                    LocalPlaylistEntity(
                        id = id,
                        name = row.str("name").orEmpty(),
                        createdAt = row.long("created_at", 0L)
                    )
                }
                val songs = source.readTable(dbName, "local_playlist_songs").mapNotNull { row ->
                    val playlistId = row.longOrNull("playlist_id") ?: return@mapNotNull null
                    val position = row.intOrNull("position") ?: return@mapNotNull null
                    val trackJson = row.str("track_json")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    LocalPlaylistSongEntity(
                        playlistId = playlistId,
                        position = position,
                        trackJson = trackJson
                    )
                }
                target.runInTransaction {
                    target.insertPlaylistsIgnore(playlists)
                    target.insertPlaylistSongsIgnore(songs)
                }
                playlists.size + songs.size
            }
            DB_TAGS -> {
                val rows = source.readTable(dbName, "track_tags").mapNotNull { row ->
                    val videoId = row.str("video_id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    TrackTagEntity(
                        videoId = videoId,
                        title = row.str("title").orEmpty(),
                        artist = row.str("artist").orEmpty(),
                        mood = row.str("mood").orEmpty(),
                        updated = row.long("updated", 0L)
                    )
                }
                target.runInTransaction { target.insertTrackTagsIgnore(rows) }
                rows.size
            }
            DB_LYRICS -> {
                val lyricsRows = source.readTable(dbName, "lyrics").mapNotNull { row ->
                    val videoId = row.str("video_id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val raw = row.str("lyrics_raw")?.takeIf { it.isNotBlank() && it != "LYRICS_NOT_FOUND" }
                        ?: return@mapNotNull null
                    LyricsEntity(
                        videoId = videoId,
                        trackTitle = row.str("track_title").orEmpty(),
                        artist = row.str("artist").orEmpty(),
                        lyricsRaw = raw,
                        source = row.str("source")?.ifBlank { "REMOTE" } ?: "REMOTE",
                        cachedTimestamp = row.long("cached_timestamp", 0L)
                    )
                }
                val offsetRows = source.readTable(dbName, "lyrics_sync_offset").mapNotNull { row ->
                    val videoId = row.str("video_id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    LyricsSyncOffsetEntity(
                        videoId = videoId,
                        offsetMs = row.long("offset_ms", 0L).coerceIn(-5000L, 5000L),
                        updatedAt = row.long("updated_at", 0L)
                    )
                }
                target.runInTransaction {
                    target.insertLyricsIgnore(lyricsRows)
                    target.insertLyricsOffsetsIgnore(offsetRows)
                }
                lyricsRows.size + offsetRows.size
            }
            DB_RECOGNITION -> {
                val rows = source.readTable(dbName, "recognition_history").mapNotNull { row ->
                    val title = row.str("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    RecognitionHistoryEntity(
                        id = row.long("id", 0L),
                        title = title,
                        artist = row.str("artist").orEmpty(),
                        album = row.str("album"),
                        coverUrl = row.str("cover_url"),
                        shazamUrl = row.str("shazam_url"),
                        createdAt = row.long("created_at", 0L)
                    )
                }
                target.runInTransaction { target.insertRecognitionsIgnore(rows) }
                rows.size
            }
            DB_DOWNLOADS -> {
                val rows = source.readTable(dbName, "downloaded_tracks").mapNotNull { row ->
                    val videoId = row.str("video_id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val filePath = row.str("file_path")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    DownloadedTrackEntity(
                        videoId = videoId,
                        title = row.str("title").orEmpty(),
                        artist = row.str("artist").orEmpty(),
                        artworkUrl = row.str("artwork_url"),
                        durationMs = row.long("duration_ms", 0L),
                        filePath = filePath,
                        mediaType = row.str("media_type").orEmpty().ifBlank { "LOCAL_AUDIO" },
                        isVideo = row.int("is_video", 0),
                        fileSize = row.long("file_size", 0L),
                        downloadedAt = row.long("downloaded_at", 0L)
                    )
                }
                target.runInTransaction { target.insertDownloadsIgnore(rows) }
                rows.size
            }
            DB_HISTORY -> {
                val historyRows = source.readTable(dbName, "watch_history").mapNotNull { row ->
                    val videoId = row.str("video_id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    WatchHistoryEntity(
                        videoId = videoId,
                        title = row.str("title").orEmpty(),
                        artist = row.str("artist").orEmpty(),
                        artworkUrl = row.str("artwork_url"),
                        isVideo = row.int("is_video", 0),
                        playCount = row.int("play_count", 1),
                        lastPlayed = row.long("last_played", 0L),
                        watchDuration = row.long("watch_duration", 0L)
                    )
                }
                val playEventRows = source.readTable(dbName, "play_events").mapNotNull { row ->
                    val videoId = row.str("video_id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    PlayEventEntity(
                        id = row.long("id", 0L),
                        videoId = videoId,
                        title = row.str("title").orEmpty(),
                        artist = row.str("artist").orEmpty(),
                        artworkUrl = row.str("artwork_url"),
                        timestamp = row.long("timestamp", 0L),
                        playTimeMs = row.long("play_time_ms", 0L),
                        sessionId = row.str("session_id"),
                        album = row.str("album").orEmpty()
                    )
                }
                val rollupRows = source.readTable(dbName, "monthly_rollups").mapNotNull { row ->
                    val monthStartMs = row.longOrNull("month_start_ms") ?: return@mapNotNull null
                    MonthlyRollupEntity(
                        monthStartMs = monthStartMs,
                        totalTimeMs = row.long("total_time_ms", 0L),
                        totalPlays = row.int("total_plays", 0),
                        uniqueSongs = row.int("unique_songs", 0),
                        uniqueArtists = row.int("unique_artists", 0),
                        topSongsJson = row.str("top_songs_json")?.ifBlank { "[]" } ?: "[]",
                        topArtistsJson = row.str("top_artists_json")?.ifBlank { "[]" } ?: "[]",
                        updatedAtMs = row.long("updated_at_ms", 0L)
                    )
                }
                target.runInTransaction {
                    target.insertWatchHistoryIgnore(historyRows)
                    target.insertPlayEventsIgnore(playEventRows)
                    target.insertMonthlyRollupsIgnore(rollupRows)
                }
                historyRows.size + playEventRows.size + rollupRows.size
            }
            DB_SCROBBLES -> {
                val rows = source.readTable(dbName, "pending_scrobbles").mapNotNull { row ->
                    val title = row.str("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    PendingScrobbleEntity(
                        id = row.long("id", 0L),
                        service = row.str("service").orEmpty().ifBlank { "LASTFM" },
                        title = title,
                        artist = row.str("artist").orEmpty(),
                        album = row.str("album"),
                        durationSeconds = row.long("duration_seconds", 0L),
                        timestampSeconds = row.long("timestamp_seconds", 0L),
                        retryCount = row.int("retry_count", 0),
                        createdAtMs = row.long("created_at_ms", 0L)
                    )
                }
                target.runInTransaction { target.insertPendingScrobblesIgnore(rows) }
                rows.size
            }
            else -> 0
        }
    }

    private fun Map<String, Any?>.str(key: String): String? = this[key]?.toString()

    private fun Map<String, Any?>.longOrNull(key: String): Long? = when (val value = this[key]) {
        is Long -> value
        is Int -> value.toLong()
        is Number -> value.toLong()
        is String -> value.toLongOrNull()
        else -> null
    }

    private fun Map<String, Any?>.long(key: String, default: Long): Long = longOrNull(key) ?: default

    private fun Map<String, Any?>.intOrNull(key: String): Int? = when (val value = this[key]) {
        is Int -> value
        is Long -> value.toInt()
        is Number -> value.toInt()
        is String -> value.toIntOrNull()
        else -> null
    }

    private fun Map<String, Any?>.int(key: String, default: Int): Int = intOrNull(key) ?: default
}
