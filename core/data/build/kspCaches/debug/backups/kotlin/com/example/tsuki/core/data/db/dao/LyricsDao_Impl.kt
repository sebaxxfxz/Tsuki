package com.example.tsuki.core.`data`.db.dao

import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.performBlocking
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import com.example.tsuki.core.`data`.db.entities.LyricsEntity
import com.example.tsuki.core.`data`.db.entities.LyricsSyncOffsetEntity
import javax.`annotation`.processing.Generated
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.Unit
import kotlin.collections.List
import kotlin.collections.MutableList
import kotlin.collections.mutableListOf
import kotlin.reflect.KClass

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class LyricsDao_Impl(
  __db: RoomDatabase,
) : LyricsDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfLyricsEntity: EntityInsertAdapter<LyricsEntity>

  private val __insertAdapterOfLyricsSyncOffsetEntity: EntityInsertAdapter<LyricsSyncOffsetEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfLyricsEntity = object : EntityInsertAdapter<LyricsEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `lyrics` (`video_id`,`track_title`,`artist`,`lyrics_raw`,`source`,`cached_timestamp`) VALUES (?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: LyricsEntity) {
        statement.bindText(1, entity.videoId)
        statement.bindText(2, entity.trackTitle)
        statement.bindText(3, entity.artist)
        statement.bindText(4, entity.lyricsRaw)
        statement.bindText(5, entity.source)
        statement.bindLong(6, entity.cachedTimestamp)
      }
    }
    this.__insertAdapterOfLyricsSyncOffsetEntity = object : EntityInsertAdapter<LyricsSyncOffsetEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `lyrics_sync_offset` (`video_id`,`offset_ms`,`updated_at`) VALUES (?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: LyricsSyncOffsetEntity) {
        statement.bindText(1, entity.videoId)
        statement.bindLong(2, entity.offsetMs)
        statement.bindLong(3, entity.updatedAt)
      }
    }
  }

  public override fun upsertBlocking(entity: LyricsEntity): Unit = performBlocking(__db, false, true) { _connection ->
    __insertAdapterOfLyricsEntity.insert(_connection, entity)
  }

  public override suspend fun upsert(entity: LyricsEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfLyricsEntity.insert(_connection, entity)
  }

  public override fun upsertSyncOffsetBlocking(entity: LyricsSyncOffsetEntity): Unit = performBlocking(__db, false, true) { _connection ->
    __insertAdapterOfLyricsSyncOffsetEntity.insert(_connection, entity)
  }

  public override fun getAllStoredBlocking(): List<StoredLyricsRow> {
    val _sql: String = """
        |
        |        SELECT l.video_id, l.track_title, l.artist, l.lyrics_raw, l.source, COALESCE(o.offset_ms, 0) AS offset_ms
        |        FROM lyrics l
        |        LEFT JOIN lyrics_sync_offset o ON l.video_id = o.video_id
        |        ORDER BY l.cached_timestamp DESC
        |        
        """.trimMargin()
    return performBlocking(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfVideoId: Int = 0
        val _columnIndexOfTrackTitle: Int = 1
        val _columnIndexOfArtist: Int = 2
        val _columnIndexOfLyricsRaw: Int = 3
        val _columnIndexOfSource: Int = 4
        val _columnIndexOfOffsetMs: Int = 5
        val _result: MutableList<StoredLyricsRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: StoredLyricsRow
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTrackTitle: String
          _tmpTrackTitle = _stmt.getText(_columnIndexOfTrackTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpLyricsRaw: String
          _tmpLyricsRaw = _stmt.getText(_columnIndexOfLyricsRaw)
          val _tmpSource: String
          _tmpSource = _stmt.getText(_columnIndexOfSource)
          val _tmpOffsetMs: Long
          _tmpOffsetMs = _stmt.getLong(_columnIndexOfOffsetMs)
          _item = StoredLyricsRow(_tmpVideoId,_tmpTrackTitle,_tmpArtist,_tmpLyricsRaw,_tmpSource,_tmpOffsetMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun getByIdBlocking(videoId: String): LyricsEntity? {
    val _sql: String = "SELECT * FROM lyrics WHERE video_id = ? LIMIT 1"
    return performBlocking(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, videoId)
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTrackTitle: Int = getColumnIndexOrThrow(_stmt, "track_title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfLyricsRaw: Int = getColumnIndexOrThrow(_stmt, "lyrics_raw")
        val _columnIndexOfSource: Int = getColumnIndexOrThrow(_stmt, "source")
        val _columnIndexOfCachedTimestamp: Int = getColumnIndexOrThrow(_stmt, "cached_timestamp")
        val _result: LyricsEntity?
        if (_stmt.step()) {
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTrackTitle: String
          _tmpTrackTitle = _stmt.getText(_columnIndexOfTrackTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpLyricsRaw: String
          _tmpLyricsRaw = _stmt.getText(_columnIndexOfLyricsRaw)
          val _tmpSource: String
          _tmpSource = _stmt.getText(_columnIndexOfSource)
          val _tmpCachedTimestamp: Long
          _tmpCachedTimestamp = _stmt.getLong(_columnIndexOfCachedTimestamp)
          _result = LyricsEntity(_tmpVideoId,_tmpTrackTitle,_tmpArtist,_tmpLyricsRaw,_tmpSource,_tmpCachedTimestamp)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getById(videoId: String): LyricsEntity? {
    val _sql: String = "SELECT * FROM lyrics WHERE video_id = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, videoId)
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTrackTitle: Int = getColumnIndexOrThrow(_stmt, "track_title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfLyricsRaw: Int = getColumnIndexOrThrow(_stmt, "lyrics_raw")
        val _columnIndexOfSource: Int = getColumnIndexOrThrow(_stmt, "source")
        val _columnIndexOfCachedTimestamp: Int = getColumnIndexOrThrow(_stmt, "cached_timestamp")
        val _result: LyricsEntity?
        if (_stmt.step()) {
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTrackTitle: String
          _tmpTrackTitle = _stmt.getText(_columnIndexOfTrackTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpLyricsRaw: String
          _tmpLyricsRaw = _stmt.getText(_columnIndexOfLyricsRaw)
          val _tmpSource: String
          _tmpSource = _stmt.getText(_columnIndexOfSource)
          val _tmpCachedTimestamp: Long
          _tmpCachedTimestamp = _stmt.getLong(_columnIndexOfCachedTimestamp)
          _result = LyricsEntity(_tmpVideoId,_tmpTrackTitle,_tmpArtist,_tmpLyricsRaw,_tmpSource,_tmpCachedTimestamp)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun getSyncOffsetBlocking(videoId: String): Long? {
    val _sql: String = "SELECT offset_ms FROM lyrics_sync_offset WHERE video_id = ? LIMIT 1"
    return performBlocking(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, videoId)
        val _result: Long?
        if (_stmt.step()) {
          if (_stmt.isNull(0)) {
            _result = null
          } else {
            _result = _stmt.getLong(0)
          }
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun pruneBlocking(maxEntries: Int) {
    val _sql: String = "DELETE FROM lyrics WHERE video_id NOT IN (SELECT video_id FROM lyrics ORDER BY cached_timestamp DESC LIMIT ?)"
    return performBlocking(__db, false, true) { _connection ->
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

  public override suspend fun prune(maxEntries: Int) {
    val _sql: String = "DELETE FROM lyrics WHERE video_id NOT IN (SELECT video_id FROM lyrics ORDER BY cached_timestamp DESC LIMIT ?)"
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

  public override fun deleteSyncOffsetBlocking(videoId: String) {
    val _sql: String = "DELETE FROM lyrics_sync_offset WHERE video_id = ?"
    return performBlocking(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, videoId)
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
