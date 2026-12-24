package com.example.tsuki.domain.repository

import com.example.tsuki.domain.model.MediaTrack
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    fun observeFavorites(): Flow<List<MediaTrack>>
    suspend fun isFavorite(trackId: String): Boolean
    suspend fun addFavorite(track: MediaTrack)
    suspend fun removeFavorite(trackId: String)
    fun observeWatchHistory(limit: Int = 100): Flow<List<MediaTrack>>
    suspend fun recordWatchHistory(track: MediaTrack)
    suspend fun clearWatchHistory()
}
