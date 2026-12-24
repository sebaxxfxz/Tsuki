package com.example.tsuki.core.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.tsuki.core.data.db.entities.MonthlyRollupEntity
import com.example.tsuki.core.data.db.entities.PlayEventEntity
import com.example.tsuki.core.data.db.entities.WatchHistoryEntity
import kotlinx.coroutines.flow.Flow

data class AudioEventAggregateRow(
    @ColumnInfo(name = "video_id") val videoId: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "artist") val artist: String,
    @ColumnInfo(name = "artwork_url") val artworkUrl: String?,
    @ColumnInfo(name = "total_time") val totalTimeMs: Long
)

data class TimeBucketRow(
    @ColumnInfo(name = "bucket") val bucket: Int,
    @ColumnInfo(name = "total_ms") val totalMs: Long
)

data class ArtistAlbumRow(
    @ColumnInfo(name = "artist") val artist: String,
    @ColumnInfo(name = "album") val album: String
)

data class RollupUpdatedRow(
    @ColumnInfo(name = "month_start_ms") val monthStartMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long
)

@Dao
interface WatchHistoryDao {
    @Query("SELECT * FROM watch_history ORDER BY last_played DESC LIMIT :limit")
    fun observeRecentHistory(limit: Int): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history ORDER BY last_played DESC LIMIT :limit")
    suspend fun getRecentHistory(limit: Int): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history ORDER BY last_played DESC LIMIT :limit OFFSET :offset")
    suspend fun getHistoryPaged(limit: Int, offset: Int): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE is_video = 0 ORDER BY last_played DESC LIMIT :limit")
    suspend fun getRecentAudioHistory(limit: Int): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE is_video = 0 AND watch_duration > 0 ORDER BY watch_duration DESC LIMIT :limit")
    suspend fun getTopWatchDurationAudio(limit: Int): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE is_video = 0 AND (play_count >= 2 OR watch_duration >= 120000) ORDER BY play_count DESC, watch_duration DESC LIMIT :limit")
    suspend fun getTopPlayedAudio(limit: Int): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE last_played > :cutoff ORDER BY play_count DESC, last_played DESC LIMIT :limit")
    suspend fun getMostPlayedSince(cutoff: Long, limit: Int): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE last_played < :cutoff AND play_count >= 2 ORDER BY play_count DESC LIMIT :limit")
    suspend fun getForgottenFavorites(cutoff: Long, limit: Int): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE video_id = :videoId LIMIT 1")
    suspend fun getHistoryById(videoId: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entity: WatchHistoryEntity)

    @Query(
        """
        UPDATE watch_history
        SET play_count = MAX(play_count, :playCount),
            last_played = MAX(last_played, :lastPlayed),
            watch_duration = MAX(watch_duration, :watchDuration)
        WHERE video_id = :videoId
        """
    )
    suspend fun mergeExistingHistory(videoId: String, playCount: Int, lastPlayed: Long, watchDuration: Long): Int

    @Transaction
    suspend fun insertOrMergeHistory(entity: WatchHistoryEntity) {
        val updated = mergeExistingHistory(entity.videoId, entity.playCount, entity.lastPlayed, entity.watchDuration)
        if (updated == 0) {
            upsertHistory(entity)
        }
    }

    @Transaction
    suspend fun recordPlayback(
        videoId: String,
        title: String,
        artist: String,
        artworkUrl: String?,
        isVideo: Boolean,
        nowMs: Long,
        watchDurationMs: Long
    ) {
        val existing = getHistoryById(videoId)
        val playCount = (existing?.playCount ?: 0) + 1
        val totalDuration = (existing?.watchDuration ?: 0L) + watchDurationMs
        upsertHistory(
            WatchHistoryEntity(
                videoId = videoId,
                title = title,
                artist = artist,
                artworkUrl = artworkUrl,
                isVideo = if (isVideo) 1 else 0,
                playCount = playCount,
                lastPlayed = nowMs,
                watchDuration = totalDuration
            )
        )
    }

    @Query("DELETE FROM watch_history")
    suspend fun deleteAllHistory()

    @Insert
    suspend fun insertPlayEvent(entity: PlayEventEntity): Long

    @Query("DELETE FROM play_events WHERE id NOT IN (SELECT id FROM play_events ORDER BY id DESC LIMIT :maxEntries)")
    suspend fun prunePlayEvents(maxEntries: Int = 20000)

