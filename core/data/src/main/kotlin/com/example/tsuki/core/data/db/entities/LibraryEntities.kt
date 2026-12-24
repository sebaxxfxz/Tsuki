package com.example.tsuki.core.data.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "favorites")
data class FavoriteEntity(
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
    @ColumnInfo(name = "added_timestamp")
    val addedTimestamp: Long
)

@Entity(tableName = "local_playlists")
data class LocalPlaylistEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)

@Entity(
    tableName = "local_playlist_songs",
    primaryKeys = ["playlist_id", "position"],
    indices = [Index(value = ["playlist_id"], name = "idx_local_playlist_songs_playlist_id")]
)
data class LocalPlaylistSongEntity(
    @ColumnInfo(name = "playlist_id")
    val playlistId: Long,
    @ColumnInfo(name = "position")
    val position: Int,
    @ColumnInfo(name = "track_json")
    val trackJson: String
)

@Entity(tableName = "track_tags")
data class TrackTagEntity(
    @PrimaryKey
    @ColumnInfo(name = "video_id")
    val videoId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "mood")
    val mood: String,
    @ColumnInfo(name = "updated")
    val updated: Long
)
