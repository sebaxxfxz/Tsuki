package com.example.tsuki.data.local

import android.content.Context
import com.example.tsuki.core.data.db.TsukiDatabase
import com.example.tsuki.core.data.db.entities.RecognitionHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class RecognitionEntry(
    val title: String,
    val artist: String,
    val album: String? = null,
    val coverUrl: String? = null,
    val shazamUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

class RecognitionHistoryManager(private val db: TsukiDatabase) {

    private val dao = db.recognitionHistoryDao()

    private val _history = MutableStateFlow<List<RecognitionEntry>>(emptyList())
    val history: StateFlow<List<RecognitionEntry>> = _history.asStateFlow()

    suspend fun add(entry: RecognitionEntry) = withContext(Dispatchers.IO) {
        dao.insertAndPrune(
            RecognitionHistoryEntity(
                title = entry.title,
                artist = entry.artist,
                album = entry.album,
                coverUrl = entry.coverUrl,
                shazamUrl = entry.shazamUrl,
                createdAt = entry.createdAt
            ),
            MAX_ENTRIES
        )
        refresh()
    }

    suspend fun remove(createdAt: Long, title: String) = withContext(Dispatchers.IO) {
        dao.deleteByCreatedAtAndTitle(createdAt, title)
        refresh()
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        dao.deleteAll()
        checkpointAndVacuum()
        refresh()
    }

    suspend fun checkpointAndVacuum() = withContext(Dispatchers.IO) {
        db.checkpointAndVacuum()
    }

    suspend fun getAllEntries(): List<RecognitionEntry> = withContext(Dispatchers.IO) {
        dao.getAll().map { entity ->
            RecognitionEntry(
                title = entity.title,
                artist = entity.artist,
                album = entity.album,
                coverUrl = entity.coverUrl,
                shazamUrl = entity.shazamUrl,
                createdAt = entity.createdAt
            )
        }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        _history.value = getAllEntries()
    }

    companion object {
        const val MAX_ENTRIES = 50
    }
}
