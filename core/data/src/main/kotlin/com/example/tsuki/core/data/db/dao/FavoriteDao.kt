package com.example.tsuki.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.tsuki.core.data.db.entities.FavoriteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY added_timestamp DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites ORDER BY added_timestamp DESC")
    suspend fun getAll(): List<FavoriteEntity>

    @Query(
        """
        SELECT * FROM favorites
        WHERE :query = '' OR LOWER(title) LIKE '%' || LOWER(:query) || '%' OR LOWER(artist) LIKE '%' || LOWER(:query) || '%'
        ORDER BY added_timestamp DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getPagedRecent(query: String, limit: Int, offset: Int): List<FavoriteEntity>

    @Query(
        """
        SELECT * FROM favorites
        WHERE :query = '' OR LOWER(title) LIKE '%' || LOWER(:query) || '%' OR LOWER(artist) LIKE '%' || LOWER(:query) || '%'
        ORDER BY LOWER(title) ASC, added_timestamp DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getPagedByTitle(query: String, limit: Int, offset: Int): List<FavoriteEntity>

    @Query(
        """
        SELECT * FROM favorites
        WHERE :query = '' OR LOWER(title) LIKE '%' || LOWER(:query) || '%' OR LOWER(artist) LIKE '%' || LOWER(:query) || '%'
        ORDER BY LOWER(artist) ASC, LOWER(title) ASC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getPagedByArtist(query: String, limit: Int, offset: Int): List<FavoriteEntity>

    @Query("SELECT added_timestamp FROM favorites WHERE video_id = :videoId LIMIT 1")
    suspend fun getAddedTimestamp(videoId: String): Long?

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE video_id = :videoId)")
    suspend fun exists(videoId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<FavoriteEntity>)

    @Query("DELETE FROM favorites WHERE video_id = :videoId")
    suspend fun deleteById(videoId: String)

    @Query("DELETE FROM favorites")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(entities: List<FavoriteEntity>, clearExisting: Boolean) {
        if (clearExisting) {
            deleteAll()
        }
        upsertAll(entities)
    }
}
