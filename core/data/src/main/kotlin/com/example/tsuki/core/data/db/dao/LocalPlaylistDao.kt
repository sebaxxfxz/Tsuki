package com.example.tsuki.core.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.tsuki.core.data.db.entities.LocalPlaylistEntity
import com.example.tsuki.core.data.db.entities.LocalPlaylistSongEntity

data class LocalPlaylistCountRow(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "cnt") val trackCount: Int
)

data class LocalPlaylistSummaryRow(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "track_count") val trackCount: Int,
    @ColumnInfo(name = "first_json") val firstTrackJson: String?,
    @ColumnInfo(name = "second_json") val secondTrackJson: String? = null,
    @ColumnInfo(name = "third_json") val thirdTrackJson: String? = null,
    @ColumnInfo(name = "fourth_json") val fourthTrackJson: String? = null
)

private const val NTH_TRACK_JSON =
    "(SELECT n.track_json FROM local_playlist_songs n WHERE n.playlist_id = p.id ORDER BY n.position ASC LIMIT 1 OFFSET "

private const val PREVIEW_COLUMNS =
    NTH_TRACK_JSON + "0) AS first_json, " + NTH_TRACK_JSON + "1) AS second_json, " + NTH_TRACK_JSON + "2) AS third_json, " + NTH_TRACK_JSON + "3) AS fourth_json"

@Dao
interface LocalPlaylistDao {
    @Insert
    suspend fun insertPlaylist(playlist: LocalPlaylistEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSongs(songs: List<LocalPlaylistSongEntity>)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM local_playlist_songs WHERE playlist_id = :playlistId")
    suspend fun getNextPosition(playlistId: Long): Int

    @Query("SELECT track_json FROM local_playlist_songs WHERE playlist_id = :playlistId ORDER BY position ASC")
    suspend fun getTrackJsons(playlistId: Long): List<String>

    @Query("SELECT * FROM local_playlist_songs ORDER BY playlist_id ASC, position ASC")
    suspend fun getAllSongs(): List<LocalPlaylistSongEntity>

    @Query("SELECT * FROM local_playlists ORDER BY created_at DESC")
    suspend fun getAllPlaylists(): List<LocalPlaylistEntity>

    @Query("SELECT * FROM local_playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: Long): LocalPlaylistEntity?

    @Query("UPDATE local_playlists SET name = :newName WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String)

    @Query("DELETE FROM local_playlist_songs WHERE playlist_id = :playlistId")
    suspend fun deleteSongsByPlaylist(playlistId: Long)

    @Query("DELETE FROM local_playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Long)

    @Query(
        """
        SELECT p.id, p.name, p.created_at, COUNT(s.position) AS cnt
        FROM local_playlists p
        LEFT JOIN local_playlist_songs s ON s.playlist_id = p.id
        GROUP BY p.id
        ORDER BY p.created_at DESC
        """
    )
    suspend fun getPlaylistsWithCount(): List<LocalPlaylistCountRow>

    @Query(
        """
        SELECT p.id, p.name,
               COUNT(s.position) AS track_count,
               """ + PREVIEW_COLUMNS + """
        FROM local_playlists p
        LEFT JOIN local_playlist_songs s ON p.id = s.playlist_id
        GROUP BY p.id, p.name
        ORDER BY p.created_at DESC
        """
    )
    suspend fun getPlaylistSummaries(): List<LocalPlaylistSummaryRow>

    @Query(
        """
        SELECT p.id, p.name,
               COUNT(s.position) AS track_count,
               """ + PREVIEW_COLUMNS + """
        FROM local_playlists p
        LEFT JOIN local_playlist_songs s ON p.id = s.playlist_id
        WHERE :query = '' OR LOWER(p.name) LIKE '%' || LOWER(:query) || '%'
        GROUP BY p.id, p.name
        ORDER BY p.created_at DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getPlaylistSummariesPagedRecent(query: String, limit: Int, offset: Int): List<LocalPlaylistSummaryRow>

    @Query(
        """
        SELECT p.id, p.name,
               COUNT(s.position) AS track_count,
               """ + PREVIEW_COLUMNS + """
        FROM local_playlists p
        LEFT JOIN local_playlist_songs s ON p.id = s.playlist_id
        WHERE :query = '' OR LOWER(p.name) LIKE '%' || LOWER(:query) || '%'
        GROUP BY p.id, p.name
        ORDER BY LOWER(p.name) ASC, p.created_at DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getPlaylistSummariesPagedByName(query: String, limit: Int, offset: Int): List<LocalPlaylistSummaryRow>

    @Query(
        """
        SELECT p.id, p.name,
               COUNT(s.position) AS track_count,
               """ + PREVIEW_COLUMNS + """
        FROM local_playlists p
        LEFT JOIN local_playlist_songs s ON p.id = s.playlist_id
        WHERE :query = '' OR LOWER(p.name) LIKE '%' || LOWER(:query) || '%'
        GROUP BY p.id, p.name
        ORDER BY track_count DESC, p.created_at DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getPlaylistSummariesPagedByCount(query: String, limit: Int, offset: Int): List<LocalPlaylistSummaryRow>

    @Transaction
    suspend fun createPlaylistWithSongs(name: String, createdAt: Long, trackJsons: List<String>): Long {
        val id = insertPlaylist(LocalPlaylistEntity(name = name, createdAt = createdAt))
        if (id <= 0L) throw IllegalStateException("Failed to insert playlist")
        if (trackJsons.isNotEmpty()) {
            upsertSongs(trackJsons.mapIndexed { index, raw ->
                LocalPlaylistSongEntity(playlistId = id, position = index, trackJson = raw)
            })
        }
        return id
    }

    @Transaction
    suspend fun appendSongs(playlistId: Long, trackJsons: List<String>) {
        if (trackJsons.isEmpty()) return
        val start = getNextPosition(playlistId)
        upsertSongs(trackJsons.mapIndexed { offset, raw ->
            LocalPlaylistSongEntity(playlistId = playlistId, position = start + offset, trackJson = raw)
        })
    }

    @Transaction
    suspend fun replaceSongs(playlistId: Long, trackJsons: List<String>) {
        deleteSongsByPlaylist(playlistId)
        if (trackJsons.isNotEmpty()) {
            upsertSongs(trackJsons.mapIndexed { index, raw ->
                LocalPlaylistSongEntity(playlistId = playlistId, position = index, trackJson = raw)
            })
        }
    }

    @Transaction
    suspend fun deletePlaylistAndSongs(playlistId: Long) {
        deleteSongsByPlaylist(playlistId)
        deletePlaylistById(playlistId)
    }
}
