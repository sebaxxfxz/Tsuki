package com.example.tsuki.core.`data`.db.dao

import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import com.example.tsuki.core.`data`.db.entities.TrackTagEntity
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
public class TrackTagDao_Impl(
  __db: RoomDatabase,
) : TrackTagDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfTrackTagEntity: EntityInsertAdapter<TrackTagEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfTrackTagEntity = object : EntityInsertAdapter<TrackTagEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `track_tags` (`video_id`,`title`,`artist`,`mood`,`updated`) VALUES (?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: TrackTagEntity) {
        statement.bindText(1, entity.videoId)
        statement.bindText(2, entity.title)
        statement.bindText(3, entity.artist)
        statement.bindText(4, entity.mood)
        statement.bindLong(5, entity.updated)
      }
    }
  }

  public override suspend fun upsert(entity: TrackTagEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfTrackTagEntity.insert(_connection, entity)
  }

  public override suspend fun getMood(videoId: String): String? {
    val _sql: String = "SELECT mood FROM track_tags WHERE video_id = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, videoId)
        val _result: String?
        if (_stmt.step()) {
          if (_stmt.isNull(0)) {
            _result = null
          } else {
            _result = _stmt.getText(0)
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

  public override suspend fun getAll(): List<TrackTagEntity> {
    val _sql: String = "SELECT * FROM track_tags ORDER BY updated DESC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfVideoId: Int = getColumnIndexOrThrow(_stmt, "video_id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfArtist: Int = getColumnIndexOrThrow(_stmt, "artist")
        val _columnIndexOfMood: Int = getColumnIndexOrThrow(_stmt, "mood")
        val _columnIndexOfUpdated: Int = getColumnIndexOrThrow(_stmt, "updated")
        val _result: MutableList<TrackTagEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: TrackTagEntity
          val _tmpVideoId: String
          _tmpVideoId = _stmt.getText(_columnIndexOfVideoId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpArtist: String
          _tmpArtist = _stmt.getText(_columnIndexOfArtist)
          val _tmpMood: String
          _tmpMood = _stmt.getText(_columnIndexOfMood)
          val _tmpUpdated: Long
          _tmpUpdated = _stmt.getLong(_columnIndexOfUpdated)
          _item = TrackTagEntity(_tmpVideoId,_tmpTitle,_tmpArtist,_tmpMood,_tmpUpdated)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteById(videoId: String) {
    val _sql: String = "DELETE FROM track_tags WHERE video_id = ?"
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

  public companion object {
    public fun getRequiredConverters(): List<KClass<*>> = emptyList()
  }
}
