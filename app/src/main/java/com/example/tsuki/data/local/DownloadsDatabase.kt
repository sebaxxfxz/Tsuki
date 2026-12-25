package com.example.tsuki.data.local

import android.content.Context
import android.net.Uri
import com.example.tsuki.core.data.db.TsukiDatabase
import com.example.tsuki.core.data.db.entities.DownloadedTrackEntity
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class DownloadsDatabase(private val db: TsukiDatabase) {

    private val dao = db.downloadDao()

    suspend fun saveDownload(
        videoId: String,
        title: String,
        artist: String,
        artworkUrl: String?,
        filePath: String,
        durationMs: Long = 0L,
        isVideo: Boolean = false,
        fileSize: Long = 0L
    ) = withContext(Dispatchers.IO) {
        dao.upsert(
            DownloadedTrackEntity(
                videoId = videoId,
                title = title,
                artist = artist,
                artworkUrl = artworkUrl,
                durationMs = durationMs,
                filePath = filePath,
                mediaType = if (isVideo) MediaType.STREAM_VIDEO.name else MediaType.LOCAL_AUDIO.name,
                isVideo = if (isVideo) 1 else 0,
                fileSize = fileSize,
                downloadedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveDownloadIfAbsent(
        videoId: String,
        title: String,
        artist: String,
        artworkUrl: String?,
        filePath: String,
        durationMs: Long = 0L,
        isVideo: Boolean = false,
        fileSize: Long = 0L
    ) = withContext(Dispatchers.IO) {
        dao.insertIfAbsent(
            DownloadedTrackEntity(
                videoId = videoId,
                title = title,
                artist = artist,
                artworkUrl = artworkUrl,
                durationMs = durationMs,
                filePath = filePath,
                mediaType = if (isVideo) MediaType.STREAM_VIDEO.name else MediaType.LOCAL_AUDIO.name,
                isVideo = if (isVideo) 1 else 0,
                fileSize = fileSize,
                downloadedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeDownload(videoId: String, onlyVideo: Boolean? = null) = withContext(Dispatchers.IO) {
        when (onlyVideo) {
            true -> dao.deleteByIdAndType(videoId, 1)
            false -> dao.deleteByIdAndType(videoId, 0)
            null -> dao.deleteById(videoId)
        }
    }

    suspend fun getAllDownloadedTracks(): List<MediaTrack> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<MediaTrack>()
        val staleVideoIds = mutableListOf<String>()

        for (entity in dao.getAll()) {
            val file = File(entity.filePath)
            if (!file.exists() || file.length() == 0L) {
                staleVideoIds.add(entity.videoId)
                continue
            }
            val isVideo = entity.isVideo == 1
            val fileUri = Uri.fromFile(file).toString()
            tracks.add(
                MediaTrack(
                    id = entity.videoId,
                    title = entity.title,
                    artist = entity.artist,
                    artworkUrl = entity.artworkUrl ?: "https://i.ytimg.com/vi/${entity.videoId}/hqdefault.jpg",
                    durationMs = entity.durationMs,
                    isLocal = true,
                    streamUrl = fileUri,
                    mediaType = if (isVideo) MediaType.STREAM_VIDEO else MediaType.LOCAL_AUDIO,
                    videoId = entity.videoId,
                    isVideoItem = isVideo
                )
            )
        }

        for (vid in staleVideoIds) {
            dao.deleteById(vid)
        }
        tracks
    }

    suspend fun isTrackDownloaded(videoId: String): Boolean = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext false
        dao.getFilePaths(videoId).any { path ->
            File(path).let { it.exists() && it.length() > 0L }
        }
    }

    suspend fun checkpointAndVacuum() = withContext(Dispatchers.IO) {
        db.checkpointAndVacuum()
    }

}
