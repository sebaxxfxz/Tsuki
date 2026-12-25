package com.example.tsuki.core.data.repository

import com.example.tsuki.core.data.db.dao.FavoriteDao
import com.example.tsuki.core.data.db.dao.WatchHistoryDao
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toFavoriteEntity
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toMediaTrack
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomLibraryRepository(
    private val favoriteDao: FavoriteDao,
    private val watchHistoryDao: WatchHistoryDao,
    private val clockMs: () -> Long = System::currentTimeMillis
) : LibraryRepository {

    override fun observeFavorites(): Flow<List<MediaTrack>> =
        favoriteDao.observeAll().map { entities -> entities.map { it.toMediaTrack() } }

    override suspend fun isFavorite(trackId: String): Boolean =
        favoriteDao.exists(trackId)

    override suspend fun addFavorite(track: MediaTrack) {
        val key = track.videoId ?: track.id
        val existingTs = favoriteDao.getAddedTimestamp(key)
        favoriteDao.upsert(track.toFavoriteEntity(existingTs ?: clockMs()))
    }

    override suspend fun removeFavorite(trackId: String) {
        favoriteDao.deleteById(trackId)
    }

    override fun observeWatchHistory(limit: Int): Flow<List<MediaTrack>> =
        watchHistoryDao.observeRecentHistory(limit).map { entities -> entities.map { it.toMediaTrack() } }

    override suspend fun recordWatchHistory(track: MediaTrack) {
        val key = track.videoId ?: track.id
        watchHistoryDao.recordPlayback(
            videoId = key,
            title = track.title,
            artist = track.artist,
            artworkUrl = track.artworkUrl,
            isVideo = track.isVideoItem,
            nowMs = clockMs(),
            watchDurationMs = 0L
        )
    }

    override suspend fun clearWatchHistory() {
        watchHistoryDao.clearHistoryAndStats()
    }
}
