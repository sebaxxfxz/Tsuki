package com.example.tsuki.ui.player.shorts

import android.content.Context
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.ui.PlayerView
import com.example.tsuki.data.local.VideoWatchProgressStore
import com.example.tsuki.network.StreamResult
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.playback.YouTubeHttpDataSource
import com.example.tsuki.playback.YouTubeLoadErrorHandlingPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
class ShortsPlayerPool(private val context: Context) {

    private val poolScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val progressStore = com.example.tsuki.di.koinGet<VideoWatchProgressStore>()
    private val players = Array<ExoPlayer?>(POOL_SIZE) { null }
    private val slotVideoIds = Array<String?>(POOL_SIZE) { null }
    private val slotPageIndices = IntArray(POOL_SIZE) { -1 }
    private val slotGenerations = IntArray(POOL_SIZE) { 0 }
    private val preloadJobs = Array<Job?>(POOL_SIZE) { null }
    private val slotExtractors = Array<YouTubeExtractor?>(POOL_SIZE) { null }
    private val slotRetriedVideoIds = Array<String?>(POOL_SIZE) { null }
    @Volatile private var isPausedByLifecycle = false

    private val mediaSourceFactory: ProgressiveMediaSource.Factory by lazy {
        val dataSourceFactory = DefaultDataSource.Factory(
            context.applicationContext,
            YouTubeHttpDataSource.Factory()
        )
        ProgressiveMediaSource.Factory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(YouTubeLoadErrorHandlingPolicy())
    }

