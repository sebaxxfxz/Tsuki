package com.example.tsuki.data.local

import android.content.Context
import com.example.tsuki.core.data.db.TsukiDatabase
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toFavoriteEntity
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toMediaTrack
import com.example.tsuki.domain.model.MediaTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class FavoritesManager(private val db: TsukiDatabase) {

    private val dao = db.favoriteDao()
    private val toggleMutex = Mutex()
    private val _favoritesVersion = MutableStateFlow(System.currentTimeMillis())
    val favoritesVersion: StateFlow<Long> = _favoritesVersion.asStateFlow()

    suspend fun addFavorites(tracks: List<MediaTrack>, clearExisting: Boolean = false) = withContext(Dispatchers.IO) {
        try {
            var baseTimestamp = System.currentTimeMillis()
            val entities = tracks.map { track ->
                val entity = track.toFavoriteEntity(baseTimestamp)
                baseTimestamp -= 10L
                entity
            }
            dao.replaceAll(entities, clearExisting)
            if (clearExisting) {
                checkpointAndVacuum()
            }
            _favoritesVersion.value = System.currentTimeMillis()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun toggleFavorite(track: MediaTrack): Boolean = withContext(Dispatchers.IO) {
        toggleMutex.withLock {
            val key = track.videoId ?: track.id
            val isFav = isFavorite(key)
            if (isFav) {
                removeFavorite(key)
                false
            } else {
                addFavorite(track)
                true
            }
        }
    }

    suspend fun addFavorite(track: MediaTrack) = withContext(Dispatchers.IO) {
        try {
            val videoId = track.videoId ?: track.id
            val existingTs = dao.getAddedTimestamp(videoId)
            dao.upsert(track.toFavoriteEntity(existingTs ?: System.currentTimeMillis()))
            _favoritesVersion.value = System.currentTimeMillis()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun removeFavorite(trackId: String) = withContext(Dispatchers.IO) {
        try {
            dao.deleteById(trackId)
            _favoritesVersion.value = System.currentTimeMillis()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun isFavorite(trackId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            dao.exists(trackId)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun isTrackFavorite(track: MediaTrack): Boolean = withContext(Dispatchers.IO) {
        val key = track.videoId ?: track.id
        isFavorite(key) || (track.videoId != null && isFavorite(track.id))
    }

    suspend fun getFavoriteTracks(): List<MediaTrack> = withContext(Dispatchers.IO) {
        try {
            dao.getAll().map { it.toMediaTrack() }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    suspend fun checkpointAndVacuum() = withContext(Dispatchers.IO) {
        db.checkpointAndVacuum()
    }

}
