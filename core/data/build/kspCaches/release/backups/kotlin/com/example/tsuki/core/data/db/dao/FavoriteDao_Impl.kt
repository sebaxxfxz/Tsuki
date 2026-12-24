package com.example.tsuki.core.`data`.db.dao

import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.coroutines.createFlow
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.performInTransactionSuspending
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import com.example.tsuki.core.`data`.db.entities.FavoriteEntity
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
public class FavoriteDao_Impl(
  __db: RoomDatabase,
) : FavoriteDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfFavoriteEntity: EntityInsertAdapter<FavoriteEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfFavoriteEntity = object : EntityInsertAdapter<FavoriteEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `favorites` (`video_id`,`title`,`artist`,`artwork_url`,`is_video`,`added_timestamp`) VALUES (?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: FavoriteEntity) {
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
        statement.bindLong(6, entity.addedTimestamp)
      }
    }
  }

  public override suspend fun upsert(entity: FavoriteEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfFavoriteEntity.insert(_connection, entity)
  }

  public override suspend fun upsertAll(entities: List<FavoriteEntity>): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfFavoriteEntity.insert(_connection, entities)
  }

  public override suspend fun replaceAll(entities: List<FavoriteEntity>, clearExisting: Boolean): Unit = performInTransactionSuspending(__db) {
    super@FavoriteDao_Impl.replaceAll(entities, clearExisting)
  }

  public override fun observeAll(): Flow<List<FavoriteEntity>> {
    val _sql: String = "SELECT * FROM favorites ORDER BY added_timestamp DESC"
    return createFlow(__db, false, arrayOf("favorites")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfAddedTimestamp: Int = getColumnIndexOrThrow(_stmt, "added_timestamp")
        val _result: MutableList<FavoriteEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: FavoriteEntity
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
          val _tmpAddedTimestamp: Long
          _tmpAddedTimestamp = _stmt.getLong(_columnIndexOfAddedTimestamp)
          _item = FavoriteEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpAddedTimestamp)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAll(): List<FavoriteEntity> {
    val _sql: String = "SELECT * FROM favorites ORDER BY added_timestamp DESC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfAddedTimestamp: Int = getColumnIndexOrThrow(_stmt, "added_timestamp")
        val _result: MutableList<FavoriteEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: FavoriteEntity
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
          val _tmpAddedTimestamp: Long
          _tmpAddedTimestamp = _stmt.getLong(_columnIndexOfAddedTimestamp)
          _item = FavoriteEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpAddedTimestamp)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getPagedRecent(
    query: String,
    limit: Int,
    offset: Int,
  ): List<FavoriteEntity> {
    val _sql: String = """
        |
        |        SELECT * FROM favorites
        |        WHERE ? = '' OR LOWER(title) LIKE '%' || LOWER(?) || '%' OR LOWER(artist) LIKE '%' || LOWER(?) || '%'
        |        ORDER BY added_timestamp DESC
        |        LIMIT ? OFFSET ?
        |        
        """.trimMargin()
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, query)
        _argIndex = 2
        _stmt.bindText(_argIndex, query)
        _argIndex = 3
        _stmt.bindText(_argIndex, query)
        _argIndex = 4
        _stmt.bindLong(_argIndex, limit.toLong())
        _argIndex = 5
        _stmt.bindLong(_argIndex, offset.toLong())
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfAddedTimestamp: Int = getColumnIndexOrThrow(_stmt, "added_timestamp")
        val _result: MutableList<FavoriteEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: FavoriteEntity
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
          val _tmpAddedTimestamp: Long
          _tmpAddedTimestamp = _stmt.getLong(_columnIndexOfAddedTimestamp)
          _item = FavoriteEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpAddedTimestamp)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getPagedByTitle(
    query: String,
    limit: Int,
    offset: Int,
  ): List<FavoriteEntity> {
    val _sql: String = """
        |
        |        SELECT * FROM favorites
        |        WHERE ? = '' OR LOWER(title) LIKE '%' || LOWER(?) || '%' OR LOWER(artist) LIKE '%' || LOWER(?) || '%'
        |        ORDER BY LOWER(title) ASC, added_timestamp DESC
        |        LIMIT ? OFFSET ?
        |        
        """.trimMargin()
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, query)
        _argIndex = 2
        _stmt.bindText(_argIndex, query)
        _argIndex = 3
        _stmt.bindText(_argIndex, query)
        _argIndex = 4
        _stmt.bindLong(_argIndex, limit.toLong())
        _argIndex = 5
        _stmt.bindLong(_argIndex, offset.toLong())
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfAddedTimestamp: Int = getColumnIndexOrThrow(_stmt, "added_timestamp")
        val _result: MutableList<FavoriteEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: FavoriteEntity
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
          val _tmpAddedTimestamp: Long
          _tmpAddedTimestamp = _stmt.getLong(_columnIndexOfAddedTimestamp)
          _item = FavoriteEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpAddedTimestamp)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getPagedByArtist(
    query: String,
    limit: Int,
    offset: Int,
  ): List<FavoriteEntity> {
    val _sql: String = """
        |
        |        SELECT * FROM favorites
        |        WHERE ? = '' OR LOWER(title) LIKE '%' || LOWER(?) || '%' OR LOWER(artist) LIKE '%' || LOWER(?) || '%'
        |        ORDER BY LOWER(artist) ASC, LOWER(title) ASC
        |        LIMIT ? OFFSET ?
        |        
        """.trimMargin()
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, query)
        _argIndex = 2
        _stmt.bindText(_argIndex, query)
        _argIndex = 3
        _stmt.bindText(_argIndex, query)
        _argIndex = 4
        _stmt.bindLong(_argIndex, limit.toLong())
        _argIndex = 5
        _stmt.bindLong(_argIndex, offset.toLong())
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfArtworkUrl: Int = getColumnIndexOrThrow(_stmt, "artwork_url")
        val _columnIndexOfIsVideo: Int = getColumnIndexOrThrow(_stmt, "is_video")
        val _columnIndexOfAddedTimestamp: Int = getColumnIndexOrThrow(_stmt, "added_timestamp")
        val _result: MutableList<FavoriteEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: FavoriteEntity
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
          val _tmpAddedTimestamp: Long
          _tmpAddedTimestamp = _stmt.getLong(_columnIndexOfAddedTimestamp)
          _item = FavoriteEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpArtworkUrl,_tmpIsVideo,_tmpAddedTimestamp)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAddedTimestamp(videoId: String): Long? {
    val _sql: String = "SELECT added_timestamp FROM favorites WHERE video_id = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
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

  public override suspend fun exists(videoId: String): Boolean {
    val _sql: String = "SELECT EXISTS(SELECT 1 FROM favorites WHERE video_id = ?)"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, videoId)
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

  public override suspend fun deleteById(videoId: String) {
    val _sql: String = "DELETE FROM favorites WHERE video_id = ?"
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

  public override suspend fun deleteAll() {
    val _sql: String = "DELETE FROM favorites"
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
