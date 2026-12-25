package com.example.tsuki.core.data.db.migration

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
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

class AndroidLegacyTableSource(private val context: Context) : LegacyTableSource {
    override fun hasDatabase(dbName: String): Boolean {
        val dbFile = context.getDatabasePath(dbName)
        return dbFile.exists() && dbFile.isFile && dbFile.length() > 0L
    }

    override fun readTable(dbName: String, tableName: String): List<Map<String, Any?>> {
        val dbFile = context.getDatabasePath(dbName)
        if (!dbFile.exists()) return emptyList()
        val db = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        )
        return try {
            val tableExists = db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
                arrayOf(tableName)
            ).use { it.moveToFirst() }
            if (!tableExists) return emptyList()

            val safeTable = tableName.replace("\"", "\"\"")
            val out = ArrayList<Map<String, Any?>>()
            db.rawQuery("SELECT * FROM \"$safeTable\"", null).use { cursor ->
                val cols = cursor.columnNames
                while (cursor.moveToNext()) {
                    val row = LinkedHashMap<String, Any?>(cols.size)
                    for (i in cols.indices) {
                        row[cols[i]] = when (cursor.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> null
                            Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                            Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(i)
                            Cursor.FIELD_TYPE_STRING -> cursor.getString(i)
                            Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(i)
                            else -> cursor.getString(i)
                        }
                    }
                    out.add(row)
                }
            }
            out
        } finally {
            runCatching { db.close() }
        }
    }
}

class SharedPrefsLegacyMigrationStateStore(context: Context) : LegacyMigrationStateStore {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun isMigrated(dbName: String): Boolean = prefs.getBoolean(key(dbName), false)

    override fun markMigrated(dbName: String) {
        prefs.edit().putBoolean(key(dbName), true).apply()
    }

    private fun key(dbName: String): String = "migrated_v1_$dbName"

    companion object {
        private const val PREFS_NAME = "tsuki_room_migration_state"
    }
}

class SupportSqliteMigrationTarget(private val db: SupportSQLiteDatabase) : LegacyMigrationTarget {
    override fun runInTransaction(block: () -> Unit) {
        db.beginTransaction()
        try {
            block()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun insertFavoritesIgnore(rows: List<FavoriteEntity>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                put("video_id", row.videoId)
                put("title", row.title)
                put("artist", row.artist)
                put("artwork_url", row.artworkUrl)
                put("is_video", row.isVideo)
                put("added_timestamp", row.addedTimestamp)
            }
            db.insert("favorites", SQLiteDatabase.CONFLICT_IGNORE, cv)
        }
    }

    override fun insertPlaylistsIgnore(rows: List<LocalPlaylistEntity>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                if (row.id > 0L) put("id", row.id)
                put("name", row.name)
                put("created_at", row.createdAt)
            }
            db.insert("local_playlists", SQLiteDatabase.CONFLICT_IGNORE, cv)
        }
    }

    override fun insertPlaylistSongsIgnore(rows: List<LocalPlaylistSongEntity>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                put("playlist_id", row.playlistId)
                put("position", row.position)
                put("track_json", row.trackJson)
            }
            db.insert("local_playlist_songs", SQLiteDatabase.CONFLICT_IGNORE, cv)
        }
    }

    override fun insertTrackTagsIgnore(rows: List<TrackTagEntity>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                put("video_id", row.videoId)
                put("title", row.title)
                put("artist", row.artist)
                put("mood", row.mood)
                put("updated", row.updated)
            }
            db.insert("track_tags", SQLiteDatabase.CONFLICT_IGNORE, cv)
        }
    }

    override fun insertLyricsIgnore(rows: List<LyricsEntity>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                put("video_id", row.videoId)
                put("track_title", row.trackTitle)
                put("artist", row.artist)
                put("lyrics_raw", row.lyricsRaw)
                put("source", row.source)
                put("cached_timestamp", row.cachedTimestamp)
            }
            db.insert("lyrics", SQLiteDatabase.CONFLICT_IGNORE, cv)
        }
    }

    override fun insertLyricsOffsetsIgnore(rows: List<LyricsSyncOffsetEntity>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                put("video_id", row.videoId)
                put("offset_ms", row.offsetMs)
                put("updated_at", row.updatedAt)
            }
            db.insert("lyrics_sync_offset", SQLiteDatabase.CONFLICT_IGNORE, cv)
        }
    }

    override fun insertRecognitionsIgnore(rows: List<RecognitionHistoryEntity>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                if (row.id > 0L) put("id", row.id)
                put("title", row.title)
                put("artist", row.artist)
                put("album", row.album)
                put("cover_url", row.coverUrl)
                put("shazam_url", row.shazamUrl)
                put("created_at", row.createdAt)
            }
            db.insert("recognition_history", SQLiteDatabase.CONFLICT_IGNORE, cv)
        }
    }

    override fun insertDownloadsIgnore(rows: List<DownloadedTrackEntity>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                put("video_id", row.videoId)
                put("title", row.title)
                put("artist", row.artist)
                put("artwork_url", row.artworkUrl)
                put("duration_ms", row.durationMs)
                put("file_path", row.filePath)
                put("media_type", row.mediaType)
                put("is_video", row.isVideo)
                put("file_size", row.fileSize)
                put("downloaded_at", row.downloadedAt)
            }
            db.insert("downloaded_tracks", SQLiteDatabase.CONFLICT_IGNORE, cv)
        }
    }

    override fun insertWatchHistoryIgnore(rows: List<WatchHistoryEntity>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                put("video_id", row.videoId)
                put("title", row.title)
                put("artist", row.artist)
                put("artwork_url", row.artworkUrl)
                put("is_video", row.isVideo)
                put("play_count", row.playCount)
                put("last_played", row.lastPlayed)
                put("watch_duration", row.watchDuration)
            }
            db.insert("watch_history", SQLiteDatabase.CONFLICT_IGNORE, cv)
        }
    }

    override fun insertPlayEventsIgnore(rows: List<PlayEventEntity>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                if (row.id > 0L) put("id", row.id)
                put("video_id", row.videoId)
                put("title", row.title)
                put("artist", row.artist)
                put("artwork_url", row.artworkUrl)
                put("timestamp", row.timestamp)
                put("play_time_ms", row.playTimeMs)
                put("session_id", row.sessionId)
                put("album", row.album)
            }
            db.insert("play_events", SQLiteDatabase.CONFLICT_IGNORE, cv)
        }
    }

    override fun insertMonthlyRollupsIgnore(rows: List<MonthlyRollupEntity>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                put("month_start_ms", row.monthStartMs)
                put("total_time_ms", row.totalTimeMs)
                put("total_plays", row.totalPlays)
                put("unique_songs", row.uniqueSongs)
                put("unique_artists", row.uniqueArtists)
                put("top_songs_json", row.topSongsJson)
                put("top_artists_json", row.topArtistsJson)
                put("updated_at_ms", row.updatedAtMs)
            }
            db.insert("monthly_rollups", SQLiteDatabase.CONFLICT_IGNORE, cv)
        }
    }

    override fun insertPendingScrobblesIgnore(rows: List<PendingScrobbleEntity>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                if (row.id > 0L) put("id", row.id)
                put("service", row.service)
                put("title", row.title)
                put("artist", row.artist)
                put("album", row.album)
                put("duration_seconds", row.durationSeconds)
                put("timestamp_seconds", row.timestampSeconds)
                put("retry_count", row.retryCount)
                put("created_at_ms", row.createdAtMs)
            }
            db.insert("pending_scrobbles", SQLiteDatabase.CONFLICT_IGNORE, cv)
        }
    }
}
