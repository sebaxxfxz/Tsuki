package com.example.tsuki.ui.player.shorts

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import com.example.tsuki.data.local.VideoWatchProgressStore
import com.example.tsuki.network.StreamResult
import com.example.tsuki.network.YouTubeExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

@OptIn(UnstableApi::class)
class ShortsPlayerPool(private val context: Context) {

    private val poolScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val progressStore = VideoWatchProgressStore.getInstance(context)
    private val players = Array<ExoPlayer?>(POOL_SIZE) { null }
    private val slotVideoIds = Array<String?>(POOL_SIZE) { null }
    private val slotPageIndices = IntArray(POOL_SIZE) { -1 }

    init {
        val appContext = context.applicationContext
        for (i in 0 until POOL_SIZE) {
            players[i] = ExoPlayer.Builder(appContext).build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                setAudioAttributes(AUDIO_ATTRIBUTES, true)
            }
        }
    }

    fun slotFor(index: Int): Int = Companion.slotFor(index)

    fun getPlayer(index: Int): ExoPlayer {
        val slot = slotFor(index)
        return players[slot] ?: error("Uninitialized player in slot $slot")
    }

    fun getVideoIdForSlot(slot: Int): String? = slotVideoIds.getOrNull(slot)

    suspend fun getStreamUrls(videoId: String, extractor: YouTubeExtractor): StreamResult? {
        streamCache[videoId]?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val res = extractor.getStreamUrlsDetailed(videoId)
                streamCache[videoId] = res
                res
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun prepareAndPlay(
        index: Int,
        videoId: String,
        extractor: YouTubeExtractor,
        playWhenReady: Boolean
    ) {
        val slot = slotFor(index)
        val player = players[slot] ?: return

        if (slotVideoIds[slot] == videoId && slotPageIndices[slot] == index) {
            player.playWhenReady = playWhenReady
            return
        }

        val oldVideoId = slotVideoIds[slot]
        if (oldVideoId != null && oldVideoId != videoId) {
            val oldPos = player.currentPosition
            val oldDur = player.duration
            if (oldPos > 0L && oldDur > 0L) {
                withContext(Dispatchers.IO) {
                    progressStore.saveProgress(oldVideoId, oldPos, oldDur)
                }
            }
        }

        player.playWhenReady = false
        player.stop()
        player.clearMediaItems()
        slotVideoIds[slot] = videoId
        slotPageIndices[slot] = index

        val savedEntry = withContext(Dispatchers.IO) { progressStore.getProgressEntry(videoId) }
        val resumePos = if (savedEntry != null && VideoWatchProgressStore.shouldResume(savedEntry.positionMs, savedEntry.durationMs)) {
            savedEntry.positionMs
        } else {
            0L
        }

        val streamResult = getStreamUrls(videoId, extractor)
        if (slotVideoIds[slot] != videoId || slotPageIndices[slot] != index) return

        if (streamResult != null) {
            applyStreamToPlayer(player, streamResult)
            player.prepare()
            if (resumePos > 0L) {
                player.seekTo(resumePos)
            }
            player.playWhenReady = playWhenReady
        }
    }

    fun preload(index: Int, videoId: String, extractor: YouTubeExtractor) {
        if (com.example.tsuki.network.AudioQualityPolicy.dataSaverActive) return
        val slot = slotFor(index)
        if (slotVideoIds[slot] == videoId && slotPageIndices[slot] == index) return
        poolScope.launch {
            val streamResult = getStreamUrls(videoId, extractor) ?: return@launch
            if (slotVideoIds[slot] == videoId && slotPageIndices[slot] == index) return@launch
            val player = players[slot] ?: return@launch

            val oldVideoId = slotVideoIds[slot]
            if (oldVideoId != null && oldVideoId != videoId) {
                val oldPos = player.currentPosition
                val oldDur = player.duration
                if (oldPos > 0L && oldDur > 0L) {
                    withContext(Dispatchers.IO) {
                        progressStore.saveProgress(oldVideoId, oldPos, oldDur)
                    }
                }
            }

            player.playWhenReady = false
            player.stop()
            player.clearMediaItems()
            slotVideoIds[slot] = videoId
            slotPageIndices[slot] = index

            val savedEntry = withContext(Dispatchers.IO) { progressStore.getProgressEntry(videoId) }
            val resumePos = if (savedEntry != null && VideoWatchProgressStore.shouldResume(savedEntry.positionMs, savedEntry.durationMs)) {
                savedEntry.positionMs
            } else {
                0L
            }

            applyStreamToPlayer(player, streamResult)
            player.prepare()
            if (resumePos > 0L) {
                player.seekTo(resumePos)
            }
            player.playWhenReady = false
        }
    }

    private fun applyStreamToPlayer(player: ExoPlayer, streamResult: StreamResult) {
        val appContext = context.applicationContext
        if (com.example.tsuki.network.AudioQualityPolicy.isActive()) {
            val chosen = com.example.tsuki.network.VideoStreamSelector.selectQualityOption(
                qualities = streamResult.availableQualities,
                preferredLabel = "Auto",
                isDataSaver = true,
                isMetered = false
            )
            val policyAudioUrl = streamResult.resolveAudioChoiceForPolicy()?.url ?: streamResult.audioUrl
            if (chosen != null) {
                if (!chosen.isVideoOnly) {
                    player.setMediaItem(MediaItem.fromUri(chosen.url))
                } else if (policyAudioUrl != null) {
                    val dataSourceFactory = DefaultDataSource.Factory(
                        appContext,
                        com.example.tsuki.playback.YouTubeHttpDataSource.Factory()
                    )
                    val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                        .createMediaSource(MediaItem.fromUri(chosen.url))
                    val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                        .createMediaSource(MediaItem.fromUri(policyAudioUrl))
                    player.setMediaSource(MergingMediaSource(videoSource, audioSource))
                } else {
                    player.setMediaItem(MediaItem.fromUri(chosen.url))
                }
                return
            }
            val fallbackVideo = streamResult.videoUrl
            if (fallbackVideo != null && policyAudioUrl != null) {
                val dataSourceFactory = DefaultDataSource.Factory(
                    appContext,
                    com.example.tsuki.playback.YouTubeHttpDataSource.Factory()
                )
                val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(fallbackVideo))
                val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(policyAudioUrl))
                player.setMediaSource(MergingMediaSource(videoSource, audioSource))
                return
            }
        }

        val progressiveUrl = streamResult.progressiveVideoUrl
        val videoUrl = streamResult.videoUrl
        val audioUrl = streamResult.audioUrl

        if (progressiveUrl != null) {
            player.setMediaItem(MediaItem.fromUri(progressiveUrl))
        } else if (videoUrl != null && audioUrl != null) {
            val dataSourceFactory = DefaultDataSource.Factory(
                appContext,
                com.example.tsuki.playback.YouTubeHttpDataSource.Factory()
            )
            val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(videoUrl))
            val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(audioUrl))
            val mergedSource = MergingMediaSource(videoSource, audioSource)
            player.setMediaSource(mergedSource)
        } else if (videoUrl != null || audioUrl != null) {
            val fallback = videoUrl ?: audioUrl!!
            player.setMediaItem(MediaItem.fromUri(fallback))
        }
    }

    fun attachPlayerView(index: Int, playerView: PlayerView) {
        val player = getPlayer(index)
        if (playerView.player !== player) {
            playerView.player = player
        }
    }

    fun detachPlayerView(playerView: PlayerView) {
        playerView.player = null
    }

    fun pause(index: Int) {
        val slot = slotFor(index)
        val player = players[slot] ?: return
        player.playWhenReady = false
        saveSlotProgress(slot)
    }

    fun play(index: Int) {
        val slot = slotFor(index)
        players[slot]?.playWhenReady = true
    }

    fun pauseAll() {
        for (i in 0 until POOL_SIZE) {
            val player = players[i] ?: continue
            player.playWhenReady = false
            saveSlotProgress(i)
        }
    }

    private fun persistProgressAsync(videoId: String, pos: Long, dur: Long) {
        if (pos > 0L && dur > 0L) {
            persistenceScope.launch {
                runCatching { progressStore.saveProgress(videoId, pos, dur) }
            }
        }
    }

    fun saveSlotProgress(slot: Int) {
        val player = players[slot] ?: return
        val videoId = slotVideoIds[slot] ?: return
        persistProgressAsync(videoId, player.currentPosition, player.duration)
    }

    fun saveProgress(index: Int, expectedVideoId: String) {
        val slot = slotFor(index)
        if (slotVideoIds[slot] == expectedVideoId && slotPageIndices[slot] == index) {
            saveSlotProgress(slot)
        }
    }

    fun release() {
        for (i in 0 until POOL_SIZE) {
            val player = players[i] ?: continue
            val videoId = slotVideoIds[i]
            if (videoId != null) {
                persistProgressAsync(videoId, player.currentPosition, player.duration)
            }
            player.release()
            players[i] = null
            slotVideoIds[i] = null
            slotPageIndices[i] = -1
        }
        poolScope.cancel()
    }

    companion object {
        const val POOL_SIZE = 3
        private val AUDIO_ATTRIBUTES = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
        private val streamCache = ConcurrentHashMap<String, StreamResult>()

        fun slotFor(index: Int): Int = ((index % POOL_SIZE) + POOL_SIZE) % POOL_SIZE

        fun clearCache() {
            streamCache.clear()
        }
    }
}
