package com.example.tsuki.core.`data`.db

import androidx.room.InvalidationTracker
import androidx.room.RoomOpenDelegate
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.room.util.TableInfo
import androidx.room.util.TableInfo.Companion.read
import androidx.room.util.dropFtsSyncTriggers
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.example.tsuki.core.`data`.db.dao.DownloadDao
import com.example.tsuki.core.`data`.db.dao.DownloadDao_Impl
import com.example.tsuki.core.`data`.db.dao.FavoriteDao
import com.example.tsuki.core.`data`.db.dao.FavoriteDao_Impl
import com.example.tsuki.core.`data`.db.dao.LocalPlaylistDao
import com.example.tsuki.core.`data`.db.dao.LocalPlaylistDao_Impl
import com.example.tsuki.core.`data`.db.dao.LyricsDao
import com.example.tsuki.core.`data`.db.dao.LyricsDao_Impl
import com.example.tsuki.core.`data`.db.dao.RecognitionHistoryDao
import com.example.tsuki.core.`data`.db.dao.RecognitionHistoryDao_Impl
import com.example.tsuki.core.`data`.db.dao.ScrobbleDao
import com.example.tsuki.core.`data`.db.dao.ScrobbleDao_Impl
import com.example.tsuki.core.`data`.db.dao.TrackTagDao
import com.example.tsuki.core.`data`.db.dao.TrackTagDao_Impl
import com.example.tsuki.core.`data`.db.dao.WatchHistoryDao
import com.example.tsuki.core.`data`.db.dao.WatchHistoryDao_Impl
import javax.`annotation`.processing.Generated
import kotlin.Lazy
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.Map
import kotlin.collections.MutableList
import kotlin.collections.MutableMap
import kotlin.collections.MutableSet
import kotlin.collections.Set
import kotlin.collections.mutableListOf
import kotlin.collections.mutableMapOf
import kotlin.collections.mutableSetOf
import kotlin.reflect.KClass

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class TsukiDatabase_Impl : TsukiDatabase() {
  private val _favoriteDao: Lazy<FavoriteDao> = lazy {
    FavoriteDao_Impl(this)
  }

  private val _localPlaylistDao: Lazy<LocalPlaylistDao> = lazy {
    LocalPlaylistDao_Impl(this)
  }

  private val _trackTagDao: Lazy<TrackTagDao> = lazy {
    TrackTagDao_Impl(this)
  }

  private val _lyricsDao: Lazy<LyricsDao> = lazy {
    LyricsDao_Impl(this)
  }

  private val _recognitionHistoryDao: Lazy<RecognitionHistoryDao> = lazy {
    RecognitionHistoryDao_Impl(this)
  }

  private val _downloadDao: Lazy<DownloadDao> = lazy {
    DownloadDao_Impl(this)
  }

  private val _watchHistoryDao: Lazy<WatchHistoryDao> = lazy {
    WatchHistoryDao_Impl(this)
  }

  private val _scrobbleDao: Lazy<ScrobbleDao> = lazy {
    ScrobbleDao_Impl(this)
  }

  protected override fun createOpenDelegate(): RoomOpenDelegate {
    val _openDelegate: RoomOpenDelegate = object : RoomOpenDelegate(1, "92631b03e6823a6fe69a922103bb4472", "aa1182aa9450480aa4b0a24b132da4f0") {
      public override fun createAllTables(connection: SQLiteConnection) {
        connection.execSQL("CREATE TABLE IF NOT EXISTS `favorites` (`video_id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `artwork_url` TEXT, `is_video` INTEGER NOT NULL DEFAULT 0, `added_timestamp` INTEGER NOT NULL, PRIMARY KEY(`video_id`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `local_playlists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `created_at` INTEGER NOT NULL)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `local_playlist_songs` (`playlist_id` INTEGER NOT NULL, `position` INTEGER NOT NULL, `track_json` TEXT NOT NULL, PRIMARY KEY(`playlist_id`, `position`))")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_local_playlist_songs_playlist_id` ON `local_playlist_songs` (`playlist_id`)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `track_tags` (`video_id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `mood` TEXT NOT NULL, `updated` INTEGER NOT NULL, PRIMARY KEY(`video_id`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `lyrics` (`video_id` TEXT NOT NULL, `track_title` TEXT NOT NULL, `artist` TEXT NOT NULL, `lyrics_raw` TEXT NOT NULL, `source` TEXT NOT NULL DEFAULT 'REMOTE', `cached_timestamp` INTEGER NOT NULL, PRIMARY KEY(`video_id`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `lyrics_sync_offset` (`video_id` TEXT NOT NULL, `offset_ms` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`video_id`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `recognition_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `album` TEXT, `cover_url` TEXT, `shazam_url` TEXT, `created_at` INTEGER NOT NULL)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `downloaded_tracks` (`video_id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `artwork_url` TEXT, `duration_ms` INTEGER NOT NULL DEFAULT 0, `file_path` TEXT NOT NULL, `media_type` TEXT NOT NULL, `is_video` INTEGER NOT NULL DEFAULT 0, `file_size` INTEGER NOT NULL DEFAULT 0, `downloaded_at` INTEGER NOT NULL, PRIMARY KEY(`video_id`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `watch_history` (`video_id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `artwork_url` TEXT, `is_video` INTEGER NOT NULL DEFAULT 0, `play_count` INTEGER NOT NULL DEFAULT 1, `last_played` INTEGER NOT NULL, `watch_duration` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`video_id`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `play_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `video_id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `artwork_url` TEXT, `timestamp` INTEGER NOT NULL, `play_time_ms` INTEGER NOT NULL DEFAULT 0, `session_id` TEXT, `album` TEXT NOT NULL DEFAULT '')")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_play_events_timestamp` ON `play_events` (`timestamp`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_play_events_video_id` ON `play_events` (`video_id`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_play_events_session_id` ON `play_events` (`session_id`)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `monthly_rollups` (`month_start_ms` INTEGER NOT NULL, `total_time_ms` INTEGER NOT NULL DEFAULT 0, `total_plays` INTEGER NOT NULL DEFAULT 0, `unique_songs` INTEGER NOT NULL DEFAULT 0, `unique_artists` INTEGER NOT NULL DEFAULT 0, `top_songs_json` TEXT NOT NULL DEFAULT '[]', `top_artists_json` TEXT NOT NULL DEFAULT '[]', `updated_at_ms` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`month_start_ms`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `pending_scrobbles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `service` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `album` TEXT, `duration_seconds` INTEGER NOT NULL, `timestamp_seconds` INTEGER NOT NULL, `retry_count` INTEGER NOT NULL DEFAULT 0, `created_at_ms` INTEGER NOT NULL)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        connection.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '92631b03e6823a6fe69a922103bb4472')")
      }

      public override fun dropAllTables(connection: SQLiteConnection) {
        connection.execSQL("DROP TABLE IF EXISTS `favorites`")
        connection.execSQL("DROP TABLE IF EXISTS `local_playlists`")
        connection.execSQL("DROP TABLE IF EXISTS `local_playlist_songs`")
        connection.execSQL("DROP TABLE IF EXISTS `track_tags`")
        connection.execSQL("DROP TABLE IF EXISTS `lyrics`")
        connection.execSQL("DROP TABLE IF EXISTS `lyrics_sync_offset`")
        connection.execSQL("DROP TABLE IF EXISTS `recognition_history`")
        connection.execSQL("DROP TABLE IF EXISTS `downloaded_tracks`")
        connection.execSQL("DROP TABLE IF EXISTS `watch_history`")
        connection.execSQL("DROP TABLE IF EXISTS `play_events`")
        connection.execSQL("DROP TABLE IF EXISTS `monthly_rollups`")
        connection.execSQL("DROP TABLE IF EXISTS `pending_scrobbles`")
      }

      public override fun onCreate(connection: SQLiteConnection) {
      }

      public override fun onOpen(connection: SQLiteConnection) {
        internalInitInvalidationTracker(connection)
      }

      public override fun onPreMigrate(connection: SQLiteConnection) {
        dropFtsSyncTriggers(connection)
      }

      public override fun onPostMigrate(connection: SQLiteConnection) {
      }

      public override fun onValidateSchema(connection: SQLiteConnection): RoomOpenDelegate.ValidationResult {
        val _columnsFavorites: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsFavorites.put("video_id", TableInfo.Column("video_id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFavorites.put("title", TableInfo.Column("title", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFavorites.put("artist", TableInfo.Column("artist", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFavorites.put("artwork_url", TableInfo.Column("artwork_url", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFavorites.put("is_video", TableInfo.Column("is_video", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        _columnsFavorites.put("added_timestamp", TableInfo.Column("added_timestamp", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysFavorites: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesFavorites: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoFavorites: TableInfo = TableInfo("favorites", _columnsFavorites, _foreignKeysFavorites, _indicesFavorites)
        val _existingFavorites: TableInfo = read(connection, "favorites")
        if (!_infoFavorites.equals(_existingFavorites)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |favorites(com.example.tsuki.core.data.db.entities.FavoriteEntity).
              | Expected:
              |""".trimMargin() + _infoFavorites + """
              |
              | Found:
              |""".trimMargin() + _existingFavorites)
        }
        val _columnsLocalPlaylists: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsLocalPlaylists.put("id", TableInfo.Column("id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalPlaylists.put("name", TableInfo.Column("name", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalPlaylists.put("created_at", TableInfo.Column("created_at", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysLocalPlaylists: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesLocalPlaylists: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoLocalPlaylists: TableInfo = TableInfo("local_playlists", _columnsLocalPlaylists, _foreignKeysLocalPlaylists, _indicesLocalPlaylists)
        val _existingLocalPlaylists: TableInfo = read(connection, "local_playlists")
        if (!_infoLocalPlaylists.equals(_existingLocalPlaylists)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |local_playlists(com.example.tsuki.core.data.db.entities.LocalPlaylistEntity).
              | Expected:
              |""".trimMargin() + _infoLocalPlaylists + """
              |
              | Found:
              |""".trimMargin() + _existingLocalPlaylists)
        }
        val _columnsLocalPlaylistSongs: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsLocalPlaylistSongs.put("playlist_id", TableInfo.Column("playlist_id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalPlaylistSongs.put("position", TableInfo.Column("position", "INTEGER", true, 2, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalPlaylistSongs.put("track_json", TableInfo.Column("track_json", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysLocalPlaylistSongs: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesLocalPlaylistSongs: MutableSet<TableInfo.Index> = mutableSetOf()
        _indicesLocalPlaylistSongs.add(TableInfo.Index("idx_local_playlist_songs_playlist_id", false, listOf("playlist_id"), listOf("ASC")))
        val _infoLocalPlaylistSongs: TableInfo = TableInfo("local_playlist_songs", _columnsLocalPlaylistSongs, _foreignKeysLocalPlaylistSongs, _indicesLocalPlaylistSongs)
        val _existingLocalPlaylistSongs: TableInfo = read(connection, "local_playlist_songs")
        if (!_infoLocalPlaylistSongs.equals(_existingLocalPlaylistSongs)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |local_playlist_songs(com.example.tsuki.core.data.db.entities.LocalPlaylistSongEntity).
              | Expected:
              |""".trimMargin() + _infoLocalPlaylistSongs + """
              |
              | Found:
              |""".trimMargin() + _existingLocalPlaylistSongs)
        }
        val _columnsTrackTags: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsTrackTags.put("video_id", TableInfo.Column("video_id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsTrackTags.put("title", TableInfo.Column("title", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsTrackTags.put("artist", TableInfo.Column("artist", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsTrackTags.put("mood", TableInfo.Column("mood", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsTrackTags.put("updated", TableInfo.Column("updated", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysTrackTags: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesTrackTags: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoTrackTags: TableInfo = TableInfo("track_tags", _columnsTrackTags, _foreignKeysTrackTags, _indicesTrackTags)
        val _existingTrackTags: TableInfo = read(connection, "track_tags")
        if (!_infoTrackTags.equals(_existingTrackTags)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |track_tags(com.example.tsuki.core.data.db.entities.TrackTagEntity).
              | Expected:
              |""".trimMargin() + _infoTrackTags + """
              |
              | Found:
              |""".trimMargin() + _existingTrackTags)
        }
        val _columnsLyrics: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsLyrics.put("video_id", TableInfo.Column("video_id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLyrics.put("track_title", TableInfo.Column("track_title", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLyrics.put("artist", TableInfo.Column("artist", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLyrics.put("lyrics_raw", TableInfo.Column("lyrics_raw", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLyrics.put("source", TableInfo.Column("source", "TEXT", true, 0, "'REMOTE'", TableInfo.CREATED_FROM_ENTITY))
        _columnsLyrics.put("cached_timestamp", TableInfo.Column("cached_timestamp", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysLyrics: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesLyrics: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoLyrics: TableInfo = TableInfo("lyrics", _columnsLyrics, _foreignKeysLyrics, _indicesLyrics)
        val _existingLyrics: TableInfo = read(connection, "lyrics")
        if (!_infoLyrics.equals(_existingLyrics)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |lyrics(com.example.tsuki.core.data.db.entities.LyricsEntity).
              | Expected:
              |""".trimMargin() + _infoLyrics + """
              |
              | Found:
              |""".trimMargin() + _existingLyrics)
        }
        val _columnsLyricsSyncOffset: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsLyricsSyncOffset.put("video_id", TableInfo.Column("video_id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLyricsSyncOffset.put("offset_ms", TableInfo.Column("offset_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLyricsSyncOffset.put("updated_at", TableInfo.Column("updated_at", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysLyricsSyncOffset: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesLyricsSyncOffset: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoLyricsSyncOffset: TableInfo = TableInfo("lyrics_sync_offset", _columnsLyricsSyncOffset, _foreignKeysLyricsSyncOffset, _indicesLyricsSyncOffset)
        val _existingLyricsSyncOffset: TableInfo = read(connection, "lyrics_sync_offset")
        if (!_infoLyricsSyncOffset.equals(_existingLyricsSyncOffset)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |lyrics_sync_offset(com.example.tsuki.core.data.db.entities.LyricsSyncOffsetEntity).
              | Expected:
              |""".trimMargin() + _infoLyricsSyncOffset + """
              |
              | Found:
              |""".trimMargin() + _existingLyricsSyncOffset)
        }
        val _columnsRecognitionHistory: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsRecognitionHistory.put("id", TableInfo.Column("id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsRecognitionHistory.put("title", TableInfo.Column("title", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsRecognitionHistory.put("artist", TableInfo.Column("artist", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsRecognitionHistory.put("album", TableInfo.Column("album", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsRecognitionHistory.put("cover_url", TableInfo.Column("cover_url", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsRecognitionHistory.put("shazam_url", TableInfo.Column("shazam_url", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsRecognitionHistory.put("created_at", TableInfo.Column("created_at", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysRecognitionHistory: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesRecognitionHistory: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoRecognitionHistory: TableInfo = TableInfo("recognition_history", _columnsRecognitionHistory, _foreignKeysRecognitionHistory, _indicesRecognitionHistory)
        val _existingRecognitionHistory: TableInfo = read(connection, "recognition_history")
        if (!_infoRecognitionHistory.equals(_existingRecognitionHistory)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |recognition_history(com.example.tsuki.core.data.db.entities.RecognitionHistoryEntity).
              | Expected:
              |""".trimMargin() + _infoRecognitionHistory + """
              |
              | Found:
              |""".trimMargin() + _existingRecognitionHistory)
        }
        val _columnsDownloadedTracks: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsDownloadedTracks.put("video_id", TableInfo.Column("video_id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDownloadedTracks.put("title", TableInfo.Column("title", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDownloadedTracks.put("artist", TableInfo.Column("artist", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDownloadedTracks.put("artwork_url", TableInfo.Column("artwork_url", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDownloadedTracks.put("duration_ms", TableInfo.Column("duration_ms", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        _columnsDownloadedTracks.put("file_path", TableInfo.Column("file_path", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDownloadedTracks.put("media_type", TableInfo.Column("media_type", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDownloadedTracks.put("is_video", TableInfo.Column("is_video", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        _columnsDownloadedTracks.put("file_size", TableInfo.Column("file_size", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        _columnsDownloadedTracks.put("downloaded_at", TableInfo.Column("downloaded_at", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysDownloadedTracks: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesDownloadedTracks: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoDownloadedTracks: TableInfo = TableInfo("downloaded_tracks", _columnsDownloadedTracks, _foreignKeysDownloadedTracks, _indicesDownloadedTracks)
        val _existingDownloadedTracks: TableInfo = read(connection, "downloaded_tracks")
        if (!_infoDownloadedTracks.equals(_existingDownloadedTracks)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |downloaded_tracks(com.example.tsuki.core.data.db.entities.DownloadedTrackEntity).
              | Expected:
              |""".trimMargin() + _infoDownloadedTracks + """
              |
              | Found:
              |""".trimMargin() + _existingDownloadedTracks)
        }
        val _columnsWatchHistory: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsWatchHistory.put("video_id", TableInfo.Column("video_id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWatchHistory.put("title", TableInfo.Column("title", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWatchHistory.put("artist", TableInfo.Column("artist", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWatchHistory.put("artwork_url", TableInfo.Column("artwork_url", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWatchHistory.put("is_video", TableInfo.Column("is_video", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        _columnsWatchHistory.put("play_count", TableInfo.Column("play_count", "INTEGER", true, 0, "1", TableInfo.CREATED_FROM_ENTITY))
        _columnsWatchHistory.put("last_played", TableInfo.Column("last_played", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWatchHistory.put("watch_duration", TableInfo.Column("watch_duration", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysWatchHistory: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesWatchHistory: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoWatchHistory: TableInfo = TableInfo("watch_history", _columnsWatchHistory, _foreignKeysWatchHistory, _indicesWatchHistory)
        val _existingWatchHistory: TableInfo = read(connection, "watch_history")
        if (!_infoWatchHistory.equals(_existingWatchHistory)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |watch_history(com.example.tsuki.core.data.db.entities.WatchHistoryEntity).
              | Expected:
              |""".trimMargin() + _infoWatchHistory + """
              |
              | Found:
              |""".trimMargin() + _existingWatchHistory)
        }
        val _columnsPlayEvents: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsPlayEvents.put("id", TableInfo.Column("id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlayEvents.put("video_id", TableInfo.Column("video_id", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlayEvents.put("title", TableInfo.Column("title", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlayEvents.put("artist", TableInfo.Column("artist", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlayEvents.put("artwork_url", TableInfo.Column("artwork_url", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlayEvents.put("timestamp", TableInfo.Column("timestamp", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlayEvents.put("play_time_ms", TableInfo.Column("play_time_ms", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        _columnsPlayEvents.put("session_id", TableInfo.Column("session_id", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlayEvents.put("album", TableInfo.Column("album", "TEXT", true, 0, "''", TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysPlayEvents: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesPlayEvents: MutableSet<TableInfo.Index> = mutableSetOf()
        _indicesPlayEvents.add(TableInfo.Index("idx_play_events_timestamp", false, listOf("timestamp"), listOf("ASC")))
        _indicesPlayEvents.add(TableInfo.Index("idx_play_events_video_id", false, listOf("video_id"), listOf("ASC")))
        _indicesPlayEvents.add(TableInfo.Index("idx_play_events_session_id", false, listOf("session_id"), listOf("ASC")))
        val _infoPlayEvents: TableInfo = TableInfo("play_events", _columnsPlayEvents, _foreignKeysPlayEvents, _indicesPlayEvents)
        val _existingPlayEvents: TableInfo = read(connection, "play_events")
        if (!_infoPlayEvents.equals(_existingPlayEvents)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |play_events(com.example.tsuki.core.data.db.entities.PlayEventEntity).
              | Expected:
              |""".trimMargin() + _infoPlayEvents + """
              |
              | Found:
              |""".trimMargin() + _existingPlayEvents)
        }
        val _columnsMonthlyRollups: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsMonthlyRollups.put("month_start_ms", TableInfo.Column("month_start_ms", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsMonthlyRollups.put("total_time_ms", TableInfo.Column("total_time_ms", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        _columnsMonthlyRollups.put("total_plays", TableInfo.Column("total_plays", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        _columnsMonthlyRollups.put("unique_songs", TableInfo.Column("unique_songs", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        _columnsMonthlyRollups.put("unique_artists", TableInfo.Column("unique_artists", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        _columnsMonthlyRollups.put("top_songs_json", TableInfo.Column("top_songs_json", "TEXT", true, 0, "'[]'", TableInfo.CREATED_FROM_ENTITY))
        _columnsMonthlyRollups.put("top_artists_json", TableInfo.Column("top_artists_json", "TEXT", true, 0, "'[]'", TableInfo.CREATED_FROM_ENTITY))
        _columnsMonthlyRollups.put("updated_at_ms", TableInfo.Column("updated_at_ms", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysMonthlyRollups: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesMonthlyRollups: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoMonthlyRollups: TableInfo = TableInfo("monthly_rollups", _columnsMonthlyRollups, _foreignKeysMonthlyRollups, _indicesMonthlyRollups)
        val _existingMonthlyRollups: TableInfo = read(connection, "monthly_rollups")
        if (!_infoMonthlyRollups.equals(_existingMonthlyRollups)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |monthly_rollups(com.example.tsuki.core.data.db.entities.MonthlyRollupEntity).
              | Expected:
              |""".trimMargin() + _infoMonthlyRollups + """
              |
              | Found:
              |""".trimMargin() + _existingMonthlyRollups)
        }
        val _columnsPendingScrobbles: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsPendingScrobbles.put("id", TableInfo.Column("id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPendingScrobbles.put("service", TableInfo.Column("service", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPendingScrobbles.put("title", TableInfo.Column("title", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPendingScrobbles.put("artist", TableInfo.Column("artist", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPendingScrobbles.put("album", TableInfo.Column("album", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPendingScrobbles.put("duration_seconds", TableInfo.Column("duration_seconds", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPendingScrobbles.put("timestamp_seconds", TableInfo.Column("timestamp_seconds", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPendingScrobbles.put("retry_count", TableInfo.Column("retry_count", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        _columnsPendingScrobbles.put("created_at_ms", TableInfo.Column("created_at_ms", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysPendingScrobbles: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesPendingScrobbles: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoPendingScrobbles: TableInfo = TableInfo("pending_scrobbles", _columnsPendingScrobbles, _foreignKeysPendingScrobbles, _indicesPendingScrobbles)
        val _existingPendingScrobbles: TableInfo = read(connection, "pending_scrobbles")
        if (!_infoPendingScrobbles.equals(_existingPendingScrobbles)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |pending_scrobbles(com.example.tsuki.core.data.db.entities.PendingScrobbleEntity).
              | Expected:
              |""".trimMargin() + _infoPendingScrobbles + """
              |
              | Found:
              |""".trimMargin() + _existingPendingScrobbles)
        }
        return RoomOpenDelegate.ValidationResult(true, null)
      }
    }
    return _openDelegate
  }

  protected override fun createInvalidationTracker(): InvalidationTracker {
    val _shadowTablesMap: MutableMap<String, String> = mutableMapOf()
    val _viewTables: MutableMap<String, Set<String>> = mutableMapOf()
    return InvalidationTracker(this, _shadowTablesMap, _viewTables, "favorites", "local_playlists", "local_playlist_songs", "track_tags", "lyrics", "lyrics_sync_offset", "recognition_history", "downloaded_tracks", "watch_history", "play_events", "monthly_rollups", "pending_scrobbles")
  }

  public override fun clearAllTables() {
    super.performClear(false, "favorites", "local_playlists", "local_playlist_songs", "track_tags", "lyrics", "lyrics_sync_offset", "recognition_history", "downloaded_tracks", "watch_history", "play_events", "monthly_rollups", "pending_scrobbles")
  }

  protected override fun getRequiredTypeConverterClasses(): Map<KClass<*>, List<KClass<*>>> {
    val _typeConvertersMap: MutableMap<KClass<*>, List<KClass<*>>> = mutableMapOf()
    _typeConvertersMap.put(FavoriteDao::class, FavoriteDao_Impl.getRequiredConverters())
    _typeConvertersMap.put(LocalPlaylistDao::class, LocalPlaylistDao_Impl.getRequiredConverters())
    _typeConvertersMap.put(TrackTagDao::class, TrackTagDao_Impl.getRequiredConverters())
    _typeConvertersMap.put(LyricsDao::class, LyricsDao_Impl.getRequiredConverters())
    _typeConvertersMap.put(RecognitionHistoryDao::class, RecognitionHistoryDao_Impl.getRequiredConverters())
    _typeConvertersMap.put(DownloadDao::class, DownloadDao_Impl.getRequiredConverters())
    _typeConvertersMap.put(WatchHistoryDao::class, WatchHistoryDao_Impl.getRequiredConverters())
    _typeConvertersMap.put(ScrobbleDao::class, ScrobbleDao_Impl.getRequiredConverters())
    return _typeConvertersMap
  }

  public override fun getRequiredAutoMigrationSpecClasses(): Set<KClass<out AutoMigrationSpec>> {
    val _autoMigrationSpecsSet: MutableSet<KClass<out AutoMigrationSpec>> = mutableSetOf()
    return _autoMigrationSpecsSet
  }

  public override fun createAutoMigrations(autoMigrationSpecs: Map<KClass<out AutoMigrationSpec>, AutoMigrationSpec>): List<Migration> {
    val _autoMigrations: MutableList<Migration> = mutableListOf()
    return _autoMigrations
  }

  public override fun favoriteDao(): FavoriteDao = _favoriteDao.value

  public override fun localPlaylistDao(): LocalPlaylistDao = _localPlaylistDao.value

  public override fun trackTagDao(): TrackTagDao = _trackTagDao.value

  public override fun lyricsDao(): LyricsDao = _lyricsDao.value

  public override fun recognitionHistoryDao(): RecognitionHistoryDao = _recognitionHistoryDao.value

  public override fun downloadDao(): DownloadDao = _downloadDao.value

  public override fun watchHistoryDao(): WatchHistoryDao = _watchHistoryDao.value

  public override fun scrobbleDao(): ScrobbleDao = _scrobbleDao.value
}
