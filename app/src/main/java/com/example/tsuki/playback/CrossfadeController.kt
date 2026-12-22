package com.example.tsuki.playback

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import com.example.tsuki.domain.model.MediaTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min

sealed interface CrossfadeVisualState {
    data object Idle : CrossfadeVisualState
    data class Armed(
        val outgoingTrack: MediaTrack?,
        val incomingTrack: MediaTrack,
        val durationMs: Long
    ) : CrossfadeVisualState
    data class Mixing(
        val outgoingTrack: MediaTrack?,
        val incomingTrack: MediaTrack,
        val audioProgress: Float,
        val durationMs: Long,
        val mixStartedElapsedMs: Long,
        val generation: Long
    ) : CrossfadeVisualState
}

@UnstableApi
class CrossfadeController(private val context: Context) {

    interface Host {
        val mediaController: MediaController?
        fun crossfadeNextTrack(): MediaTrack?
        fun crossfadeCurrentTrack(): MediaTrack? = null
        suspend fun resolveAudioUrl(track: MediaTrack): String?
        fun loadNextOnPrimarySilently(track: MediaTrack, startPositionMs: Long = 0L)
        fun onCrossfadeStarting() {}
        fun onCrossfadeHandoff(secondary: ExoPlayer, track: MediaTrack): Boolean = false
        fun onCrossfadeAborted(primaryEnded: Boolean) {}
    }

    companion object {
        private const val TAG = "CrossfadeController"
        private const val READY_TIMEOUT_MS = 6_000L
        private const val HANDOFF_DURATION_MS = 100L
        private const val HANDOFF_FRAME_MS = 10L
        private const val MIN_TRACK_TAIL_MS = 1_500L
    }

    @Volatile var enabled: Boolean = false
    @Volatile var durationMs: Long = 5_000L
    @Volatile var gapless: Boolean = false

    private var job: Job? = null
    private var secondary: ExoPlayer? = null
    private var secondaryListener: Player.Listener? = null
    @Volatile var isActive: Boolean = false
        private set
    @Volatile var startedAtUptimeMs: Long = 0L
        private set
    @Volatile var fadeLoopStarted: Boolean = false
        private set
    private var suppressedMediaId: String? = null
    @Volatile var handingOff: Boolean = false
        private set
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val _visualState = MutableStateFlow<CrossfadeVisualState>(CrossfadeVisualState.Idle)
    val visualState: StateFlow<CrossfadeVisualState> = _visualState.asStateFlow()
    private var mixGeneration = 0L

    fun getSecondaryPosition(): Long? = secondary?.currentPosition
    private var hostRef: Host? = null


    fun maybeStart(host: Host, scope: CoroutineScope, position: Long, duration: Long, isVideo: Boolean) {
        if (isActive || !enabled || isVideo || duration <= 0L) return
        val primary = host.mediaController ?: return
        if (!primary.isPlaying) return

        val remaining = duration - position
        val lookaheadMs = durationMs + PREPARE_AHEAD_MS
        if (remaining > lookaheadMs) return
        if (remaining < MIN_TRACK_TAIL_MS) return

        val mediaId = primary.currentMediaItem?.mediaId
        if (mediaId == suppressedMediaId) return
        val next = host.crossfadeNextTrack() ?: return
        if (gapless) {
            val currentAlbum = primary.currentMediaItem?.mediaMetadata?.albumTitle?.toString()
            if (!currentAlbum.isNullOrBlank() && currentAlbum == next.album) return
        }

        isActive = true
        startedAtUptimeMs = SystemClock.uptimeMillis()
        fadeLoopStarted = false
        hostRef = host
        _visualState.value = CrossfadeVisualState.Armed(
            outgoingTrack = host.crossfadeCurrentTrack(),
            incomingTrack = next,
            durationMs = durationMs
        )
        host.onCrossfadeStarting()
        job = scope.launch {
            runCrossfade(host, next)
        }
    }

    fun abortHard(reason: String, notifyPrimaryEnded: Boolean = true) {
        job?.cancel()
        job = null
        isActive = false
        fadeLoopStarted = false
        handingOff = false
        _visualState.value = CrossfadeVisualState.Idle
        hostRef?.let { h ->
            mainHandler.post {
                val ended = runCatching {
                    val c = h.mediaController
                    c?.volume = 1f
                    c?.playbackState == Player.STATE_ENDED
                }.getOrDefault(false)
                cleanupSecondary()
                if (ended && notifyPrimaryEnded) h.onCrossfadeAborted(primaryEnded = true)
            }
        }
        Log.d(TAG, "abortHard: $reason")
    }