    @Query("SELECT * FROM play_events ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getAllPlayEvents(limit: Int): List<PlayEventEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM play_events WHERE video_id = :videoId AND timestamp = :timestamp AND play_time_ms = :playTimeMs)")
    suspend fun existsPlayEvent(videoId: String, timestamp: Long, playTimeMs: Long): Boolean

    @Query("SELECT * FROM play_events WHERE timestamp >= :fromMs")
    suspend fun getPlayEventsFrom(fromMs: Long): List<PlayEventEntity>

    @Query("SELECT * FROM play_events WHERE timestamp >= :fromMs AND timestamp < :toMs")
    suspend fun getPlayEventsInRange(fromMs: Long, toMs: Long): List<PlayEventEntity>

    @Query(
        """
        SELECT pe.video_id, pe.title, pe.artist, pe.artwork_url, SUM(pe.play_time_ms) AS total_time
        FROM play_events pe
        LEFT JOIN watch_history h ON pe.video_id = h.video_id
        WHERE pe.timestamp >= :windowStart AND (h.is_video IS NULL OR h.is_video = 0)
        GROUP BY pe.video_id
        HAVING total_time >= :minTotalMs
        ORDER BY total_time DESC
        LIMIT :limit
        """
    )
    suspend fun getSustainedAudioFromEvents(windowStart: Long, minTotalMs: Long, limit: Int): List<AudioEventAggregateRow>

    @Query(
        """
        SELECT pe.video_id, pe.title, pe.artist, pe.artwork_url, SUM(pe.play_time_ms) AS total_time
        FROM play_events pe
        LEFT JOIN watch_history h ON pe.video_id = h.video_id
        WHERE pe.timestamp >= :windowStart AND (h.is_video IS NULL OR h.is_video = 0)
        GROUP BY pe.video_id
        ORDER BY total_time DESC
        LIMIT :limit
        """
    )
    suspend fun getTopListeningTimeAudio(windowStart: Long, limit: Int): List<AudioEventAggregateRow>

    @Query(
        """
        SELECT CAST(strftime('%H', datetime(timestamp / 1000, 'unixepoch', 'localtime')) AS INTEGER) AS bucket,
               SUM(play_time_ms) AS total_ms
        FROM play_events
        WHERE timestamp >= :fromMs
        GROUP BY bucket
        """
    )
    suspend fun getHourDistribution(fromMs: Long): List<TimeBucketRow>

    @Query(
        """
        SELECT CAST(strftime('%w', datetime(timestamp / 1000, 'unixepoch', 'localtime')) AS INTEGER) AS bucket,
               SUM(play_time_ms) AS total_ms
        FROM play_events
        WHERE timestamp >= :fromMs
        GROUP BY bucket
        """
    )
    suspend fun getWeekdayDistribution(fromMs: Long): List<TimeBucketRow>

    @Query("SELECT DISTINCT artist, album FROM play_events WHERE timestamp < :beforeMs")
    suspend fun getDistinctArtistAlbumsBefore(beforeMs: Long): List<ArtistAlbumRow>

    @Query("SELECT MIN(timestamp) FROM play_events")
    suspend fun getEarliestEventTimestamp(): Long?

    @Query("SELECT MIN(timestamp) FROM play_events WHERE timestamp < :beforeMs")
    suspend fun getEarliestEventTimestampBefore(beforeMs: Long): Long?

    @Query("DELETE FROM play_events")
    suspend fun deleteAllPlayEvents()

    @Query("SELECT * FROM monthly_rollups ORDER BY month_start_ms ASC")
    suspend fun getAllRollups(): List<MonthlyRollupEntity>

    @Query("SELECT * FROM monthly_rollups WHERE month_start_ms >= :fromMs AND month_start_ms < :toMs ORDER BY month_start_ms ASC")
    suspend fun getRollupsInRange(fromMs: Long, toMs: Long): List<MonthlyRollupEntity>

    @Query("SELECT month_start_ms, updated_at_ms FROM monthly_rollups")
    suspend fun getRollupUpdatedRows(): List<RollupUpdatedRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRollup(entity: MonthlyRollupEntity)

    @Query("DELETE FROM monthly_rollups")
    suspend fun deleteAllRollups()

    @Transaction
    suspend fun clearHistoryAndStats() {
        deleteAllHistory()
        deleteAllPlayEvents()
        deleteAllRollups()
    }

    @Transaction
    suspend fun clearStatsOnly() {
        deleteAllPlayEvents()
        deleteAllRollups()
    }
}