    init {
        val appContext = context.applicationContext
        for (i in 0 until POOL_SIZE) {
            val loadControl = DefaultLoadControl.Builder()
                .setAllocator(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE))
                .setBufferDurationsMs(2_500, 8_000, 500, 1_000)
                .setTargetBufferBytes(8 * 1024 * 1024)
                .setBackBuffer(1_000, false)
                .setPrioritizeTimeOverSizeThresholds(false)
                .build()
            val renderersFactory = DefaultRenderersFactory(appContext)
                .setEnableDecoderFallback(true)
            val slotIdx = i
            players[i] = ExoPlayer.Builder(appContext, renderersFactory)
                .setLoadControl(loadControl)
                .build().apply {
                    repeatMode = Player.REPEAT_MODE_ONE
                    setAudioAttributes(AUDIO_ATTRIBUTES, true)
                    addListener(object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            handleSlotError(slotIdx)
                        }
                    })
                }
        }
    }

    private fun handleSlotError(slot: Int) {
        val videoId = slotVideoIds[slot] ?: return
        val pageIndex = slotPageIndices[slot]
        val extractor = slotExtractors[slot] ?: return
        if (slotRetriedVideoIds[slot] == videoId) return
        slotRetriedVideoIds[slot] = videoId
        evictStream(videoId)
        YouTubeExtractor.evictStreamCache(videoId)
        val expectedGen = slotGenerations[slot]
        val player = players[slot] ?: return
        val wasWantPlay = player.playWhenReady && !isPausedByLifecycle
        poolScope.launch {
            if (slotGenerations[slot] != expectedGen || slotVideoIds[slot] != videoId) return@launch
            val refreshed = getStreamUrls(videoId, extractor, forceRefresh = true) ?: return@launch
            if (slotGenerations[slot] != expectedGen || slotVideoIds[slot] != videoId) return@launch
            val p = players[slot] ?: return@launch
            applyStreamToPlayer(p, refreshed)
            p.prepare()
            p.playWhenReady = wasWantPlay && !isPausedByLifecycle
        }
    }

    fun slotFor(index: Int): Int = Companion.slotFor(index)

    fun getPlayer(index: Int): ExoPlayer {
        val slot = slotFor(index)
        return players[slot] ?: error("Uninitialized player in slot $slot")
    }

    fun getVideoIdForSlot(slot: Int): String? = slotVideoIds.getOrNull(slot)

    fun onLifecycleResumed() {
        isPausedByLifecycle = false
    }

    suspend fun getStreamUrls(
        videoId: String,
        extractor: YouTubeExtractor,
        forceRefresh: Boolean = false
    ): StreamResult? {
        if (!forceRefresh) {
            val cached = synchronized(streamCacheLock) { streamCache.get(videoId) }
            if (cached != null &&
                System.currentTimeMillis() - cached.first < STREAM_CACHE_TTL_MS &&
                !YouTubeExtractor.isStreamResultStale(cached.second)
            ) {
                return cached.second
            }
        }
        return withContext(Dispatchers.IO) {
            try {
                val res = extractor.getStreamUrlsDetailed(videoId)
                if (res.audioUrl != null || res.videoUrl != null || res.progressiveVideoUrl != null) {
                    synchronized(streamCacheLock) {
                        streamCache.put(videoId, System.currentTimeMillis() to res)
                    }
                    res
                } else {
                    null
                }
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
    ): Boolean {
        val slot = slotFor(index)
        val player = players[slot] ?: return false
        slotExtractors[slot] = extractor

        if (slotVideoIds[slot] == videoId && slotPageIndices[slot] == index && player.mediaItemCount > 0) {
            player.playWhenReady = playWhenReady && !isPausedByLifecycle
            return true
        }

        preloadJobs[slot]?.cancel()
        preloadJobs[slot] = null
        val gen = ++slotGenerations[slot]
        slotRetriedVideoIds[slot] = null

        val oldVideoId = slotVideoIds[slot]
        if (oldVideoId != null && oldVideoId != videoId) {
            val oldPos = player.currentPosition
            val oldDur = player.duration
            if (oldPos > 0L && oldDur > 0L) {
                persistProgressAsync(oldVideoId, oldPos, oldDur)
            }
        }

        player.playWhenReady = false
        player.stop()
        player.clearMediaItems()
        slotVideoIds[slot] = videoId
        slotPageIndices[slot] = index

        val savedEntry = withContext(Dispatchers.IO) { progressStore.getProgressEntry(videoId) }
        if (slotGenerations[slot] != gen || slotVideoIds[slot] != videoId || slotPageIndices[slot] != index) {
            return false
        }
        val resumePos = if (savedEntry != null && VideoWatchProgressStore.shouldResume(savedEntry.positionMs, savedEntry.durationMs)) {
            savedEntry.positionMs
        } else {
            0L
        }

        val streamResult = getStreamUrls(videoId, extractor)
        if (slotGenerations[slot] != gen || slotVideoIds[slot] != videoId || slotPageIndices[slot] != index) {
            return false
        }

        if (streamResult != null) {
            applyStreamToPlayer(player, streamResult)
            player.prepare()
            if (resumePos > 0L) {
                player.seekTo(resumePos)
            }
            player.playWhenReady = playWhenReady && !isPausedByLifecycle
            return true
        }
        return false
    }

    fun preload(index: Int, videoId: String, extractor: YouTubeExtractor) {
        if (com.example.tsuki.network.AudioQualityPolicy.dataSaverActive) return
        val slot = slotFor(index)
        if (slotVideoIds[slot] == videoId && slotPageIndices[slot] == index) return
        val expectedGen = slotGenerations[slot]
        preloadJobs[slot]?.cancel()
        preloadJobs[slot] = poolScope.launch {
            val streamResult = getStreamUrls(videoId, extractor) ?: return@launch
            if (slotGenerations[slot] != expectedGen) return@launch
            if (slotVideoIds[slot] == videoId && slotPageIndices[slot] == index) return@launch
            val player = players[slot] ?: return@launch
            if (player.isPlaying) return@launch

            val oldVideoId = slotVideoIds[slot]
            if (oldVideoId != null && oldVideoId != videoId) {
                val oldPos = player.currentPosition
                val oldDur = player.duration
                if (oldPos > 0L && oldDur > 0L) {
                    persistProgressAsync(oldVideoId, oldPos, oldDur)
                }
            }

            player.playWhenReady = false
            player.stop()
            player.clearMediaItems()
            slotVideoIds[slot] = videoId
            slotPageIndices[slot] = index
            slotExtractors[slot] = extractor
            slotRetriedVideoIds[slot] = null

            val savedEntry = withContext(Dispatchers.IO) { progressStore.getProgressEntry(videoId) }
            if (slotGenerations[slot] != expectedGen || slotVideoIds[slot] != videoId || slotPageIndices[slot] != index) {
                return@launch
            }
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

    private fun isActiveNetworkMetered(): Boolean = runCatching {
        context.getSystemService(android.net.ConnectivityManager::class.java)?.isActiveNetworkMetered == true
    }.getOrDefault(false)

    private fun applyStreamToPlayer(player: ExoPlayer, streamResult: StreamResult) {
        val isDataSaver = com.example.tsuki.network.AudioQualityPolicy.isActive()
        val isMetered = isActiveNetworkMetered()
        if (isDataSaver || isMetered) {
            val chosen = com.example.tsuki.network.VideoStreamSelector.selectQualityOption(
                qualities = streamResult.availableQualities,
                preferredLabel = "Auto",
                isDataSaver = isDataSaver,
                isMetered = isMetered
            )
            val policyAudioUrl = streamResult.resolveAudioChoiceForPolicy()?.url ?: streamResult.audioUrl
            if (chosen != null) {
                if (!chosen.isVideoOnly) {
                    player.setMediaSource(mediaSourceFactory.createMediaSource(MediaItem.fromUri(chosen.url)))
                } else if (policyAudioUrl != null) {
                    val videoSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(chosen.url))
                    val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(policyAudioUrl))
                    player.setMediaSource(MergingMediaSource(true, true, videoSource, audioSource))
                } else {
                    player.setMediaSource(mediaSourceFactory.createMediaSource(MediaItem.fromUri(chosen.url)))
                }
                return
            }
            val fallbackVideo = streamResult.videoUrl
            if (fallbackVideo != null && policyAudioUrl != null) {
                val videoSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(fallbackVideo))
                val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(policyAudioUrl))
                player.setMediaSource(MergingMediaSource(true, true, videoSource, audioSource))
                return
            }
        }

        val progressiveUrl = streamResult.progressiveVideoUrl
        val videoUrl = streamResult.videoUrl
        val audioUrl = streamResult.audioUrl

        if (progressiveUrl != null) {
            player.setMediaSource(mediaSourceFactory.createMediaSource(MediaItem.fromUri(progressiveUrl)))
        } else if (videoUrl != null && audioUrl != null) {
            val videoSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(videoUrl))
            val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(audioUrl))
            player.setMediaSource(MergingMediaSource(true, true, videoSource, audioSource))
        } else if (videoUrl != null || audioUrl != null) {
            val fallback = videoUrl ?: audioUrl!!
            player.setMediaSource(mediaSourceFactory.createMediaSource(MediaItem.fromUri(fallback)))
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
        if (isPausedByLifecycle) return
        val slot = slotFor(index)
        players[slot]?.playWhenReady = true
    }

    fun pauseAll() {
        isPausedByLifecycle = true
        for (i in 0 until POOL_SIZE) {
            preloadJobs[i]?.cancel()
            preloadJobs[i] = null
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
        isPausedByLifecycle = true
        for (i in 0 until POOL_SIZE) {
            preloadJobs[i]?.cancel()
            preloadJobs[i] = null
            val player = players[i] ?: continue
            val videoId = slotVideoIds[i]
            if (videoId != null) {
                persistProgressAsync(videoId, player.currentPosition, player.duration)
            }
            player.release()
            players[i] = null
            slotVideoIds[i] = null
            slotPageIndices[i] = -1
            slotExtractors[i] = null
            slotRetriedVideoIds[i] = null
        }
        poolScope.cancel()
    }

    companion object {
        const val POOL_SIZE = 3
        private const val STREAM_CACHE_TTL_MS = 30L * 60L * 1000L
        private val AUDIO_ATTRIBUTES = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
        private val streamCacheLock = Any()
        private val streamCache = LruCache<String, Pair<Long, StreamResult>>(60)

        fun slotFor(index: Int): Int = ((index % POOL_SIZE) + POOL_SIZE) % POOL_SIZE

        fun evictStream(videoId: String) {
            synchronized(streamCacheLock) {
                streamCache.remove(videoId)
            }
        }

        fun clearCache() {
            synchronized(streamCacheLock) {
                streamCache.evictAll()
            }
        }
    }
}
