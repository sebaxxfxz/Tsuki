package com.example.tsuki.core.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.tsuki.core.data.db.entities.DownloadedTrackEntity
import com.example.tsuki.core.data.db.entities.LyricsEntity
import com.example.tsuki.core.data.db.entities.LyricsSyncOffsetEntity
import com.example.tsuki.core.data.db.entities.PendingScrobbleEntity
import com.example.tsuki.core.data.db.entities.RecognitionHistoryEntity
import com.example.tsuki.core.data.db.entities.TrackTagEntity

data class StoredLyricsRow(
    @ColumnInfo(name = "video_id") val videoId: String,
    @ColumnInfo(name = "track_title") val trackTitle: String,
    @ColumnInfo(name = "artist") val artist: String,
    @ColumnInfo(name = "lyrics_raw") val lyricsRaw: String,
    @ColumnInfo(name = "source") val source: String,
    @ColumnInfo(name = "offset_ms") val offsetMs: Long
)

@Dao
interface TrackTagDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrackTagEntity)

    @Query("SELECT mood FROM track_tags WHERE video_id = :videoId LIMIT 1")
    suspend fun getMood(videoId: String): String?

    @Query("DELETE FROM track_tags WHERE video_id = :videoId")
    suspend fun deleteById(videoId: String)

    @Query("SELECT * FROM track_tags ORDER BY updated DESC")
    suspend fun getAll(): List<TrackTagEntity>
}

@Dao
interface LyricsDao {
    @Query(
        """
        SELECT l.video_id, l.track_title, l.artist, l.lyrics_raw, l.source, COALESCE(o.offset_ms, 0) AS offset_ms
        FROM lyrics l
        LEFT JOIN lyrics_sync_offset o ON l.video_id = o.video_id
        ORDER BY l.cached_timestamp DESC
        """
    )
    fun getAllStoredBlocking(): List<StoredLyricsRow>

    @Query("SELECT * FROM lyrics WHERE video_id = :videoId LIMIT 1")
    fun getByIdBlocking(videoId: String): LyricsEntity?

    @Query("SELECT * FROM lyrics WHERE video_id = :videoId LIMIT 1")
    suspend fun getById(videoId: String): LyricsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertBlocking(entity: LyricsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LyricsEntity)

    @Query("DELETE FROM lyrics WHERE video_id NOT IN (SELECT video_id FROM lyrics ORDER BY cached_timestamp DESC LIMIT :maxEntries)")
    fun pruneBlocking(maxEntries: Int = 1500)

    @Query("DELETE FROM lyrics WHERE video_id NOT IN (SELECT video_id FROM lyrics ORDER BY cached_timestamp DESC LIMIT :maxEntries)")
    suspend fun prune(maxEntries: Int = 1500)

    @Query("SELECT offset_ms FROM lyrics_sync_offset WHERE video_id = :videoId LIMIT 1")
    fun getSyncOffsetBlocking(videoId: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertSyncOffsetBlocking(entity: LyricsSyncOffsetEntity)

    @Query("DELETE FROM lyrics_sync_offset WHERE video_id = :videoId")
    fun deleteSyncOffsetBlocking(videoId: String)
}

@Dao
interface RecognitionHistoryDao {
    @Insert
    suspend fun insert(entity: RecognitionHistoryEntity): Long

    @Query(
        """
        DELETE FROM recognition_history
        WHERE id NOT IN (SELECT id FROM recognition_history ORDER BY created_at DESC LIMIT :maxEntries)
        """
    )
    suspend fun prune(maxEntries: Int)

    @Transaction
    suspend fun insertAndPrune(entity: RecognitionHistoryEntity, maxEntries: Int) {
        insert(entity)
        prune(maxEntries)
    }

    @Query("DELETE FROM recognition_history WHERE created_at = :createdAt AND title = :title")
    suspend fun deleteByCreatedAtAndTitle(createdAt: Long, title: String)

    @Query("DELETE FROM recognition_history")
    suspend fun deleteAll()

    @Query("SELECT * FROM recognition_history ORDER BY created_at DESC")
    suspend fun getAll(): List<RecognitionHistoryEntity>
}

@Dao
interface DownloadDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadedTrackEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(entity: DownloadedTrackEntity)

    @Query("DELETE FROM downloaded_tracks WHERE video_id = :videoId")
    suspend fun deleteById(videoId: String)

    @Query("DELETE FROM downloaded_tracks WHERE video_id = :videoId AND is_video = :isVideo")
    suspend fun deleteByIdAndType(videoId: String, isVideo: Int)

    @Query("SELECT * FROM downloaded_tracks ORDER BY downloaded_at DESC")
    suspend fun getAll(): List<DownloadedTrackEntity>

    @Query("SELECT file_path FROM downloaded_tracks WHERE video_id = :videoId")
    suspend fun getFilePaths(videoId: String): List<String>
}

@Dao
interface ScrobbleDao {
    @Insert
    fun insertBlocking(entity: PendingScrobbleEntity): Long

    @Query("SELECT * FROM pending_scrobbles ORDER BY id ASC LIMIT :limit")
    fun fetchPendingBlocking(limit: Int): List<PendingScrobbleEntity>

    @Query("DELETE FROM pending_scrobbles WHERE id = :id")
    fun deleteByIdBlocking(id: Long): Int

    @Query("UPDATE pending_scrobbles SET retry_count = retry_count + 1 WHERE id = :id")
    fun incrementRetryBlocking(id: Long): Int

    @Query("SELECT COUNT(*) FROM pending_scrobbles")
    fun countBlocking(): Int

    @Query("DELETE FROM pending_scrobbles")
    fun clearBlocking()
}
