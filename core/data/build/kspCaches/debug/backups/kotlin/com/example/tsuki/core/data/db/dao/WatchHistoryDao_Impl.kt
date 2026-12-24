package com.example.tsuki.core.`data`.db.dao

import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.coroutines.createFlow
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.getTotalChangedRows
import androidx.room.util.performInTransactionSuspending
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import com.example.tsuki.core.`data`.db.entities.MonthlyRollupEntity
import com.example.tsuki.core.`data`.db.entities.PlayEventEntity
import com.example.tsuki.core.`data`.db.entities.WatchHistoryEntity
import javax.`annotation`.processing.Generated
import kotlin.Boolean
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.Unit
import kotlin.collections.List
import kotlin.collections.MutableList
import kotlin.collections.mutableListOf
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.Flow

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class WatchHistoryDao_Impl(
  __db: RoomDatabase,
) : WatchHistoryDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfWatchHistoryEntity: EntityInsertAdapter<WatchHistoryEntity>

  private val __insertAdapterOfPlayEventEntity: EntityInsertAdapter<PlayEventEntity>

  private val __insertAdapterOfMonthlyRollupEntity: EntityInsertAdapter<MonthlyRollupEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfWatchHistoryEntity = object : EntityInsertAdapter<WatchHistoryEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `watch_history` (`video_id`,`title`,`artist`,`artwork_url`,`is_video`,`play_count`,`last_played`,`watch_duration`) VALUES (?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: WatchHistoryEntity) {
        statement.bindText(1, entity.videoId)
        statement.bindText(2, entity.title)
        statement.bindText(3, entity.artist)
        val _tmpArtworkUrl: String? = entity.artworkUrl
        if (_tmpArtworkUrl == null) {
          statement.bindNull(4)
        } else {
          statement.bindText(4, _tmpArtworkUrl)
        }
        statement.bindLong(5, entity.isVideo.toLong())
        statement.bindLong(6, entity.playCount.toLong())
        statement.bindLong(7, entity.lastPlayed)
        statement.bindLong(8, entity.watchDuration)
      }
    }
    this.__insertAdapterOfPlayEventEntity = object : EntityInsertAdapter<PlayEventEntity>() {
      protected override fun createQuery(): String = "INSERT OR ABORT INTO `play_events` (`id`,`video_id`,`title`,`artist`,`artwork_url`,`timestamp`,`play_time_ms`,`session_id`,`album`) VALUES (nullif(?, 0),?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: PlayEventEntity) {
        statement.bindLong(1, entity.id)
        statement.bindText(2, entity.videoId)
        statement.bindText(3, entity.title)
        statement.bindText(4, entity.artist)
        val _tmpArtworkUrl: String? = entity.artworkUrl
        if (_tmpArtworkUrl == null) {
          statement.bindNull(5)
        } else {
          statement.bindText(5, _tmpArtworkUrl)
        }
        statement.bindLong(6, entity.timestamp)
        statement.bindLong(7, entity.playTimeMs)
        val _tmpSessionId: String? = entity.sessionId
        if (_tmpSessionId == null) {
          statement.bindNull(8)
        } else {
          statement.bindText(8, _tmpSessionId)
        }
        statement.bindText(9, entity.album)
      }
    }
    this.__insertAdapterOfMonthlyRollupEntity = object : EntityInsertAdapter<MonthlyRollupEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `monthly_rollups` (`month_start_ms`,`total_time_ms`,`total_plays`,`unique_songs`,`unique_artists`,`top_songs_json`,`top_artists_json`,`updated_at_ms`) VALUES (?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: MonthlyRollupEntity) {
        statement.bindLong(1, entity.monthStartMs)
        statement.bindLong(2, entity.totalTimeMs)
        statement.bindLong(3, entity.totalPlays.toLong())
        statement.bindLong(4, entity.uniqueSongs.toLong())
        statement.bindLong(5, entity.uniqueArtists.toLong())
        statement.bindText(6, entity.topSongsJson)
        statement.bindText(7, entity.topArtistsJson)
        statement.bindLong(8, entity.updatedAtMs)
      }
    }
  }

  public override suspend fun upsertHistory(entity: WatchHistoryEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfWatchHistoryEntity.insert(_connection, entity)
  }

  public override suspend fun insertPlayEvent(entity: PlayEventEntity): Long = performSuspending(__db, false, true) { _connection ->
    val _result: Long = __insertAdapterOfPlayEventEntity.insertAndReturnId(_connection, entity)
    _result
  }

  public override suspend fun upsertRollup(entity: MonthlyRollupEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfMonthlyRollupEntity.insert(_connection, entity)
  }

  public override suspend fun insertOrMergeHistory(entity: WatchHistoryEntity): Unit = performInTransactionSuspending(__db) {
    super@WatchHistoryDao_Impl.insertOrMergeHistory(entity)
  }

  public override suspend fun recordPlayback(
    videoId: String,
    title: String,
    artist: String,
    artworkUrl: String?,
    isVideo: Boolean,
    nowMs: Long,
    watchDurationMs: Long,
  ): Unit = performInTransactionSuspending(__db) {
    super@WatchHistoryDao_Impl.recordPlayback(videoId, title, artist, artworkUrl, isVideo, nowMs, watchDurationMs)
  }

  public override suspend fun clearHistoryAndStats(): Unit = performInTransactionSuspending(__db) {
    super@WatchHistoryDao_Impl.clearHistoryAndStats()
  }

  public override suspend fun clearStatsOnly(): Unit = performInTransactionSuspending(__db) {
    super@WatchHistoryDao_Impl.clearStatsOnly()
  }

  public override fun observeRecentHistory(limit: Int): Flow<List<WatchHistoryEntity>> {
    val _sql: String = "SELECT * FROM watch_history ORDER BY last_played DESC LIMIT ?"
    return createFlow(__db, false, arrayOf("watch_history")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, limit.toLong())
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfPlayCount: Int = getColumnIndexOrThrow(_stmt, "play_count")
        val _columnIndexOfLastPlayed: Int = getColumnIndexOrThrow(_stmt, "last_played")
        val _columnIndexOfWatchDuration: Int = getColumnIndexOrThrow(_stmt, "watch_duration")
        val _result: MutableList<WatchHistoryEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: WatchHistoryEntity
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpIsVideo: Int
          _tmpIsVideo = _stmt.getLong(_columnIndexOfIsVideo).toInt()
          val _tmpPlayCount: Int
          _tmpPlayCount = _stmt.getLong(_columnIndexOfPlayCount).toInt()
          val _tmpLastPlayed: Long
          _tmpLastPlayed = _stmt.getLong(_columnIndexOfLastPlayed)
          val _tmpWatchDuration: Long
          _tmpWatchDuration = _stmt.getLong(_columnIndexOfWatchDuration)
          _item = WatchHistoryEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpPlayCount,_tmpLastPlayed,_tmpWatchDuration)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getRecentHistory(limit: Int): List<WatchHistoryEntity> {
    val _sql: String = "SELECT * FROM watch_history ORDER BY last_played DESC LIMIT ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, limit.toLong())
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfPlayCount: Int = getColumnIndexOrThrow(_stmt, "play_count")
        val _columnIndexOfLastPlayed: Int = getColumnIndexOrThrow(_stmt, "last_played")
        val _columnIndexOfWatchDuration: Int = getColumnIndexOrThrow(_stmt, "watch_duration")
        val _result: MutableList<WatchHistoryEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: WatchHistoryEntity
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpIsVideo: Int
          _tmpIsVideo = _stmt.getLong(_columnIndexOfIsVideo).toInt()
          val _tmpPlayCount: Int
          _tmpPlayCount = _stmt.getLong(_columnIndexOfPlayCount).toInt()
          val _tmpLastPlayed: Long
          _tmpLastPlayed = _stmt.getLong(_columnIndexOfLastPlayed)
          val _tmpWatchDuration: Long
          _tmpWatchDuration = _stmt.getLong(_columnIndexOfWatchDuration)
          _item = WatchHistoryEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpPlayCount,_tmpLastPlayed,_tmpWatchDuration)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getHistoryPaged(limit: Int, offset: Int): List<WatchHistoryEntity> {
    val _sql: String = "SELECT * FROM watch_history ORDER BY last_played DESC LIMIT ? OFFSET ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, limit.toLong())
        _argIndex = 2
        _stmt.bindLong(_argIndex, offset.toLong())
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfPlayCount: Int = getColumnIndexOrThrow(_stmt, "play_count")
        val _columnIndexOfLastPlayed: Int = getColumnIndexOrThrow(_stmt, "last_played")
        val _columnIndexOfWatchDuration: Int = getColumnIndexOrThrow(_stmt, "watch_duration")
        val _result: MutableList<WatchHistoryEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: WatchHistoryEntity
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpIsVideo: Int
          _tmpIsVideo = _stmt.getLong(_columnIndexOfIsVideo).toInt()
          val _tmpPlayCount: Int
          _tmpPlayCount = _stmt.getLong(_columnIndexOfPlayCount).toInt()
          val _tmpLastPlayed: Long
          _tmpLastPlayed = _stmt.getLong(_columnIndexOfLastPlayed)
          val _tmpWatchDuration: Long
          _tmpWatchDuration = _stmt.getLong(_columnIndexOfWatchDuration)
          _item = WatchHistoryEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpPlayCount,_tmpLastPlayed,_tmpWatchDuration)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getRecentAudioHistory(limit: Int): List<WatchHistoryEntity> {
    val _sql: String = "SELECT * FROM watch_history WHERE is_video = 0 ORDER BY last_played DESC LIMIT ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, limit.toLong())
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfPlayCount: Int = getColumnIndexOrThrow(_stmt, "play_count")
        val _columnIndexOfLastPlayed: Int = getColumnIndexOrThrow(_stmt, "last_played")
        val _columnIndexOfWatchDuration: Int = getColumnIndexOrThrow(_stmt, "watch_duration")
        val _result: MutableList<WatchHistoryEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: WatchHistoryEntity
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpIsVideo: Int
          _tmpIsVideo = _stmt.getLong(_columnIndexOfIsVideo).toInt()
          val _tmpPlayCount: Int
          _tmpPlayCount = _stmt.getLong(_columnIndexOfPlayCount).toInt()
          val _tmpLastPlayed: Long
          _tmpLastPlayed = _stmt.getLong(_columnIndexOfLastPlayed)
          val _tmpWatchDuration: Long
          _tmpWatchDuration = _stmt.getLong(_columnIndexOfWatchDuration)
          _item = WatchHistoryEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpPlayCount,_tmpLastPlayed,_tmpWatchDuration)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getTopWatchDurationAudio(limit: Int): List<WatchHistoryEntity> {
    val _sql: String = "SELECT * FROM watch_history WHERE is_video = 0 AND watch_duration > 0 ORDER BY watch_duration DESC LIMIT ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, limit.toLong())
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfPlayCount: Int = getColumnIndexOrThrow(_stmt, "play_count")
        val _columnIndexOfLastPlayed: Int = getColumnIndexOrThrow(_stmt, "last_played")
        val _columnIndexOfWatchDuration: Int = getColumnIndexOrThrow(_stmt, "watch_duration")
        val _result: MutableList<WatchHistoryEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: WatchHistoryEntity
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpIsVideo: Int
          _tmpIsVideo = _stmt.getLong(_columnIndexOfIsVideo).toInt()
          val _tmpPlayCount: Int
          _tmpPlayCount = _stmt.getLong(_columnIndexOfPlayCount).toInt()
          val _tmpLastPlayed: Long
          _tmpLastPlayed = _stmt.getLong(_columnIndexOfLastPlayed)
          val _tmpWatchDuration: Long
          _tmpWatchDuration = _stmt.getLong(_columnIndexOfWatchDuration)
          _item = WatchHistoryEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpPlayCount,_tmpLastPlayed,_tmpWatchDuration)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getTopPlayedAudio(limit: Int): List<WatchHistoryEntity> {
    val _sql: String = "SELECT * FROM watch_history WHERE is_video = 0 AND (play_count >= 2 OR watch_duration >= 120000) ORDER BY play_count DESC, watch_duration DESC LIMIT ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, limit.toLong())
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfPlayCount: Int = getColumnIndexOrThrow(_stmt, "play_count")
        val _columnIndexOfLastPlayed: Int = getColumnIndexOrThrow(_stmt, "last_played")
        val _columnIndexOfWatchDuration: Int = getColumnIndexOrThrow(_stmt, "watch_duration")
        val _result: MutableList<WatchHistoryEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: WatchHistoryEntity
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpIsVideo: Int
          _tmpIsVideo = _stmt.getLong(_columnIndexOfIsVideo).toInt()
          val _tmpPlayCount: Int
          _tmpPlayCount = _stmt.getLong(_columnIndexOfPlayCount).toInt()
          val _tmpLastPlayed: Long
          _tmpLastPlayed = _stmt.getLong(_columnIndexOfLastPlayed)
          val _tmpWatchDuration: Long
          _tmpWatchDuration = _stmt.getLong(_columnIndexOfWatchDuration)
          _item = WatchHistoryEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpPlayCount,_tmpLastPlayed,_tmpWatchDuration)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getMostPlayedSince(cutoff: Long, limit: Int): List<WatchHistoryEntity> {
    val _sql: String = "SELECT * FROM watch_history WHERE last_played > ? ORDER BY play_count DESC, last_played DESC LIMIT ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, cutoff)
        _argIndex = 2
        _stmt.bindLong(_argIndex, limit.toLong())
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfPlayCount: Int = getColumnIndexOrThrow(_stmt, "play_count")
        val _columnIndexOfLastPlayed: Int = getColumnIndexOrThrow(_stmt, "last_played")
        val _columnIndexOfWatchDuration: Int = getColumnIndexOrThrow(_stmt, "watch_duration")
        val _result: MutableList<WatchHistoryEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: WatchHistoryEntity
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpIsVideo: Int
          _tmpIsVideo = _stmt.getLong(_columnIndexOfIsVideo).toInt()
          val _tmpPlayCount: Int
          _tmpPlayCount = _stmt.getLong(_columnIndexOfPlayCount).toInt()
          val _tmpLastPlayed: Long
          _tmpLastPlayed = _stmt.getLong(_columnIndexOfLastPlayed)
          val _tmpWatchDuration: Long
          _tmpWatchDuration = _stmt.getLong(_columnIndexOfWatchDuration)
          _item = WatchHistoryEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpPlayCount,_tmpLastPlayed,_tmpWatchDuration)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getForgottenFavorites(cutoff: Long, limit: Int): List<WatchHistoryEntity> {
    val _sql: String = "SELECT * FROM watch_history WHERE last_played < ? AND play_count >= 2 ORDER BY play_count DESC LIMIT ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, cutoff)
        _argIndex = 2
        _stmt.bindLong(_argIndex, limit.toLong())
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfPlayCount: Int = getColumnIndexOrThrow(_stmt, "play_count")
        val _columnIndexOfLastPlayed: Int = getColumnIndexOrThrow(_stmt, "last_played")
        val _columnIndexOfWatchDuration: Int = getColumnIndexOrThrow(_stmt, "watch_duration")
        val _result: MutableList<WatchHistoryEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: WatchHistoryEntity
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpIsVideo: Int
          _tmpIsVideo = _stmt.getLong(_columnIndexOfIsVideo).toInt()
          val _tmpPlayCount: Int
          _tmpPlayCount = _stmt.getLong(_columnIndexOfPlayCount).toInt()
          val _tmpLastPlayed: Long
          _tmpLastPlayed = _stmt.getLong(_columnIndexOfLastPlayed)
          val _tmpWatchDuration: Long
          _tmpWatchDuration = _stmt.getLong(_columnIndexOfWatchDuration)
          _item = WatchHistoryEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpPlayCount,_tmpLastPlayed,_tmpWatchDuration)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getHistoryById(videoId: String): WatchHistoryEntity? {
    val _sql: String = "SELECT * FROM watch_history WHERE video_id = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, videoId)
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfPlayCount: Int = getColumnIndexOrThrow(_stmt, "play_count")
        val _columnIndexOfLastPlayed: Int = getColumnIndexOrThrow(_stmt, "last_played")
        val _columnIndexOfWatchDuration: Int = getColumnIndexOrThrow(_stmt, "watch_duration")
        val _result: WatchHistoryEntity?
        if (_stmt.step()) {
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpIsVideo: Int
          _tmpIsVideo = _stmt.getLong(_columnIndexOfIsVideo).toInt()
          val _tmpPlayCount: Int
          _tmpPlayCount = _stmt.getLong(_columnIndexOfPlayCount).toInt()
          val _tmpLastPlayed: Long
          _tmpLastPlayed = _stmt.getLong(_columnIndexOfLastPlayed)
          val _tmpWatchDuration: Long
          _tmpWatchDuration = _stmt.getLong(_columnIndexOfWatchDuration)
          _result = WatchHistoryEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpPlayCount,_tmpLastPlayed,_tmpWatchDuration)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAllPlayEvents(limit: Int): List<PlayEventEntity> {
    val _sql: String = "SELECT * FROM play_events ORDER BY timestamp DESC LIMIT ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, limit.toLong())
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfTimestamp: Int = getColumnIndexOrThrow(_stmt, "timestamp")
        val _columnIndexOfPlayTimeMs: Int = getColumnIndexOrThrow(_stmt, "play_time_ms")
        val _columnIndexOfSessionId: Int = getColumnIndexOrThrow(_stmt, "session_id")
        val _columnIndexOfAlbum: Int = getColumnIndexOrThrow(_stmt, "album")
        val _result: MutableList<PlayEventEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: PlayEventEntity
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpTimestamp: Long
          _tmpTimestamp = _stmt.getLong(_columnIndexOfTimestamp)
          val _tmpPlayTimeMs: Long
          _tmpPlayTimeMs = _stmt.getLong(_columnIndexOfPlayTimeMs)
          val _tmpSessionId: String?
          if (_stmt.isNull(_columnIndexOfSessionId)) {
            _tmpSessionId = null
          } else {
            _tmpSessionId = _stmt.getText(_columnIndexOfSessionId)
          }
          val _tmpAlbum: String
          _tmpAlbum = _stmt.getText(_columnIndexOfAlbum)
          _item = PlayEventEntity(_tmpId,_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpTimestamp,_tmpPlayTimeMs,_tmpSessionId,_tmpAlbum)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun existsPlayEvent(
    videoId: String,
    timestamp: Long,
    playTimeMs: Long,
  ): Boolean {
    val _sql: String = "SELECT EXISTS(SELECT 1 FROM play_events WHERE video_id = ? AND timestamp = ? AND play_time_ms = ?)"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, videoId)
        _argIndex = 2
        _stmt.bindLong(_argIndex, timestamp)
        _argIndex = 3
        _stmt.bindLong(_argIndex, playTimeMs)
        val _result: Boolean
        if (_stmt.step()) {
          val _tmp: Int
          _tmp = _stmt.getLong(0).toInt()
          _result = _tmp != 0
        } else {
          _result = false
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getPlayEventsFrom(fromMs: Long): List<PlayEventEntity> {
    val _sql: String = "SELECT * FROM play_events WHERE timestamp >= ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, fromMs)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfTimestamp: Int = getColumnIndexOrThrow(_stmt, "timestamp")
        val _columnIndexOfPlayTimeMs: Int = getColumnIndexOrThrow(_stmt, "play_time_ms")
        val _columnIndexOfSessionId: Int = getColumnIndexOrThrow(_stmt, "session_id")
        val _columnIndexOfAlbum: Int = getColumnIndexOrThrow(_stmt, "album")
        val _result: MutableList<PlayEventEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: PlayEventEntity
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpTimestamp: Long
          _tmpTimestamp = _stmt.getLong(_columnIndexOfTimestamp)
          val _tmpPlayTimeMs: Long
          _tmpPlayTimeMs = _stmt.getLong(_columnIndexOfPlayTimeMs)
          val _tmpSessionId: String?
          if (_stmt.isNull(_columnIndexOfSessionId)) {
            _tmpSessionId = null
          } else {
            _tmpSessionId = _stmt.getText(_columnIndexOfSessionId)
          }
          val _tmpAlbum: String
          _tmpAlbum = _stmt.getText(_columnIndexOfAlbum)
          _item = PlayEventEntity(_tmpId,_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpTimestamp,_tmpPlayTimeMs,_tmpSessionId,_tmpAlbum)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getPlayEventsInRange(fromMs: Long, toMs: Long): List<PlayEventEntity> {
    val _sql: String = "SELECT * FROM play_events WHERE timestamp >= ? AND timestamp < ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, fromMs)
        _argIndex = 2
        _stmt.bindLong(_argIndex, toMs)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfTimestamp: Int = getColumnIndexOrThrow(_stmt, "timestamp")
        val _columnIndexOfPlayTimeMs: Int = getColumnIndexOrThrow(_stmt, "play_time_ms")
        val _columnIndexOfSessionId: Int = getColumnIndexOrThrow(_stmt, "session_id")
        val _columnIndexOfAlbum: Int = getColumnIndexOrThrow(_stmt, "album")
        val _result: MutableList<PlayEventEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: PlayEventEntity
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpTimestamp: Long
          _tmpTimestamp = _stmt.getLong(_columnIndexOfTimestamp)
          val _tmpPlayTimeMs: Long
          _tmpPlayTimeMs = _stmt.getLong(_columnIndexOfPlayTimeMs)
          val _tmpSessionId: String?
          if (_stmt.isNull(_columnIndexOfSessionId)) {
            _tmpSessionId = null
          } else {
            _tmpSessionId = _stmt.getText(_columnIndexOfSessionId)
          }
          val _tmpAlbum: String
          _tmpAlbum = _stmt.getText(_columnIndexOfAlbum)
          _item = PlayEventEntity(_tmpId,_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpTimestamp,_tmpPlayTimeMs,_tmpSessionId,_tmpAlbum)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getSustainedAudioFromEvents(
    windowStart: Long,
    minTotalMs: Long,
    limit: Int,
  ): List<AudioEventAggregateRow> {
    val _sql: String = """
        |
        |        SELECT pe.video_id, pe.title, pe.artist, pe.artwork_url, SUM(pe.play_time_ms) AS total_time
        |        FROM play_events pe
        |        LEFT JOIN watch_history h ON pe.video_id = h.video_id
        |        WHERE pe.timestamp >= ? AND (h.is_video IS NULL OR h.is_video = 0)
        |        GROUP BY pe.video_id
        |        HAVING total_time >= ?
        |        ORDER BY total_time DESC
        |        LIMIT ?
        |        
        """.trimMargin()
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, windowStart)
        _argIndex = 2
        _stmt.bindLong(_argIndex, minTotalMs)
        _argIndex = 3
        _stmt.bindLong(_argIndex, limit.toLong())
        val _columnIndexOfVideoId: Int = 0
        val _columnIndexOfTitle: Int = 1
        val _columnIndexOfArtist: Int = 2
        val _columnIndexOfArtworkUrl: Int = 3
        val _columnIndexOfTotalTimeMs: Int = 4
        val _result: MutableList<AudioEventAggregateRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: AudioEventAggregateRow
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpTotalTimeMs: Long
          _tmpTotalTimeMs = _stmt.getLong(_columnIndexOfTotalTimeMs)
          _item = AudioEventAggregateRow(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpTotalTimeMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getTopListeningTimeAudio(windowStart: Long, limit: Int): List<AudioEventAggregateRow> {
    val _sql: String = """
        |
        |        SELECT pe.video_id, pe.title, pe.artist, pe.artwork_url, SUM(pe.play_time_ms) AS total_time
        |        FROM play_events pe
        |        LEFT JOIN watch_history h ON pe.video_id = h.video_id
        |        WHERE pe.timestamp >= ? AND (h.is_video IS NULL OR h.is_video = 0)
        |        GROUP BY pe.video_id
        |        ORDER BY total_time DESC
        |        LIMIT ?
        |        
        """.trimMargin()
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, windowStart)
        _argIndex = 2
        _stmt.bindLong(_argIndex, limit.toLong())
        val _columnIndexOfVideoId: Int = 0
        val _columnIndexOfTitle: Int = 1
        val _columnIndexOfArtist: Int = 2
        val _columnIndexOfArtworkUrl: Int = 3
        val _columnIndexOfTotalTimeMs: Int = 4
        val _result: MutableList<AudioEventAggregateRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: AudioEventAggregateRow
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpArtworkUrl: String?
          if (_stmt.isNull(_columnIndexOfArtworkUrl)) {
            _tmpArtworkUrl = null
          } else {
            _tmpArtworkUrl = _stmt.getText(_columnIndexOfArtworkUrl)
          }
          val _tmpTotalTimeMs: Long
          _tmpTotalTimeMs = _stmt.getLong(_columnIndexOfTotalTimeMs)
          _item = AudioEventAggregateRow(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpTotalTimeMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getHourDistribution(fromMs: Long): List<TimeBucketRow> {
    val _sql: String = """
        |
        |        SELECT CAST(strftime('%H', datetime(timestamp / 1000, 'unixepoch', 'localtime')) AS INTEGER) AS bucket,
        |               SUM(play_time_ms) AS total_ms
        |        FROM play_events
        |        WHERE timestamp >= ?
        |        GROUP BY bucket
        |        
        """.trimMargin()
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, fromMs)
        val _columnIndexOfBucket: Int = 0
        val _columnIndexOfTotalMs: Int = 1
        val _result: MutableList<TimeBucketRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: TimeBucketRow
          val _tmpBucket: Int
          _tmpBucket = _stmt.getLong(_columnIndexOfBucket).toInt()
          val _tmpTotalMs: Long
          _tmpTotalMs = _stmt.getLong(_columnIndexOfTotalMs)
          _item = TimeBucketRow(_tmpBucket,_tmpTotalMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getWeekdayDistribution(fromMs: Long): List<TimeBucketRow> {
    val _sql: String = """
        |
        |        SELECT CAST(strftime('%w', datetime(timestamp / 1000, 'unixepoch', 'localtime')) AS INTEGER) AS bucket,
        |               SUM(play_time_ms) AS total_ms
        |        FROM play_events
        |        WHERE timestamp >= ?
        |        GROUP BY bucket
        |        
        """.trimMargin()
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, fromMs)
        val _columnIndexOfBucket: Int = 0
        val _columnIndexOfTotalMs: Int = 1
        val _result: MutableList<TimeBucketRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: TimeBucketRow
          val _tmpBucket: Int
          _tmpBucket = _stmt.getLong(_columnIndexOfBucket).toInt()
          val _tmpTotalMs: Long
          _tmpTotalMs = _stmt.getLong(_columnIndexOfTotalMs)
          _item = TimeBucketRow(_tmpBucket,_tmpTotalMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getDistinctArtistAlbumsBefore(beforeMs: Long): List<ArtistAlbumRow> {
    val _sql: String = "SELECT DISTINCT artist, album FROM play_events WHERE timestamp < ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, beforeMs)
        val _columnIndexOfArtist: Int = 0
        val _columnIndexOfAlbum: Int = 1
        val _result: MutableList<ArtistAlbumRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: ArtistAlbumRow
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpAlbum: String
          _tmpAlbum = _stmt.getText(_columnIndexOfAlbum)
          _item = ArtistAlbumRow(_tmpArtist,_tmpAlbum)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getEarliestEventTimestamp(): Long? {
    val _sql: String = "SELECT MIN(timestamp) FROM play_events"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _result: Long?
        if (_stmt.step()) {
          val _tmp: Long?
          if (_stmt.isNull(0)) {
            _tmp = null
          } else {
            _tmp = _stmt.getLong(0)
          }
          _result = _tmp
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getEarliestEventTimestampBefore(beforeMs: Long): Long? {
    val _sql: String = "SELECT MIN(timestamp) FROM play_events WHERE timestamp < ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, beforeMs)
        val _result: Long?
        if (_stmt.step()) {
          val _tmp: Long?
          if (_stmt.isNull(0)) {
            _tmp = null
          } else {
            _tmp = _stmt.getLong(0)
          }
          _result = _tmp
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAllRollups(): List<MonthlyRollupEntity> {
    val _sql: String = "SELECT * FROM monthly_rollups ORDER BY month_start_ms ASC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfMonthStartMs: Int = getColumnIndexOrThrow(_stmt, "month_start_ms")
        val _columnIndexOfTotalTimeMs: Int = getColumnIndexOrThrow(_stmt, "total_time_ms")
        val _columnIndexOfTotalPlays: Int = getColumnIndexOrThrow(_stmt, "total_plays")
        val _columnIndexOfUniqueSongs: Int = getColumnIndexOrThrow(_stmt, "unique_songs")
        val _columnIndexOfUniqueArtists: Int = getColumnIndexOrThrow(_stmt, "unique_artists")
        val _columnIndexOfTopSongsJson: Int = getColumnIndexOrThrow(_stmt, "top_songs_json")
        val _columnIndexOfTopArtistsJson: Int = getColumnIndexOrThrow(_stmt, "top_artists_json")
        val _columnIndexOfUpdatedAtMs: Int = getColumnIndexOrThrow(_stmt, "updated_at_ms")
        val _result: MutableList<MonthlyRollupEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: MonthlyRollupEntity
          val _tmpMonthStartMs: Long
          _tmpMonthStartMs = _stmt.getLong(_columnIndexOfMonthStartMs)
          val _tmpTotalTimeMs: Long
          _tmpTotalTimeMs = _stmt.getLong(_columnIndexOfTotalTimeMs)
          val _tmpTotalPlays: Int
          _tmpTotalPlays = _stmt.getLong(_columnIndexOfTotalPlays).toInt()
          val _tmpUniqueSongs: Int
          _tmpUniqueSongs = _stmt.getLong(_columnIndexOfUniqueSongs).toInt()
          val _tmpUniqueArtists: Int
          _tmpUniqueArtists = _stmt.getLong(_columnIndexOfUniqueArtists).toInt()
          val _tmpTopSongsJson: String
          _tmpTopSongsJson = _stmt.getText(_columnIndexOfTopSongsJson)
          val _tmpTopArtistsJson: String
          _tmpTopArtistsJson = _stmt.getText(_columnIndexOfTopArtistsJson)
          val _tmpUpdatedAtMs: Long
          _tmpUpdatedAtMs = _stmt.getLong(_columnIndexOfUpdatedAtMs)
          _item = MonthlyRollupEntity(_tmpMonthStartMs,_tmpTotalTimeMs,_tmpTotalPlays,_tmpUniqueSongs,_tmpUniqueArtists,_tmpTopSongsJson,_tmpTopArtistsJson,_tmpUpdatedAtMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getRollupsInRange(fromMs: Long, toMs: Long): List<MonthlyRollupEntity> {
    val _sql: String = "SELECT * FROM monthly_rollups WHERE month_start_ms >= ? AND month_start_ms < ? ORDER BY month_start_ms ASC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, fromMs)
        _argIndex = 2
        _stmt.bindLong(_argIndex, toMs)
        val _columnIndexOfMonthStartMs: Int = getColumnIndexOrThrow(_stmt, "month_start_ms")
        val _columnIndexOfTotalTimeMs: Int = getColumnIndexOrThrow(_stmt, "total_time_ms")
        val _columnIndexOfTotalPlays: Int = getColumnIndexOrThrow(_stmt, "total_plays")
        val _columnIndexOfUniqueSongs: Int = getColumnIndexOrThrow(_stmt, "unique_songs")
        val _columnIndexOfUniqueArtists: Int = getColumnIndexOrThrow(_stmt, "unique_artists")
        val _columnIndexOfTopSongsJson: Int = getColumnIndexOrThrow(_stmt, "top_songs_json")
        val _columnIndexOfTopArtistsJson: Int = getColumnIndexOrThrow(_stmt, "top_artists_json")
        val _columnIndexOfUpdatedAtMs: Int = getColumnIndexOrThrow(_stmt, "updated_at_ms")
        val _result: MutableList<MonthlyRollupEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: MonthlyRollupEntity
          val _tmpMonthStartMs: Long
          _tmpMonthStartMs = _stmt.getLong(_columnIndexOfMonthStartMs)
          val _tmpTotalTimeMs: Long
          _tmpTotalTimeMs = _stmt.getLong(_columnIndexOfTotalTimeMs)
          val _tmpTotalPlays: Int
          _tmpTotalPlays = _stmt.getLong(_columnIndexOfTotalPlays).toInt()
          val _tmpUniqueSongs: Int
          _tmpUniqueSongs = _stmt.getLong(_columnIndexOfUniqueSongs).toInt()
          val _tmpUniqueArtists: Int
          _tmpUniqueArtists = _stmt.getLong(_columnIndexOfUniqueArtists).toInt()
          val _tmpTopSongsJson: String
          _tmpTopSongsJson = _stmt.getText(_columnIndexOfTopSongsJson)
          val _tmpTopArtistsJson: String
          _tmpTopArtistsJson = _stmt.getText(_columnIndexOfTopArtistsJson)
          val _tmpUpdatedAtMs: Long
          _tmpUpdatedAtMs = _stmt.getLong(_columnIndexOfUpdatedAtMs)
          _item = MonthlyRollupEntity(_tmpMonthStartMs,_tmpTotalTimeMs,_tmpTotalPlays,_tmpUniqueSongs,_tmpUniqueArtists,_tmpTopSongsJson,_tmpTopArtistsJson,_tmpUpdatedAtMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getRollupUpdatedRows(): List<RollupUpdatedRow> {
    val _sql: String = "SELECT month_start_ms, updated_at_ms FROM monthly_rollups"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfMonthStartMs: Int = 0
        val _columnIndexOfUpdatedAtMs: Int = 1
        val _result: MutableList<RollupUpdatedRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: RollupUpdatedRow
          val _tmpMonthStartMs: Long
          _tmpMonthStartMs = _stmt.getLong(_columnIndexOfMonthStartMs)
          val _tmpUpdatedAtMs: Long
          _tmpUpdatedAtMs = _stmt.getLong(_columnIndexOfUpdatedAtMs)
          _item = RollupUpdatedRow(_tmpMonthStartMs,_tmpUpdatedAtMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun mergeExistingHistory(
    videoId: String,
    playCount: Int,
    lastPlayed: Long,
    watchDuration: Long,
  ): Int {
    val _sql: String = """
        |
        |        UPDATE watch_history
        |        SET play_count = MAX(play_count, ?),
        |            last_played = MAX(last_played, ?),
        |            watch_duration = MAX(watch_duration, ?)
        |        WHERE video_id = ?
        |        
        """.trimMargin()
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, playCount.toLong())
        _argIndex = 2
        _stmt.bindLong(_argIndex, lastPlayed)
        _argIndex = 3
        _stmt.bindLong(_argIndex, watchDuration)
        _argIndex = 4
        _stmt.bindText(_argIndex, videoId)
        _stmt.step()
        getTotalChangedRows(_connection)
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAllHistory() {
    val _sql: String = "DELETE FROM watch_history"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun prunePlayEvents(maxEntries: Int) {
    val _sql: String = "DELETE FROM play_events WHERE id NOT IN (SELECT id FROM play_events ORDER BY id DESC LIMIT ?)"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, maxEntries.toLong())
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAllPlayEvents() {
    val _sql: String = "DELETE FROM play_events"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAllRollups() {
    val _sql: String = "DELETE FROM monthly_rollups"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public companion object {
    public fun getRequiredConverters(): List<KClass<*>> = emptyList()
  }
}
