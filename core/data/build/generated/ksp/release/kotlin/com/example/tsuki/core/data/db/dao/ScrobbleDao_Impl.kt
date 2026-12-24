package com.example.tsuki.core.`data`.db.dao

import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.getTotalChangedRows
import androidx.room.util.performBlocking
import androidx.sqlite.SQLiteStatement
import com.example.tsuki.core.`data`.db.entities.PendingScrobbleEntity
import javax.`annotation`.processing.Generated
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.MutableList
import kotlin.collections.mutableListOf
import kotlin.reflect.KClass

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class ScrobbleDao_Impl(
  __db: RoomDatabase,
) : ScrobbleDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfPendingScrobbleEntity: EntityInsertAdapter<PendingScrobbleEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfPendingScrobbleEntity = object : EntityInsertAdapter<PendingScrobbleEntity>() {
      protected override fun createQuery(): String = "INSERT OR ABORT INTO `pending_scrobbles` (`id`,`service`,`title`,`artist`,`album`,`duration_seconds`,`timestamp_seconds`,`retry_count`,`created_at_ms`) VALUES (nullif(?, 0),?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: PendingScrobbleEntity) {
        statement.bindLong(1, entity.id)
        statement.bindText(2, entity.service)
        statement.bindText(3, entity.title)
        statement.bindText(4, entity.artist)
        val _tmpAlbum: String? = entity.album
        if (_tmpAlbum == null) {
          statement.bindNull(5)
        } else {
          statement.bindText(5, _tmpAlbum)
        }
        statement.bindLong(6, entity.durationSeconds)
        statement.bindLong(7, entity.timestampSeconds)
        statement.bindLong(8, entity.retryCount.toLong())
        statement.bindLong(9, entity.createdAtMs)
      }
    }
  }

  public override fun insertBlocking(entity: PendingScrobbleEntity): Long = performBlocking(__db, false, true) { _connection ->
    val _result: Long = __insertAdapterOfPendingScrobbleEntity.insertAndReturnId(_connection, entity)
    _result
  }

  public override fun fetchPendingBlocking(limit: Int): List<PendingScrobbleEntity> {
    val _sql: String = "SELECT * FROM pending_scrobbles ORDER BY id ASC LIMIT ?"
    return performBlocking(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, limit.toLong())
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfService: Int = getColumnIndexOrThrow(_stmt, "service")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfAlbum: Int = getColumnIndexOrThrow(_stmt, "album")
        val _columnIndexOfDurationSeconds: Int = getColumnIndexOrThrow(_stmt, "duration_seconds")
        val _columnIndexOfTimestampSeconds: Int = getColumnIndexOrThrow(_stmt, "timestamp_seconds")
        val _columnIndexOfRetryCount: Int = getColumnIndexOrThrow(_stmt, "retry_count")
        val _columnIndexOfCreatedAtMs: Int = getColumnIndexOrThrow(_stmt, "created_at_ms")
        val _result: MutableList<PendingScrobbleEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: PendingScrobbleEntity
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpService: String
          _tmpService = _stmt.getText(_columnIndexOfService)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpAlbum: String?
          if (_stmt.isNull(_columnIndexOfAlbum)) {
            _tmpAlbum = null
          } else {
            _tmpAlbum = _stmt.getText(_columnIndexOfAlbum)
          }
          val _tmpDurationSeconds: Long
          _tmpDurationSeconds = _stmt.getLong(_columnIndexOfDurationSeconds)
          val _tmpTimestampSeconds: Long
          _tmpTimestampSeconds = _stmt.getLong(_columnIndexOfTimestampSeconds)
          val _tmpRetryCount: Int
          _tmpRetryCount = _stmt.getLong(_columnIndexOfRetryCount).toInt()
          val _tmpCreatedAtMs: Long
          _tmpCreatedAtMs = _stmt.getLong(_columnIndexOfCreatedAtMs)
          _item = PendingScrobbleEntity(_tmpId,_tmpService,_tmpTitle,_tmpArtist,_tmpAlbum,_tmpDurationSeconds,_tmpTimestampSeconds,_tmpRetryCount,_tmpCreatedAtMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun countBlocking(): Int {
    val _sql: String = "SELECT COUNT(*) FROM pending_scrobbles"
    return performBlocking(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _result: Int
        if (_stmt.step()) {
          _result = _stmt.getLong(0).toInt()
        } else {
          _result = 0
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun deleteByIdBlocking(id: Long): Int {
    val _sql: String = "DELETE FROM pending_scrobbles WHERE id = ?"
    return performBlocking(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, id)
        _stmt.step()
        getTotalChangedRows(_connection)
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun incrementRetryBlocking(id: Long): Int {
    val _sql: String = "UPDATE pending_scrobbles SET retry_count = retry_count + 1 WHERE id = ?"
    return performBlocking(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, id)
        _stmt.step()
        getTotalChangedRows(_connection)
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun clearBlocking() {
    val _sql: String = "DELETE FROM pending_scrobbles"
    return performBlocking(__db, false, true) { _connection ->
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
