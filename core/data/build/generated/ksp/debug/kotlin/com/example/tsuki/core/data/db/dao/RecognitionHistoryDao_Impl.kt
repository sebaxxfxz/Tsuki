package com.example.tsuki.core.`data`.db.dao

import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.performInTransactionSuspending
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import com.example.tsuki.core.`data`.db.entities.RecognitionHistoryEntity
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
public class RecognitionHistoryDao_Impl(
  __db: RoomDatabase,
) : RecognitionHistoryDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfRecognitionHistoryEntity:
      EntityInsertAdapter<RecognitionHistoryEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfRecognitionHistoryEntity = object : EntityInsertAdapter<RecognitionHistoryEntity>() {
      protected override fun createQuery(): String = "INSERT OR ABORT INTO `recognition_history` (`id`,`title`,`artist`,`album`,`cover_url`,`shazam_url`,`created_at`) VALUES (nullif(?, 0),?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: RecognitionHistoryEntity) {
        statement.bindLong(1, entity.id)
        statement.bindText(2, entity.title)
        statement.bindText(3, entity.artist)
        val _tmpAlbum: String? = entity.album
        if (_tmpAlbum == null) {
          statement.bindNull(4)
        } else {
          statement.bindText(4, _tmpAlbum)
        }
        val _tmpCoverUrl: String? = entity.coverUrl
        if (_tmpCoverUrl == null) {
          statement.bindNull(5)
        } else {
          statement.bindText(5, _tmpCoverUrl)
        }
        val _tmpShazamUrl: String? = entity.shazamUrl
        if (_tmpShazamUrl == null) {
          statement.bindNull(6)
        } else {
          statement.bindText(6, _tmpShazamUrl)
        }
        statement.bindLong(7, entity.createdAt)
      }
    }
  }

  public override suspend fun insert(entity: RecognitionHistoryEntity): Long = performSuspending(__db, false, true) { _connection ->
    val _result: Long = __insertAdapterOfRecognitionHistoryEntity.insertAndReturnId(_connection, entity)
    _result
  }

  public override suspend fun insertAndPrune(entity: RecognitionHistoryEntity, maxEntries: Int): Unit = performInTransactionSuspending(__db) {
    super@RecognitionHistoryDao_Impl.insertAndPrune(entity, maxEntries)
  }

  public override suspend fun getAll(): List<RecognitionHistoryEntity> {
    val _sql: String = "SELECT * FROM recognition_history ORDER BY created_at DESC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfAlbum: Int = getColumnIndexOrThrow(_stmt, "album")
        val _columnIndexOfCoverUrl: Int = getColumnIndexOrThrow(_stmt, "cover_url")
        val _columnIndexOfShazamUrl: Int = getColumnIndexOrThrow(_stmt, "shazam_url")
        val _columnIndexOfCreatedAt: Int = getColumnIndexOrThrow(_stmt, "created_at")
        val _result: MutableList<RecognitionHistoryEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: RecognitionHistoryEntity
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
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
          val _tmpCoverUrl: String?
          if (_stmt.isNull(_columnIndexOfCoverUrl)) {
            _tmpCoverUrl = null
          } else {
            _tmpCoverUrl = _stmt.getText(_columnIndexOfCoverUrl)
          }
          val _tmpShazamUrl: String?
          if (_stmt.isNull(_columnIndexOfShazamUrl)) {
            _tmpShazamUrl = null
          } else {
            _tmpShazamUrl = _stmt.getText(_columnIndexOfShazamUrl)
          }
          val _tmpCreatedAt: Long
          _tmpCreatedAt = _stmt.getLong(_columnIndexOfCreatedAt)
          _item = RecognitionHistoryEntity(_tmpId,_tmpTitle,_tmpArtist,_tmpAlbum,_tmpCoverUrl,_tmpShazamUrl,_tmpCreatedAt)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun prune(maxEntries: Int) {
    val _sql: String = """
        |
        |        DELETE FROM recognition_history
        |        WHERE id NOT IN (SELECT id FROM recognition_history ORDER BY created_at DESC LIMIT ?)
        |        
        """.trimMargin()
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

  public override suspend fun deleteByCreatedAtAndTitle(createdAt: Long, title: String) {
    val _sql: String = "DELETE FROM recognition_history WHERE created_at = ? AND title = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, createdAt)
        _argIndex = 2
        _stmt.bindText(_argIndex, title)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAll() {
    val _sql: String = "DELETE FROM recognition_history"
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
