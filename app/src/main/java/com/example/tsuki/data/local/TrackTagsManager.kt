package com.example.tsuki.data.local

import android.content.Context
import com.example.tsuki.core.data.db.TsukiDatabase
import com.example.tsuki.core.data.db.entities.TrackTagEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class TrackTagEntry(
    val videoId: String,
    val title: String,
    val artist: String,
    val mood: String,
    val updated: Long
)

class TrackTagsManager(private val db: TsukiDatabase) {

    private val dao = db.trackTagDao()
    private val _tagsVersion = MutableStateFlow(System.currentTimeMillis())
    val tagsVersion: StateFlow<Long> = _tagsVersion.asStateFlow()

    suspend fun setMood(videoId: String, title: String, artist: String, mood: String) =
        withContext(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                dao.upsert(
                    TrackTagEntity(
                        videoId = videoId,
                        title = title,
                        artist = artist,
                        mood = mood.trim().lowercase(),
                        updated = now
                    )
                )
                _tagsVersion.value = now
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

    suspend fun getMood(videoId: String): String? = withContext(Dispatchers.IO) {
        try {
            dao.getMood(videoId)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun deleteMood(videoId: String) = withContext(Dispatchers.IO) {
        try {
            dao.deleteById(videoId)
            _tagsVersion.value = System.currentTimeMillis()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun getAllTags(): List<TrackTagEntry> = withContext(Dispatchers.IO) {
        try {
            dao.getAll().map { entity ->
                TrackTagEntry(
                    videoId = entity.videoId,
                    title = entity.title,
                    artist = entity.artist,
                    mood = entity.mood,
                    updated = entity.updated
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    suspend fun checkpointAndVacuum() = withContext(Dispatchers.IO) {
        db.checkpointAndVacuum()
    }

}
