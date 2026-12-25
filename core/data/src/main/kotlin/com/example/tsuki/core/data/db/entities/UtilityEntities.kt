package com.example.tsuki.core.data.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey
    @ColumnInfo(name = "video_id")
    val videoId: String,
    @ColumnInfo(name = "track_title")
    val trackTitle: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "lyrics_raw")
    val lyricsRaw: String,
    @ColumnInfo(name = "source", defaultValue = "'REMOTE'")
    val source: String = "REMOTE",
    @ColumnInfo(name = "cached_timestamp")
    val cachedTimestamp: Long
)

@Entity(tableName = "lyrics_sync_offset")
data class LyricsSyncOffsetEntity(
    @PrimaryKey
    @ColumnInfo(name = "video_id")
    val videoId: String,
    @ColumnInfo(name = "offset_ms")
    val offsetMs: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)

@Entity(tableName = "recognition_history")
data class RecognitionHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "album")
    val album: String? = null,
    @ColumnInfo(name = "cover_url")
    val coverUrl: String? = null,
    @ColumnInfo(name = "shazam_url")
    val shazamUrl: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)

@Entity(tableName = "downloaded_tracks")
data class DownloadedTrackEntity(
    @PrimaryKey
    @ColumnInfo(name = "video_id")
    val videoId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "artwork_url")
    val artworkUrl: String?,
    @ColumnInfo(name = "duration_ms", defaultValue = "0")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "file_path")
    val filePath: String,
    @ColumnInfo(name = "media_type")
    val mediaType: String,
    @ColumnInfo(name = "is_video", defaultValue = "0")
    val isVideo: Int = 0,
    @ColumnInfo(name = "file_size", defaultValue = "0")
    val fileSize: Long = 0L,
    @ColumnInfo(name = "downloaded_at")
    val downloadedAt: Long
)

@Entity(tableName = "pending_scrobbles")
data class PendingScrobbleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "service")
    val service: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "album")
    val album: String? = null,
    @ColumnInfo(name = "duration_seconds")
    val durationSeconds: Long,
    @ColumnInfo(name = "timestamp_seconds")
    val timestampSeconds: Long,
    @ColumnInfo(name = "retry_count", defaultValue = "0")
    val retryCount: Int = 0,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long
)
