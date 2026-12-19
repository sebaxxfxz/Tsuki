package com.example.tsuki.playback

import android.content.Context
import android.util.Log
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.video.fetchRelatedPage
import com.example.tsuki.network.video.toMediaTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AutoQueueHelper private constructor(private val client: TSukiInnerTubeClient) {

    companion object {
        private const val TAG = "AutoQueueHelper"
        private const val MAX_AUTO_QUEUE_ITEMS = 15

        @Volatile
        private var instance: AutoQueueHelper? = null

        fun getInstance(context: Context? = null): AutoQueueHelper {
            return instance ?: synchronized(this) {
                instance ?: AutoQueueHelper(TSukiInnerTubeClient.getInstance()).also { instance = it }
            }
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
    ): List<MediaTrack> = withContext(Dispatchers.IO) {
        try {
            if (current.isLocal) return@withContext emptyList()
            val videoId = current.videoId ?: current.id
            if (videoId.length != 11) return@withContext emptyList()

            val existingIds = existingQueue.mapNotNull { it.videoId ?: it.id }.toSet() + videoId

            if (forVideo) {
                val page = fetchRelatedPage(
                    videoId = videoId,
                    continuation = null,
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
                return@withContext selected
            }

            val related = client.fetchRelatedTracks(videoId).orEmpty()
            if (related.isEmpty() && userLibraryPool.isEmpty()) {
                Log.d(TAG, "No related tracks returned for $videoId")
                return@withContext emptyList()
            }

            val selected = (related + userLibraryPool)
                .distinctBy { it.videoId ?: it.id }
                .filter { (it.videoId ?: it.id) !in existingIds }
                .take(MAX_AUTO_QUEUE_ITEMS)
            Log.d(TAG, "Auto-extended queue with ${selected.size} tracks for $videoId")
            selected
        } catch (e: Exception) {
            Log.w(TAG, "Failed to extend queue: ${e.message}")
            emptyList()
        }
    }
}
