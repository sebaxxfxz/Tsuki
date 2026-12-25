package com.example.tsuki.playback

import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class PendingDownload(
    val videoId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val attempts: Int = 0,
    val paused: Boolean = false
)

enum class DownloadStatus { QUEUED, DOWNLOADING, PAUSED, FAILED }

data class DownloadQueueItem(
    val videoId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val status: DownloadStatus,
    val progress: Int
)

object DownloadQueuePolicy {
    const val MAX_RETRIES = 3

    fun enqueue(list: List<PendingDownload>, item: PendingDownload): List<PendingDownload> =
        if (list.any { it.videoId == item.videoId }) {
            list.map { if (it.videoId == item.videoId) item.copy(attempts = it.attempts, paused = false) else it }
        } else {
            list + item
        }

    fun remove(list: List<PendingDownload>, videoId: String): List<PendingDownload> = list.filterNot { it.videoId == videoId }

    fun recordFailure(list: List<PendingDownload>, videoId: String): List<PendingDownload> =
        list.map { if (it.videoId == videoId) it.copy(attempts = it.attempts + 1) else it }

    fun retry(list: List<PendingDownload>, videoId: String): List<PendingDownload> =
        list.map { if (it.videoId == videoId) it.copy(attempts = 0, paused = false) else it }

    fun setPaused(list: List<PendingDownload>, paused: Boolean): List<PendingDownload> = list.map { it.copy(paused = paused) }

    fun isFailed(item: PendingDownload): Boolean = item.attempts > MAX_RETRIES

    fun removeFailed(list: List<PendingDownload>): List<PendingDownload> = list.filterNot(::isFailed)

    fun recoverable(list: List<PendingDownload>): List<PendingDownload> = list.filter { !it.paused && !isFailed(it) }

    fun buildQueue(list: List<PendingDownload>, progress: Map<String, Int>): List<DownloadQueueItem> = list.map {
        val active = progress[it.videoId]
        val status = when {
            active != null -> DownloadStatus.DOWNLOADING
            isFailed(it) -> DownloadStatus.FAILED
            it.paused -> DownloadStatus.PAUSED
            else -> DownloadStatus.QUEUED
        }
        DownloadQueueItem(it.videoId, it.title, it.artist, it.artworkUrl, status, active ?: 0)
    }
}

class PendingDownloadsStore(file: File) {
    private val atomicFile = AtomicFile(file)
    private val serializer = ListSerializer(PendingDownload.serializer())
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow(load())
    val items: StateFlow<List<PendingDownload>> = state

    private fun load(): List<PendingDownload> = runCatching {
        json.decodeFromString(serializer, atomicFile.readFully().decodeToString())
    }.getOrDefault(emptyList())

    @Synchronized
    fun update(transform: (List<PendingDownload>) -> List<PendingDownload>) {
        val next = transform(state.value)
        if (next == state.value) return
        state.value = next
        runCatching {
            val stream = atomicFile.startWrite()
            try {
                stream.write(json.encodeToString(serializer, next).encodeToByteArray())
                atomicFile.finishWrite(stream)
            } catch (e: Exception) {
                atomicFile.failWrite(stream)
                throw e
            }
        }.onFailure { Log.e("PendingDownloadsStore", "Could not persist queue", it) }
    }
}
