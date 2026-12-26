package com.example.tsuki.playback

import android.content.Context
import android.util.Log
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.video.fetchRelatedPage
import com.example.tsuki.network.video.toMediaTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AutoQueueBatch(
    val tracks: List<MediaTrack> = emptyList(),
    val continuation: String? = null
)

class AutoQueueHelper(
    private val client: TSukiInnerTubeClient,
    private val filterNewTracks: suspend (List<MediaTrack>) -> List<MediaTrack> = { it }
) {

    companion object {
        private const val TAG = "AutoQueueHelper"
        private const val MAX_AUTO_QUEUE_ITEMS = 15
        private const val MAX_RADIO_BATCH_ITEMS = 45
    }

    suspend fun extendQueueBatch(
        current: MediaTrack,
        existingQueue: List<MediaTrack> = emptyList(),
        continuation: String? = null,
        userLibraryPool: List<MediaTrack> = emptyList(),
        forVideo: Boolean = current.isVideoItem,
        cookie: String? = null,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): AutoQueueBatch = withContext(Dispatchers.IO) {
        try {
            if (current.isLocal) return@withContext AutoQueueBatch()
            val videoId = current.videoId ?: current.id
            if (videoId.length != 11) return@withContext AutoQueueBatch()

            val existingIds = existingQueue.mapNotNull { it.videoId ?: it.id }.toSet() + videoId

            if (forVideo) {
                val page = fetchRelatedPage(
                    videoId = videoId,
                    continuation = continuation,
                    cookie = cookie,
                    visitorData = visitorData,
                    dataSyncId = dataSyncId
                )
                val selected = page.videos
                    .map { it.toMediaTrack() }
                    .distinctBy { it.videoId ?: it.id }
                    .filter { (it.videoId ?: it.id) !in existingIds }
                    .take(MAX_AUTO_QUEUE_ITEMS)
                Log.d(TAG, "Auto-extended video queue with ${selected.size} tracks for $videoId")
                return@withContext AutoQueueBatch(tracks = selected, continuation = page.continuation)
            }

            var batch = client.fetchRadioBatch(
                videoId = videoId,
                continuation = continuation,
                visitorData = visitorData
            )
            if (!continuation.isNullOrBlank() && batch.tracks.isEmpty()) {
                batch = client.fetchRadioBatch(
                    videoId = videoId,
                    continuation = null,
                    visitorData = visitorData
                )
            }
            if (batch.tracks.isEmpty() && userLibraryPool.isEmpty()) {
                Log.d(TAG, "No related tracks returned for $videoId")
                return@withContext AutoQueueBatch()
            }

            val selected = (filterNewTracks(batch.tracks) + userLibraryPool)
                .distinctBy { it.videoId ?: it.id }
                .filter { (it.videoId ?: it.id) !in existingIds }
                .take(MAX_RADIO_BATCH_ITEMS)
            Log.d(TAG, "Auto-extended radio batch with ${selected.size} tracks for $videoId")
            AutoQueueBatch(tracks = selected, continuation = batch.continuation)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to extend queue: ${e.message}")
            AutoQueueBatch()
        }
    }

    suspend fun extendQueue(
        current: MediaTrack,
        existingQueue: List<MediaTrack> = emptyList(),
        userLibraryPool: List<MediaTrack> = emptyList(),
        forVideo: Boolean = current.isVideoItem,
        cookie: String? = null,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): List<MediaTrack> = extendQueueBatch(
        current = current,
        existingQueue = existingQueue,
        continuation = null,
        userLibraryPool = userLibraryPool,
        forVideo = forVideo,
        cookie = cookie,
        visitorData = visitorData,
        dataSyncId = dataSyncId
    ).tracks
}
