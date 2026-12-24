package com.example.tsuki.core.`data`.db.dao

import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.performInTransactionSuspending
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import com.example.tsuki.core.`data`.db.entities.LocalPlaylistEntity
import com.example.tsuki.core.`data`.db.entities.LocalPlaylistSongEntity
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
public class LocalPlaylistDao_Impl(
  __db: RoomDatabase,
) : LocalPlaylistDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfLocalPlaylistEntity: EntityInsertAdapter<LocalPlaylistEntity>

  private val __insertAdapterOfLocalPlaylistSongEntity: EntityInsertAdapter<LocalPlaylistSongEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfLocalPlaylistEntity = object : EntityInsertAdapter<LocalPlaylistEntity>() {
      protected override fun createQuery(): String = "INSERT OR ABORT INTO `local_playlists` (`id`,`name`,`created_at`) VALUES (nullif(?, 0),?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: LocalPlaylistEntity) {
        statement.bindLong(1, entity.id)
        statement.bindText(2, entity.name)
        statement.bindLong(3, entity.createdAt)
      }
    }
    this.__insertAdapterOfLocalPlaylistSongEntity = object : EntityInsertAdapter<LocalPlaylistSongEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `local_playlist_songs` (`playlist_id`,`position`,`track_json`) VALUES (?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: LocalPlaylistSongEntity) {
        statement.bindLong(1, entity.playlistId)
        statement.bindLong(2, entity.position.toLong())
        statement.bindText(3, entity.trackJson)
      }
    }
  }

  public override suspend fun insertPlaylist(playlist: LocalPlaylistEntity): Long = performSuspending(__db, false, true) { _connection ->
    val _result: Long = __insertAdapterOfLocalPlaylistEntity.insertAndReturnId(_connection, playlist)
    _result
  }

  public override suspend fun upsertSongs(songs: List<LocalPlaylistSongEntity>): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfLocalPlaylistSongEntity.insert(_connection, songs)
  }

  public override suspend fun createPlaylistWithSongs(
    name: String,
    createdAt: Long,
    trackJsons: List<String>,
  ): Long = performInTransactionSuspending(__db) {
    super@LocalPlaylistDao_Impl.createPlaylistWithSongs(name, createdAt, trackJsons)
  }

  public override suspend fun appendSongs(playlistId: Long, trackJsons: List<String>): Unit = performInTransactionSuspending(__db) {
    super@LocalPlaylistDao_Impl.appendSongs(playlistId, trackJsons)
  }

  public override suspend fun replaceSongs(playlistId: Long, trackJsons: List<String>): Unit = performInTransactionSuspending(__db) {
    super@LocalPlaylistDao_Impl.replaceSongs(playlistId, trackJsons)
  }

  public override suspend fun deletePlaylistAndSongs(playlistId: Long): Unit = performInTransactionSuspending(__db) {
    super@LocalPlaylistDao_Impl.deletePlaylistAndSongs(playlistId)
  }

  public override suspend fun getNextPosition(playlistId: Long): Int {
    val _sql: String = "SELECT COALESCE(MAX(position), -1) + 1 FROM local_playlist_songs WHERE playlist_id = ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, playlistId)
        val _result: Int
        if (_stmt.step()) {
          val _tmp: Int
          _tmp = _stmt.getLong(0).toInt()
          _result = _tmp
        } else {
          _result = 0
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getTrackJsons(playlistId: Long): List<String> {
    val _sql: String = "SELECT track_json FROM local_playlist_songs WHERE playlist_id = ? ORDER BY position ASC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, playlistId)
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

  public override suspend fun getAllSongs(): List<LocalPlaylistSongEntity> {
    val _sql: String = "SELECT * FROM local_playlist_songs ORDER BY playlist_id ASC, position ASC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfPlaylistId: Int = getColumnIndexOrThrow(_stmt, "playlist_id")
        val _columnIndexOfPosition: Int = getColumnIndexOrThrow(_stmt, "position")
        val _columnIndexOfTrackJson: Int = getColumnIndexOrThrow(_stmt, "track_json")
        val _result: MutableList<LocalPlaylistSongEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: LocalPlaylistSongEntity
          val _tmpPlaylistId: Long
          _tmpPlaylistId = _stmt.getLong(_columnIndexOfPlaylistId)
          val _tmpPosition: Int
          _tmpPosition = _stmt.getLong(_columnIndexOfPosition).toInt()
          val _tmpTrackJson: String
          _tmpTrackJson = _stmt.getText(_columnIndexOfTrackJson)
          _item = LocalPlaylistSongEntity(_tmpPlaylistId,_tmpPosition,_tmpTrackJson)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAllPlaylists(): List<LocalPlaylistEntity> {
    val _sql: String = "SELECT * FROM local_playlists ORDER BY created_at DESC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfName: Int = getColumnIndexOrThrow(_stmt, "name")
        val _columnIndexOfCreatedAt: Int = getColumnIndexOrThrow(_stmt, "created_at")
        val _result: MutableList<LocalPlaylistEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: LocalPlaylistEntity
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpName: String
          _tmpName = _stmt.getText(_columnIndexOfName)
          val _tmpCreatedAt: Long
          _tmpCreatedAt = _stmt.getLong(_columnIndexOfCreatedAt)
          _item = LocalPlaylistEntity(_tmpId,_tmpName,_tmpCreatedAt)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getPlaylistById(playlistId: Long): LocalPlaylistEntity? {
    val _sql: String = "SELECT * FROM local_playlists WHERE id = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, playlistId)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfName: Int = getColumnIndexOrThrow(_stmt, "name")
        val _columnIndexOfCreatedAt: Int = getColumnIndexOrThrow(_stmt, "created_at")
        val _result: LocalPlaylistEntity?
        if (_stmt.step()) {
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpName: String
          _tmpName = _stmt.getText(_columnIndexOfName)
          val _tmpCreatedAt: Long
          _tmpCreatedAt = _stmt.getLong(_columnIndexOfCreatedAt)
          _result = LocalPlaylistEntity(_tmpId,_tmpName,_tmpCreatedAt)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getPlaylistsWithCount(): List<LocalPlaylistCountRow> {
    val _sql: String = """
        |
        |        SELECT p.id, p.name, p.created_at, COUNT(s.position) AS cnt
        |        FROM local_playlists p
        |        LEFT JOIN local_playlist_songs s ON s.playlist_id = p.id
        |        GROUP BY p.id
        |        ORDER BY p.created_at DESC
        |        
        """.trimMargin()
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = 0
        val _columnIndexOfName: Int = 1
        val _columnIndexOfCreatedAt: Int = 2
        val _columnIndexOfTrackCount: Int = 3
        val _result: MutableList<LocalPlaylistCountRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: LocalPlaylistCountRow
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpName: String
          _tmpName = _stmt.getText(_columnIndexOfName)
          val _tmpCreatedAt: Long
          _tmpCreatedAt = _stmt.getLong(_columnIndexOfCreatedAt)
          val _tmpTrackCount: Int
          _tmpTrackCount = _stmt.getLong(_columnIndexOfTrackCount).toInt()
          _item = LocalPlaylistCountRow(_tmpId,_tmpName,_tmpCreatedAt,_tmpTrackCount)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getPlaylistSummaries(): List<LocalPlaylistSummaryRow> {
    val _sql: String = """
        |
        |        SELECT p.id, p.name,
        |               COUNT(s.position) AS track_count,
        |               (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 0) AS first_json, (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 1) AS second_json, (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 2) AS third_json, (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 3) AS fourth_json
        |        FROM local_playlists p
        |        LEFT JOIN local_playlist_songs s ON p.id = s.playlist_id
        |        GROUP BY p.id, p.name
        |        ORDER BY p.created_at DESC
        |        
        """.trimMargin()
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = 0
        val _columnIndexOfName: Int = 1
        val _columnIndexOfTrackCount: Int = 2
        val _columnIndexOfFirstTrackJson: Int = 3
        val _columnIndexOfSecondTrackJson: Int = 4
        val _columnIndexOfThirdTrackJson: Int = 5
        val _columnIndexOfFourthTrackJson: Int = 6
        val _result: MutableList<LocalPlaylistSummaryRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: LocalPlaylistSummaryRow
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpName: String
          _tmpName = _stmt.getText(_columnIndexOfName)
          val _tmpTrackCount: Int
          _tmpTrackCount = _stmt.getLong(_columnIndexOfTrackCount).toInt()
          val _tmpFirstTrackJson: String?
          if (_stmt.isNull(_columnIndexOfFirstTrackJson)) {
            _tmpFirstTrackJson = null
          } else {
            _tmpFirstTrackJson = _stmt.getText(_columnIndexOfFirstTrackJson)
          }
          val _tmpSecondTrackJson: String?
          if (_stmt.isNull(_columnIndexOfSecondTrackJson)) {
            _tmpSecondTrackJson = null
          } else {
            _tmpSecondTrackJson = _stmt.getText(_columnIndexOfSecondTrackJson)
          }
          val _tmpThirdTrackJson: String?
          if (_stmt.isNull(_columnIndexOfThirdTrackJson)) {
            _tmpThirdTrackJson = null
          } else {
            _tmpThirdTrackJson = _stmt.getText(_columnIndexOfThirdTrackJson)
          }
          val _tmpFourthTrackJson: String?
          if (_stmt.isNull(_columnIndexOfFourthTrackJson)) {
            _tmpFourthTrackJson = null
          } else {
            _tmpFourthTrackJson = _stmt.getText(_columnIndexOfFourthTrackJson)
          }
          _item = LocalPlaylistSummaryRow(_tmpId,_tmpName,_tmpTrackCount,_tmpFirstTrackJson,_tmpSecondTrackJson,_tmpThirdTrackJson,_tmpFourthTrackJson)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getPlaylistSummariesPagedRecent(
    query: String,
    limit: Int,
    offset: Int,
  ): List<LocalPlaylistSummaryRow> {
    val _sql: String = """
        |
        |        SELECT p.id, p.name,
        |               COUNT(s.position) AS track_count,
        |               (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 0) AS first_json, (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 1) AS second_json, (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 2) AS third_json, (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 3) AS fourth_json
        |        FROM local_playlists p
        |        LEFT JOIN local_playlist_songs s ON p.id = s.playlist_id
        |        WHERE ? = '' OR LOWER(p.name) LIKE '%' || LOWER(?) || '%'
        |        GROUP BY p.id, p.name
        |        ORDER BY p.created_at DESC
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
        _stmt.bindLong(_argIndex, limit.toLong())
        _argIndex = 4
        _stmt.bindLong(_argIndex, offset.toLong())
        val _columnIndexOfId: Int = 0
        val _columnIndexOfName: Int = 1
        val _columnIndexOfTrackCount: Int = 2
        val _columnIndexOfFirstTrackJson: Int = 3
        val _columnIndexOfSecondTrackJson: Int = 4
        val _columnIndexOfThirdTrackJson: Int = 5
        val _columnIndexOfFourthTrackJson: Int = 6
        val _result: MutableList<LocalPlaylistSummaryRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: LocalPlaylistSummaryRow
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpName: String
          _tmpName = _stmt.getText(_columnIndexOfName)
          val _tmpTrackCount: Int
          _tmpTrackCount = _stmt.getLong(_columnIndexOfTrackCount).toInt()
          val _tmpFirstTrackJson: String?
          if (_stmt.isNull(_columnIndexOfFirstTrackJson)) {
            _tmpFirstTrackJson = null
          } else {
            _tmpFirstTrackJson = _stmt.getText(_columnIndexOfFirstTrackJson)
          }
          val _tmpSecondTrackJson: String?
          if (_stmt.isNull(_columnIndexOfSecondTrackJson)) {
            _tmpSecondTrackJson = null
          } else {
            _tmpSecondTrackJson = _stmt.getText(_columnIndexOfSecondTrackJson)
          }
          val _tmpThirdTrackJson: String?
          if (_stmt.isNull(_columnIndexOfThirdTrackJson)) {
            _tmpThirdTrackJson = null
          } else {
            _tmpThirdTrackJson = _stmt.getText(_columnIndexOfThirdTrackJson)
          }
          val _tmpFourthTrackJson: String?
          if (_stmt.isNull(_columnIndexOfFourthTrackJson)) {
            _tmpFourthTrackJson = null
          } else {
            _tmpFourthTrackJson = _stmt.getText(_columnIndexOfFourthTrackJson)
          }
          _item = LocalPlaylistSummaryRow(_tmpId,_tmpName,_tmpTrackCount,_tmpFirstTrackJson,_tmpSecondTrackJson,_tmpThirdTrackJson,_tmpFourthTrackJson)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getPlaylistSummariesPagedByName(
    query: String,
    limit: Int,
    offset: Int,
  ): List<LocalPlaylistSummaryRow> {
    val _sql: String = """
        |
        |        SELECT p.id, p.name,
        |               COUNT(s.position) AS track_count,
        |               (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 0) AS first_json, (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 1) AS second_json, (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 2) AS third_json, (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 3) AS fourth_json
        |        FROM local_playlists p
        |        LEFT JOIN local_playlist_songs s ON p.id = s.playlist_id
        |        WHERE ? = '' OR LOWER(p.name) LIKE '%' || LOWER(?) || '%'
        |        GROUP BY p.id, p.name
        |        ORDER BY LOWER(p.name) ASC, p.created_at DESC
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
        _stmt.bindLong(_argIndex, limit.toLong())
        _argIndex = 4
        _stmt.bindLong(_argIndex, offset.toLong())
        val _columnIndexOfId: Int = 0
        val _columnIndexOfName: Int = 1
        val _columnIndexOfTrackCount: Int = 2
        val _columnIndexOfFirstTrackJson: Int = 3
        val _columnIndexOfSecondTrackJson: Int = 4
        val _columnIndexOfThirdTrackJson: Int = 5
        val _columnIndexOfFourthTrackJson: Int = 6
        val _result: MutableList<LocalPlaylistSummaryRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: LocalPlaylistSummaryRow
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpName: String
          _tmpName = _stmt.getText(_columnIndexOfName)
          val _tmpTrackCount: Int
          _tmpTrackCount = _stmt.getLong(_columnIndexOfTrackCount).toInt()
          val _tmpFirstTrackJson: String?
          if (_stmt.isNull(_columnIndexOfFirstTrackJson)) {
            _tmpFirstTrackJson = null
          } else {
            _tmpFirstTrackJson = _stmt.getText(_columnIndexOfFirstTrackJson)
          }
          val _tmpSecondTrackJson: String?
          if (_stmt.isNull(_columnIndexOfSecondTrackJson)) {
            _tmpSecondTrackJson = null
          } else {
            _tmpSecondTrackJson = _stmt.getText(_columnIndexOfSecondTrackJson)
          }
          val _tmpThirdTrackJson: String?
          if (_stmt.isNull(_columnIndexOfThirdTrackJson)) {
            _tmpThirdTrackJson = null
          } else {
            _tmpThirdTrackJson = _stmt.getText(_columnIndexOfThirdTrackJson)
          }
          val _tmpFourthTrackJson: String?
          if (_stmt.isNull(_columnIndexOfFourthTrackJson)) {
            _tmpFourthTrackJson = null
          } else {
            _tmpFourthTrackJson = _stmt.getText(_columnIndexOfFourthTrackJson)
          }
          _item = LocalPlaylistSummaryRow(_tmpId,_tmpName,_tmpTrackCount,_tmpFirstTrackJson,_tmpSecondTrackJson,_tmpThirdTrackJson,_tmpFourthTrackJson)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getPlaylistSummariesPagedByCount(
    query: String,
    limit: Int,
    offset: Int,
  ): List<LocalPlaylistSummaryRow> {
    val _sql: String = """
        |
        |        SELECT p.id, p.name,
        |               COUNT(s.position) AS track_count,
        |               (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 0) AS first_json, (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 1) AS second_json, (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 2) AS third_json, (SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET 3) AS fourth_json
        |        FROM local_playlists p
        |        LEFT JOIN local_playlist_songs s ON p.id = s.playlist_id
        |        WHERE ? = '' OR LOWER(p.name) LIKE '%' || LOWER(?) || '%'
        |        GROUP BY p.id, p.name
        |        ORDER BY track_count DESC, p.created_at DESC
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
        _stmt.bindLong(_argIndex, limit.toLong())
        _argIndex = 4
        _stmt.bindLong(_argIndex, offset.toLong())
        val _columnIndexOfId: Int = 0
        val _columnIndexOfName: Int = 1
        val _columnIndexOfTrackCount: Int = 2
        val _columnIndexOfFirstTrackJson: Int = 3
        val _columnIndexOfSecondTrackJson: Int = 4
        val _columnIndexOfThirdTrackJson: Int = 5
        val _columnIndexOfFourthTrackJson: Int = 6
        val _result: MutableList<LocalPlaylistSummaryRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: LocalPlaylistSummaryRow
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpName: String
          _tmpName = _stmt.getText(_columnIndexOfName)
          val _tmpTrackCount: Int
          _tmpTrackCount = _stmt.getLong(_columnIndexOfTrackCount).toInt()
          val _tmpFirstTrackJson: String?
          if (_stmt.isNull(_columnIndexOfFirstTrackJson)) {
            _tmpFirstTrackJson = null
          } else {
            _tmpFirstTrackJson = _stmt.getText(_columnIndexOfFirstTrackJson)
          }
          val _tmpSecondTrackJson: String?
          if (_stmt.isNull(_columnIndexOfSecondTrackJson)) {
            _tmpSecondTrackJson = null
          } else {
            _tmpSecondTrackJson = _stmt.getText(_columnIndexOfSecondTrackJson)
          }
          val _tmpThirdTrackJson: String?
          if (_stmt.isNull(_columnIndexOfThirdTrackJson)) {
            _tmpThirdTrackJson = null
          } else {
            _tmpThirdTrackJson = _stmt.getText(_columnIndexOfThirdTrackJson)
          }
          val _tmpFourthTrackJson: String?
          if (_stmt.isNull(_columnIndexOfFourthTrackJson)) {
            _tmpFourthTrackJson = null
          } else {
            _tmpFourthTrackJson = _stmt.getText(_columnIndexOfFourthTrackJson)
          }
          _item = LocalPlaylistSummaryRow(_tmpId,_tmpName,_tmpTrackCount,_tmpFirstTrackJson,_tmpSecondTrackJson,_tmpThirdTrackJson,_tmpFourthTrackJson)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun renamePlaylist(playlistId: Long, newName: String) {
    val _sql: String = "UPDATE local_playlists SET name = ? WHERE id = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, newName)
        _argIndex = 2
        _stmt.bindLong(_argIndex, playlistId)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteSongsByPlaylist(playlistId: Long) {
    val _sql: String = "DELETE FROM local_playlist_songs WHERE playlist_id = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, playlistId)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deletePlaylistById(playlistId: Long) {
    val _sql: String = "DELETE FROM local_playlists WHERE id = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, playlistId)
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
