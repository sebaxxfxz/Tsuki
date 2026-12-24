package com.example.tsuki.core.`data`.db.dao

import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import com.example.tsuki.core.`data`.db.entities.DownloadedTrackEntity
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
public class DownloadDao_Impl(
  __db: RoomDatabase,
) : DownloadDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfDownloadedTrackEntity: EntityInsertAdapter<DownloadedTrackEntity>

  private val __insertAdapterOfDownloadedTrackEntity_1: EntityInsertAdapter<DownloadedTrackEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfDownloadedTrackEntity = object : EntityInsertAdapter<DownloadedTrackEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `downloaded_tracks` (`video_id`,`title`,`artist`,`artwork_url`,`duration_ms`,`file_path`,`media_type`,`is_video`,`file_size`,`downloaded_at`) VALUES (?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: DownloadedTrackEntity) {
        statement.bindText(1, entity.videoId)
        statement.bindText(2, entity.title)
        statement.bindText(3, entity.artist)
        val _tmpArtworkUrl: String? = entity.artworkUrl
        if (_tmpArtworkUrl == null) {
          statement.bindNull(4)
        } else {
          statement.bindText(4, _tmpArtworkUrl)
        }
        statement.bindLong(5, entity.durationMs)
        statement.bindText(6, entity.filePath)
        statement.bindText(7, entity.mediaType)
        statement.bindLong(8, entity.isVideo.toLong())
        statement.bindLong(9, entity.fileSize)
        statement.bindLong(10, entity.downloadedAt)
      }
    }
    this.__insertAdapterOfDownloadedTrackEntity_1 = object : EntityInsertAdapter<DownloadedTrackEntity>() {
      protected override fun createQuery(): String = "INSERT OR IGNORE INTO `downloaded_tracks` (`video_id`,`title`,`artist`,`artwork_url`,`duration_ms`,`file_path`,`media_type`,`is_video`,`file_size`,`downloaded_at`) VALUES (?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: DownloadedTrackEntity) {
        statement.bindText(1, entity.videoId)
        statement.bindText(2, entity.title)
        statement.bindText(3, entity.artist)
        val _tmpArtworkUrl: String? = entity.artworkUrl
        if (_tmpArtworkUrl == null) {
          statement.bindNull(4)
        } else {
          statement.bindText(4, _tmpArtworkUrl)
        }
        statement.bindLong(5, entity.durationMs)
        statement.bindText(6, entity.filePath)
        statement.bindText(7, entity.mediaType)
        statement.bindLong(8, entity.isVideo.toLong())
        statement.bindLong(9, entity.fileSize)
        statement.bindLong(10, entity.downloadedAt)
      }
    }
  }

  public override suspend fun upsert(entity: DownloadedTrackEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfDownloadedTrackEntity.insert(_connection, entity)
  }

  public override suspend fun insertIfAbsent(entity: DownloadedTrackEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfDownloadedTrackEntity_1.insert(_connection, entity)
  }

  public override suspend fun getAll(): List<DownloadedTrackEntity> {
    val _sql: String = "SELECT * FROM downloaded_tracks ORDER BY downloaded_at DESC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfDurationMs: Int = getColumnIndexOrThrow(_stmt, "duration_ms")
        val _columnIndexOfFilePath: Int = getColumnIndexOrThrow(_stmt, "file_path")
        val _columnIndexOfMediaType: Int = getColumnIndexOrThrow(_stmt, "media_type")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfFileSize: Int = getColumnIndexOrThrow(_stmt, "file_size")
        val _columnIndexOfDownloadedAt: Int = getColumnIndexOrThrow(_stmt, "downloaded_at")
        val _result: MutableList<DownloadedTrackEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: DownloadedTrackEntity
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
          val _tmpDurationMs: Long
          _tmpDurationMs = _stmt.getLong(_columnIndexOfDurationMs)
          val _tmpFilePath: String
          _tmpFilePath = _stmt.getText(_columnIndexOfFilePath)
          val _tmpMediaType: String
          _tmpMediaType = _stmt.getText(_columnIndexOfMediaType)
          val _tmpIsVideo: Int
          _tmpIsVideo = _stmt.getLong(_columnIndexOfIsVideo).toInt()
          val _tmpFileSize: Long
          _tmpFileSize = _stmt.getLong(_columnIndexOfFileSize)
          val _tmpDownloadedAt: Long
          _tmpDownloadedAt = _stmt.getLong(_columnIndexOfDownloadedAt)
          _item = DownloadedTrackEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpDurationMs,_tmpFilePath,_tmpMediaType,_tmpIsVideo,_tmpFileSize,_tmpDownloadedAt)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getFilePaths(videoId: String): List<String> {
    val _sql: String = "SELECT file_path FROM downloaded_tracks WHERE video_id = ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, videoId)
        val _result: MutableList<String> = mutableListOf()
        while (_stmt.step()) {
          val _item: String
          _item = _stmt.getText(0)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteById(videoId: String) {
    val _sql: String = "DELETE FROM downloaded_tracks WHERE video_id = ?"
    return performSuspending(__db, false, true) { _connection ->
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

  public override suspend fun deleteByIdAndType(videoId: String, isVideo: Int) {
    val _sql: String = "DELETE FROM downloaded_tracks WHERE video_id = ? AND is_video = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, videoId)
        _argIndex = 2
        _stmt.bindLong(_argIndex, isVideo.toLong())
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
