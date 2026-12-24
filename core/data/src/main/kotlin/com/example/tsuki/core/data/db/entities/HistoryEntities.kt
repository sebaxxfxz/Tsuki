package com.example.tsuki.core.data.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "video_id")
    val videoId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "artwork_url")
    val artworkUrl: String?,
    @ColumnInfo(name = "is_video", defaultValue = "0")
    val isVideo: Int = 0,
    @ColumnInfo(name = "play_count", defaultValue = "1")
    val playCount: Int = 1,
    @ColumnInfo(name = "last_played")
    val lastPlayed: Long,
    @ColumnInfo(name = "watch_duration", defaultValue = "0")
    val watchDuration: Long = 0L
)

@Entity(
    tableName = "play_events",
    indices = [
        Index(value = ["timestamp"], name = "idx_play_events_timestamp"),
        Index(value = ["video_id"], name = "idx_play_events_video_id"),
        Index(value = ["session_id"], name = "idx_play_events_session_id")
    ]
)
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "video_id")
    val videoId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "artwork_url")
    val artworkUrl: String?,
    @ColumnInfo(name = "timestamp")
    val timestamp: Long,
    @ColumnInfo(name = "play_time_ms", defaultValue = "0")
    val playTimeMs: Long = 0L,
    @ColumnInfo(name = "session_id")
    val sessionId: String? = null,
    @ColumnInfo(name = "album", defaultValue = "''")
    val album: String = ""
)

@Entity(tableName = "monthly_rollups")
data class MonthlyRollupEntity(
    @PrimaryKey
    @ColumnInfo(name = "month_start_ms")
    val monthStartMs: Long,
    @ColumnInfo(name = "total_time_ms", defaultValue = "0")
    val totalTimeMs: Long = 0L,
    @ColumnInfo(name = "total_plays", defaultValue = "0")
    val totalPlays: Int = 0,
    @ColumnInfo(name = "unique_songs", defaultValue = "0")
    val uniqueSongs: Int = 0,
    @ColumnInfo(name = "unique_artists", defaultValue = "0")
    val uniqueArtists: Int = 0,
    @ColumnInfo(name = "top_songs_json", defaultValue = "'[]'")
    val topSongsJson: String = "[]",
    @ColumnInfo(name = "top_artists_json", defaultValue = "'[]'")
    val topArtistsJson: String = "[]",
    @ColumnInfo(name = "updated_at_ms", defaultValue = "0")
    val updatedAtMs: Long = 0L
)
