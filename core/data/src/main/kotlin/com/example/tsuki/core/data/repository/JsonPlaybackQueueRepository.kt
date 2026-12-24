package com.example.tsuki.core.data.repository

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.repository.PlaybackQueueRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class StoredQueuePayload(
    val tracks: List<MediaTrack>,
    val index: Int,
    val positionMs: Long,
    val savedAt: Long,
    val wasPlaying: Boolean = false
)

class JsonPlaybackQueueRepository(
    private val storageDir: File,
    private val clockMs: () -> Long = System::currentTimeMillis
) : PlaybackQueueRepository {

    private val json = Json { ignoreUnknownKeys = true }

    private fun queueFile(): File = File(storageDir, FILE_NAME)

    override suspend fun saveQueue(tracks: List<MediaTrack>, currentIndex: Int, positionMs: Long) =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = queueFile()
                if (tracks.isEmpty()) {
                    if (file.exists()) file.delete()
                    return@withContext
                }
                storageDir.mkdirs()
                val trimmed = tracks.take(MAX_TRACKS)
                val safeIndex = currentIndex.coerceIn(0, trimmed.lastIndex)
                val payload = StoredQueuePayload(
                    tracks = trimmed,
                    index = safeIndex,
                    positionMs = positionMs.coerceAtLeast(0L),
                    savedAt = clockMs(),
                    wasPlaying = false
                )
                file.writeText(json.encodeToString(StoredQueuePayload.serializer(), payload))
            }
            Unit
        }

    override suspend fun loadQueue(): Pair<List<MediaTrack>, Int>? = withContext(Dispatchers.IO) {
        runCatching {
            val file = queueFile()
            if (!file.exists()) return@withContext null
            val payload = json.decodeFromString(StoredQueuePayload.serializer(), file.readText())
            if (payload.tracks.isEmpty()) return@withContext null
            if (clockMs() - payload.savedAt > TTL_MS) return@withContext null
            payload.tracks to payload.index.coerceIn(0, payload.tracks.lastIndex)
        }.getOrNull()
    }

    override suspend fun clearQueue() = withContext(Dispatchers.IO) {
        runCatching {
            val file = queueFile()
            if (file.exists()) file.delete()
        }
        Unit
    }

    companion object {
        private const val FILE_NAME = "tsuki_queue.json"
        private const val MAX_TRACKS = 200
        private const val TTL_MS = 30L * 24L * 60L * 60L * 1000L
    }
}