    fun clearSuppression() {
        suppressedMediaId = null
    }

    fun onPrimaryPaused() {
        if (isActive && !handingOff) cancel("primary paused")
    }

    fun cancel(reason: String, suppressCurrent: Boolean = true) {
        job?.cancel()
        job = null
        val wasActive = isActive
        isActive = false
        fadeLoopStarted = false
        handingOff = false
        _visualState.value = CrossfadeVisualState.Idle
        val host = hostRef
        mainHandler.post {
            val ended = runCatching {
                val c = host?.mediaController
                c?.volume = 1f
                c?.playbackState == Player.STATE_ENDED
            }.getOrDefault(false)
            cleanupSecondary()
            if (ended) host?.onCrossfadeAborted(primaryEnded = true)
        }
        val shouldSuppress = suppressCurrent &&
            reason != "seek" &&
            reason != "user seek during crossfade" &&
            reason != "sought back before window"
        if (wasActive && shouldSuppress) {
            host?.mediaController?.currentMediaItem?.mediaId?.let { suppressedMediaId = it }
            Log.d(TAG, "Crossfade aborted: $reason")
        } else if (wasActive) {
            Log.d(TAG, "Crossfade cancelled without suppression: $reason")
        }
    }

    private suspend fun runCrossfade(host: Host, next: MediaTrack) {
        try {
            val url = host.resolveAudioUrl(next) ?: throw Exception("Failed to resolve audio URL for next track")

            val primary = host.mediaController ?: throw Exception("Primary MediaController unavailable")
            val secondaryPlayer = withContext(Dispatchers.Main) {
                createSecondaryPlayer(host, url, next)
            }
            secondary = secondaryPlayer

            val readyAt = SystemClock.elapsedRealtime()
            while (SystemClock.elapsedRealtime() - readyAt < READY_TIMEOUT_MS) {
                if (secondaryPlayer.playbackState == Player.STATE_READY) break
                if (secondaryPlayer.playerError != null) throw Exception("Secondary player error during preparation")
                delay(40)
            }
            if (secondaryPlayer.playbackState != Player.STATE_READY) {
                throw Exception("Secondary player not ready within timeout")
            }

            val lookaheadMs = durationMs + PREPARE_AHEAD_MS
            while (true) {
                val primaryPos = primary.currentPosition
                val primaryDur = primary.duration
                if (primaryDur <= 0L) break
                val remainingMs = primaryDur - primaryPos - END_GUARD_MS
                if (remainingMs > lookaheadMs + 8_000L) {
                    cleanupSecondary()
                    isActive = false
                    fadeLoopStarted = false
                    _visualState.value = CrossfadeVisualState.Idle
                    Log.d(TAG, "Crossfade deferred: user sought back before lookahead window")
                    return
                }
                if (remainingMs <= durationMs) break
                if (primary.playbackState == Player.STATE_ENDED) break
                if (!primary.isPlaying) {
                    if (!primary.playWhenReady) throw Exception("Primary paused while waiting for fade window")
                }
                delay(30)
            }

            fadeLoopStarted = true

            withContext(Dispatchers.Main) {
                secondaryPlayer.play()
            }

            val outgoingTrack = host.crossfadeCurrentTrack()
            val fadeStartTime = SystemClock.elapsedRealtime()
            val primaryDuration = primary.duration
            val initialPos = primary.currentPosition
            var lastPrimaryPos = initialPos
            val actualFadeMs = min(durationMs, (primaryDuration - initialPos - END_GUARD_MS).coerceAtLeast(MIN_TRACK_TAIL_MS))
            val generation = ++mixGeneration
            _visualState.value = CrossfadeVisualState.Mixing(
                outgoingTrack = outgoingTrack,
                incomingTrack = next,
                audioProgress = 0f,
                durationMs = actualFadeMs,
                mixStartedElapsedMs = fadeStartTime,
                generation = generation
            )

            while (true) {
                val elapsed = SystemClock.elapsedRealtime() - fadeStartTime
                val progress = (elapsed.toFloat() / actualFadeMs).coerceIn(0f, 1f)
                val gains = equalPowerGains(progress)
                withContext(Dispatchers.Main) {
                    primary.volume = gains.outgoing.coerceIn(0f, 1f)
                    secondaryPlayer.volume = gains.incoming.coerceIn(0f, 1f)
                }

                if (progress >= 1f) break

                if (!primary.isPlaying) {
                    if (primary.playbackState == Player.STATE_ENDED || (primaryDuration > 0L && lastPrimaryPos >= primaryDuration - 1500L)) {
                        withContext(Dispatchers.Main) {
                            primary.volume = 0f
                            secondaryPlayer.volume = 1f
                        }
                        break
                    }
                    if (!primary.playWhenReady) throw Exception("Primary stopped playing during fade")
                }
                val currentPrimaryPos = primary.currentPosition
                if (currentPrimaryPos < lastPrimaryPos - 1_500L || currentPrimaryPos > lastPrimaryPos + 4_000L) {
                    throw Exception("Seek detected during fade")
                }
                lastPrimaryPos = currentPrimaryPos

                delay(FRAME_MS)
            }

            withContext(Dispatchers.Main) {
                primary.volume = 0f
                secondaryPlayer.volume = 1f
                handingOff = true
            }

            var swapped = false
            try {
                swapped = withContext(Dispatchers.Main) {
                    secondaryListener?.let { secondaryPlayer.removeListener(it) }
                    val didSwap = host.onCrossfadeHandoff(secondaryPlayer, next)
                    if (didSwap) {
                        secondaryListener = null
                    } else {
                        secondaryListener?.let { secondaryPlayer.addListener(it) }
                    }
                    didSwap
                }
                if (swapped) {
                    secondary = null
                    AudioEqualizerHelper.releaseSecondaryAudioEffects()
                    withContext(Dispatchers.Main) {
                        primary.volume = 1f
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        primary.pause()
                    }
                    val secPosAtHandoff = secondaryPlayer.currentPosition
                    host.loadNextOnPrimarySilently(next, secPosAtHandoff)

                    val handoffStart = SystemClock.elapsedRealtime()
                    while (SystemClock.elapsedRealtime() - handoffStart < READY_TIMEOUT_MS) {
                        val isReady = primary.playbackState == Player.STATE_READY &&
                            primary.currentMediaItem?.mediaId == next.id
                        if (isReady) break
                        delay(50)
                    }

                    val primaryReady = primary.playbackState == Player.STATE_READY &&
                        primary.currentMediaItem?.mediaId == next.id

                    if (primaryReady) {
                        val secPos = secondaryPlayer.currentPosition
                        val primPos = primary.currentPosition
                        if (needsCorrectiveCrossfadeSeek(primPos, secPos)) {
                            withContext(Dispatchers.Main) {
                                primary.volume = 0f
                                primary.seekTo(secPos)
                                primary.play()
                            }
                            val posAfterSeek = secPos
                            val deadline = SystemClock.elapsedRealtime() + 1_500L
                            while (SystemClock.elapsedRealtime() < deadline) {
                                if (hasPlaybackPositionAdvanced(posAfterSeek, primary.currentPosition)) {
                                    break
                                }
                                delay(10)
                            }
                        } else {
                            withContext(Dispatchers.Main) {
                                primary.play()
                            }
                        }

                        val microStart = SystemClock.elapsedRealtime()
                        while (true) {
                            val p = ((SystemClock.elapsedRealtime() - microStart).toFloat() / HANDOFF_DURATION_MS).coerceIn(0f, 1f)
                            withContext(Dispatchers.Main) {
                                primary.volume = p
                                secondaryPlayer.volume = 1f - p
                            }
                            if (p >= 1f) break
                            delay(HANDOFF_FRAME_MS)
                        }

                        withContext(Dispatchers.Main) {
                            primary.volume = 1f
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            val secPos = secondaryPlayer.currentPosition
                            if (secPos > 0L) {
                                primary.seekTo(secPos)
                            }
                            primary.volume = 1f
                            primary.play()
                        }
                    }
                }
            } finally {
                handingOff = false
            }

            if (!swapped) {
                withContext(Dispatchers.Main) {
                    AudioEqualizerHelper.releaseSecondaryAudioEffects()
                    secondaryPlayer.stop()
                    secondaryPlayer.release()
                }
                secondary = null
            }
            fadeLoopStarted = false
            isActive = false
            _visualState.value = CrossfadeVisualState.Idle
            suppressedMediaId = null
            Log.d(TAG, "Crossfade handoff succeeded smoothly")
        } catch (e: kotlinx.coroutines.CancellationException) {
            fadeLoopStarted = false
            isActive = false
            handingOff = false
            _visualState.value = CrossfadeVisualState.Idle
            mainHandler.post {
                runCatching {
                    val c = host.mediaController
                    c?.volume = 1f
                }
                cleanupSecondary()
            }
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Crossfade aborted or failed: ${e.message}")
            fadeLoopStarted = false
            isActive = false
            handingOff = false
            _visualState.value = CrossfadeVisualState.Idle
            mainHandler.post {
                val ended = runCatching {
                    val c = host.mediaController
                    c?.volume = 1f
                    c?.playbackState == Player.STATE_ENDED
                }.getOrDefault(false)
                cleanupSecondary()
                if (ended) {
                    host.onCrossfadeAborted(primaryEnded = true)
                }
            }
        }
    }

    fun releaseSecondaryNow() {
        job?.cancel()
        job = null
        isActive = false
        handingOff = false
        _visualState.value = CrossfadeVisualState.Idle
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            cleanupSecondary()
        } else {
            mainHandler.post { cleanupSecondary() }
        }
    }

    fun releaseSecondaryIfNotHandingOff() {
        if (handingOff) return
        releaseSecondaryNow()
    }

    fun applyPreferredAudioDevice(device: android.media.AudioDeviceInfo?) {
        val player = secondary ?: return
        mainHandler.post {
            runCatching { player.setPreferredAudioDevice(device) }
        }
    }

    private fun cleanupSecondary() {
        val player = secondary ?: return
        secondary = null
        val listener = secondaryListener
        secondaryListener = null
        AudioEqualizerHelper.releaseSecondaryAudioEffects()
        mainHandler.post {
            runCatching {
                listener?.let { player.removeListener(it) }
                player.stop()
                player.release()
            }
        }
    }

    private fun createSecondaryPlayer(
        host: Host,
        url: String,
        track: MediaTrack
    ): ExoPlayer {
        val primary = host.mediaController
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 45_000, 500, 1_500)
            .build()
        val audioAttributes = androidx.media3.common.AudioAttributes.Builder()
            .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(androidx.media3.common.C.USAGE_MEDIA)
            .build()
        val httpDataSourceFactory = YouTubeHttpDataSource.Factory()
        val cache = PlayerCacheProvider.get(context)
        val cacheDataSourceFactory = androidx.media3.datasource.cache.CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(
                androidx.media3.datasource.DefaultDataSource.Factory(context, httpDataSourceFactory)
            )
            .setFlags(androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val mediaSourceFactory = TSukiPlaybackService.createMergedMediaSourceFactory(cacheDataSourceFactory)
        val renderersFactory = object : androidx.media3.exoplayer.DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): androidx.media3.exoplayer.audio.AudioSink {
                return androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessorChain(
                        com.example.tsuki.playback.audio.SafeAudioProcessorChain(
                            arrayOf(
                                com.example.tsuki.playback.audio.SleepFadeAudioProcessor(),
                                com.example.tsuki.playback.audio.NormalizationAudioProcessor()
                            )
                        )
                    )
                    .build()
            }
        }
        val player = ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(androidx.media3.common.C.WAKE_MODE_LOCAL)
            .setLoadControl(loadControl)
            .setSeekBackIncrementMs(5000)
            .setSeekForwardIncrementMs(5000)
            .build()
        TSukiPlaybackService.instance?.currentPreferredAudioDevice?.let { device ->
            runCatching { player.setPreferredAudioDevice(device) }
        }
        player.volume = 0f
        if (primary != null) {
            player.playbackParameters = primary.playbackParameters
        }
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (isActive) cancel("secondary player error: ${error.errorCodeName}")
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioEqualizerHelper.initSecondaryAudioEffects(audioSessionId)
            }
        }
        secondaryListener = listener
        player.addListener(listener)
        val metadataBuilder = androidx.media3.common.MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
        track.artworkUrl?.takeIf { it.isNotBlank() }?.let { urlStr ->
            metadataBuilder.setArtworkUri(android.net.Uri.parse(urlStr))
        }
        val item = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(url)
            .setCustomCacheKey(com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id))
            .setMediaMetadata(metadataBuilder.build())
            .build()
        player.setMediaItem(item)
        player.prepare()
        AudioEqualizerHelper.initSecondaryAudioEffects(player.audioSessionId)
        return player
    }
}
