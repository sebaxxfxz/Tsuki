package com.example.tsuki.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.HttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.example.tsuki.playback.audio.AudioOutputPreference
import com.example.tsuki.playback.audio.BluetoothCodecMonitor
import com.example.tsuki.playback.audio.NormalizationAudioGain
import com.example.tsuki.playback.audio.SleepTimerAudioGain
import com.example.tsuki.playback.audio.SpatialDspConfig
import com.example.tsuki.playback.audio.SpatialDspSettings
import com.example.tsuki.R
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.data.recommendation.MusicTasteEngine
import com.example.tsuki.data.recommendation.MusicTasteRepository
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.model.PlayerMode
import com.example.tsuki.network.AudioTrackOption
import com.example.tsuki.network.AudioStreamChoice
import com.example.tsuki.network.QualityOption
import com.example.tsuki.network.ReturnYouTubeDislikeClient
import com.example.tsuki.network.RydVoteData
import com.example.tsuki.network.SponsorBlockClient
import com.example.tsuki.network.StreamResult
import com.example.tsuki.network.VideoStreamSelector
import com.example.tsuki.network.YouTubeExtractor
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.Immutable
import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.lyrics.LyricsHelper
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap


@UnstableApi
class PlayerController(
    internal val context: Context,
    internal val youtubeExtractor: YouTubeExtractor,
    internal val historyManager: WatchHistoryManager,
    internal val sponsorBlockClient: SponsorBlockClient,
    val downloadEngine: DownloadEngine,
    internal val lyricsHelper: LyricsHelper,
    internal val autoQueueHelper: AutoQueueHelper,
    internal val connectivityObserver: com.example.tsuki.util.ConnectivityObserver,
    internal val queuePersistence: com.example.tsuki.data.local.QueuePersistenceManager,
    internal val innerTubeClient: com.example.tsuki.network.TSukiInnerTubeClient,
    internal val musicTasteRepository: MusicTasteRepository,
    internal val authManager: com.example.tsuki.auth.YouTubeAuthManager,
    internal val lyricsDatabase: com.example.tsuki.data.local.LyricsDatabase,
    private val castCoordinator: com.example.tsuki.playback.cast.CastCoordinator
) {

    init {
        activeInstance = this
    }

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    internal val _playbackTick = MutableStateFlow(PlaybackTick())
    val playbackTick: StateFlow<PlaybackTick> = _playbackTick.asStateFlow()
    internal val rydClient = ReturnYouTubeDislikeClient()
    val equalizerHelper: AudioEqualizerHelper get() = AudioEqualizerHelper
    internal val lyricsPreloadManager = com.example.tsuki.lyrics.LyricsPreloadManager(context)
    internal val playerPreferences = com.example.tsuki.data.local.PlayerPreferences(context)
    internal val crossfadeController = CrossfadeController(context)
    val crossfadeVisualState: StateFlow<CrossfadeVisualState>
        get() = crossfadeController.visualState
    internal val meteredNetworkMonitor = com.example.tsuki.network.MeteredNetworkMonitor(context)

    @Volatile internal var preferredLyricsProvider: String = com.example.tsuki.data.local.PlayerPreferences.LYRICS_PROVIDER_AUTO
    @Volatile internal var precacheLyricsEnabled: Boolean = true
    @Volatile internal var autoQueueEnabled: Boolean = true
    internal val dataSaverActive: Boolean
        get() = com.example.tsuki.network.AudioQualityPolicy.isActive()
    internal val isDataSaverEnabled: Boolean
        get() = com.example.tsuki.network.AudioQualityPolicy.isActive()
    @Volatile internal var preferredVideoQuality: String = com.example.tsuki.data.local.PlayerPreferences.VIDEO_QUALITY_AUTO
    @Volatile internal var preferredVideoAudioLang: String = com.example.tsuki.data.local.PlayerPreferences.VIDEO_AUDIO_LANG_ORIGINAL
    @Volatile internal var activeAudioTrackOption: AudioTrackOption? = null
    @Volatile internal var activeQualityOption: QualityOption? = null
    @Volatile internal var lastStreamQualityKey: String = ""
    @Volatile internal var lastAdvertisedAudioBitrate: Int = 0
    internal var autoQueueAttemptedForIndex: Int = -1
    internal var pendingAdvanceAfterExtend: Boolean = false
    internal var radioRefillAttemptedForIndex: Int = -1
    @Volatile internal var isExtendingQueue: Boolean = false
    @Volatile internal var lastWidgetProgressUpdateMs: Long = 0L
    internal var queueSaveJob: Job? = null
    internal var queueRestored = false
    internal var lastQueuePersistAt = 0L


    internal var controllerFuture: ListenableFuture<MediaController>? = null
    internal val _mediaControllerFlow = MutableStateFlow<MediaController?>(null)
    val mediaControllerFlow: StateFlow<MediaController?> = _mediaControllerFlow.asStateFlow()

    var mediaController: MediaController? = null
        private set(value) {
            field = value
            _mediaControllerFlow.value = value
        }

    internal val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    internal var progressJob: Job? = null
    internal var pendingRetryJob: Job? = null
    internal var lyricsJob: Job? = null
    internal var nextTrackPrecacheJob: Job? = null
    internal var playJob: Job? = null
    internal var deferredTrackMetaJob: Job? = null

    internal val urlCache = android.util.LruCache<String, StreamResult>(50)
    internal val urlCacheTimestamps = ConcurrentHashMap<String, Long>()

    internal fun getFreshCachedStream(videoId: String): StreamResult? {
        val item = urlCache.get(videoId) ?: return null
        val ts = urlCacheTimestamps[videoId]
        val expiredByAge = ts != null && System.currentTimeMillis() - ts > 90L * 60L * 1000L
        if (expiredByAge || YouTubeExtractor.isStreamResultStale(item)) {
            removeCachedStream(videoId)
            urlCacheTimestamps.remove(videoId)
            return null
        }
        return item
    }

    internal fun putCachedStream(videoId: String, result: StreamResult) {
        urlCache.put(videoId, result)
        urlCacheTimestamps[videoId] = System.currentTimeMillis()
        if (urlCacheTimestamps.size > urlCache.maxSize()) urlCacheTimestamps.keys.retainAll(urlCache.snapshot().keys)
    }

    internal fun removeCachedStream(videoId: String) {
        urlCache.remove(videoId)
        urlCacheTimestamps.remove(videoId)
    }
    internal val mainHandlerCompat = android.os.Handler(android.os.Looper.getMainLooper())
    internal val retryCountMap = ConcurrentHashMap<String, Int>()
    internal val lastErrorAtMap = ConcurrentHashMap<String, Long>()
    internal val recentlyFailed = LinkedHashSet<String>()
    internal val networkBlockedIds = mutableSetOf<String>()
    @Volatile internal var waitingForNetworkMediaId: String? = null
    @Volatile internal var waitingForNetworkPositionMs: Long = -1L
    @Volatile internal var lastKnownPositionForMediaId: Pair<String, Long>? = null
    internal var lastSeekAtMs: Long = 0L
    internal var lastSponsorSeekAtMs: Long = 0L
    internal var pendingSeekPosition: Long = -1L
    internal var seekEndRecoveryAttempted: Boolean = false
    @Volatile internal var pendingPauseAfterRemoteStart: Boolean = false
    @Volatile internal var musicOnlyMode: Boolean = false
    @Volatile internal var preAppendedKey: String? = null
    internal var preAppendJob: Job? = null
    internal var preExtendedForIndex: Int = -1
    @Volatile internal var lastCrossfadeHandoffTrackId: String? = null
    @Volatile internal var lastCrossfadeHandoffAtMs: Long = 0L
    internal val MAX_RETRY_PER_SONG = 2
    internal val MAX_CONSECUTIVE_NETWORK_SKIPS = 3
    internal var consecutiveErrorSkips = 0
    internal val RADIO_REFILL_THRESHOLD = 3
    internal val RADIO_REFILL_INSERT_COUNT = 4
    internal val BASE_RETRY_MS = 2000L
    internal val MAX_RETRY_DELAY_MS = 15000L
    internal val RECOVERY_GRACE_MS = 120_000L
    internal val AUTO_RESUME_MS = 2L * 60L * 60L * 1000L
    internal val shuffleHistory = java.util.ArrayDeque<Int>()
    internal val playGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    internal val isTrimmingRadioQueue = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile internal var pendingRadioTrimAfterCrossfade: Boolean = false
    internal val endedTransitionGuard = EndedTransitionGuard()
    internal var shuffleIndices: List<Int> = emptyList()
    internal var shufflePointer: Int = -1
    internal var lastPrebufferedId: String? = null


    internal var statsVideoId: String? = null
    internal var statsTitle: String? = null
    internal var statsArtist: String? = null
    internal var statsAlbum: String = ""
    internal var statsArtworkUrl: String? = null
    internal var statsAccumulatedMs: Long = 0L
    internal var statsTotalListenedMs: Long = 0L
    internal var statsDurationMs: Long = 0L
    internal var statsSessionId: String? = null
    internal var statsLastPlayingElapsedMs: Long = 0L
    internal var playRecordedForTrack = false
    internal var skipRecordedForTrack = false

    internal var manualAdvance = false





    internal fun currentAuthTriple(): Triple<String?, String?, String?> {
        val acc = authManager.activeAccount.value
        return Triple(acc?.cookie, acc?.visitorData, acc?.dataSyncId)
    }


    internal var radioJob: Job? = null



    internal val crossfadeHost: CrossfadeController.Host = createCrossfadeHost()
    private val playerListener: Player.Listener = createPlayerListener()

    fun abortCrossfadeForExternalPlayback() {
        crossfadeController.abortHard("external playback")
        crossfadeController.releaseSecondaryIfNotHandingOff()
    }



    fun retryCurrentTrack() = retryCurrentTrackImpl()

    fun onStatsTrackStarted(track: MediaTrack) = onStatsTrackStartedImpl(track)

    fun flushListenTime() = flushListenTimeImpl()

    fun playTrack(track: MediaTrack, playAsVideo: Boolean = track.isVideoItem) {
        playQueue(listOf(track), 0, playAsVideo, isRadio = false)
    }

    fun playFromSharedVideoId(videoId: String, asVideo: Boolean = false) = playFromSharedVideoIdImpl(videoId, asVideo)

    fun startRadio(track: MediaTrack, asVideo: Boolean = false) = startRadioImpl(track, asVideo)

    fun prefetchTracks(tracks: List<MediaTrack>) = prefetchTracksImpl(tracks)

    fun refreshQualities() = refreshQualitiesImpl()

    fun setQuality(label: String) = setQualityImpl(label)

    fun setAudioTrack(option: AudioTrackOption) = setAudioTrackImpl(option)

    fun selectAudioStream(choice: AudioStreamChoice) = selectAudioStreamImpl(choice)

    fun setSleepTimerEndOfSong() = setSleepTimerEndOfSongImpl()

    fun cancelSleepTimer() = cancelSleepTimerImpl()

    fun addSleepTimerMinutes(extraMinutes: Int) = addSleepTimerMinutesImpl(extraMinutes)

    fun setSleepTimer(minutes: Int?) = setSleepTimerImpl(minutes)

    fun setPlaybackSpeed(speed: Float) = setPlaybackSpeedImpl(speed)

    fun setPlaybackPitch(semitones: Int) = setPlaybackPitchImpl(semitones)

    fun setAudioPreset(speed: Float, semitones: Int) = setAudioPresetImpl(speed, semitones)

    fun setPlayerMode(mode: PlayerMode) = setPlayerModeImpl(mode)

    fun syncExternalQueue(tracks: List<MediaTrack>, startIndex: Int) = syncExternalQueueImpl(tracks, startIndex)

    fun persistCurrentQueueSnapshot() = persistCurrentQueueSnapshotImpl()

    fun appendExternalTracks(tracks: List<MediaTrack>) = appendExternalTracksImpl(tracks)

    fun moveQueueItem(from: Int, to: Int) = moveQueueItemImpl(from, to)

    fun removeQueueItem(index: Int): MediaTrack? = removeQueueItemImpl(index)

    fun restoreQueueItem(index: Int, track: MediaTrack) = restoreQueueItemImpl(index, track)

    fun deduplicateQueue(): Int = deduplicateQueueImpl()

    fun addToQueue(track: MediaTrack) = addToQueueImpl(track)

    fun currentAddToQueueBlock(): AddToQueueBlock? = _uiState.value.addToQueueBlock

    fun playNext(track: MediaTrack) = playNextTrackImpl(track)

    fun playWithRadio(track: MediaTrack, playAsVideo: Boolean = track.isVideoItem) = playWithRadioImpl(track, playAsVideo)

    fun shuffleQueue() = shuffleQueueImpl()

    fun clearQueue() = clearQueueImpl()

    fun loadLyricsForTrack(track: MediaTrack, forceRefresh: Boolean = false, userOpenedLyrics: Boolean = false) =
        loadLyricsForTrackImpl(track, forceRefresh, userOpenedLyrics)

    fun ensureLyricsLoadedForVisibleTab() = ensureLyricsLoadedForVisibleTabImpl()

    fun refreshLyrics() = refreshLyricsImpl()

    fun setPreferredLyricsProvider(name: String) = setPreferredLyricsProviderImpl(name)

    private val bitPerfectBypassFlow = com.example.tsuki.playback.audio.BitPerfectMode.state
        .map { it.isBypassingDsp }
        .distinctUntilChanged()

    init {
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ startSession() }, 1200L)
        scope.launch {
            kotlinx.coroutines.flow.combine(
                playerPreferences.audioQuality,
                playerPreferences.dataSaver,
                meteredNetworkMonitor.isMetered
            ) { quality, saver, metered ->
                com.example.tsuki.network.AudioQualityPolicy.effectiveQuality =
                    com.example.tsuki.network.AudioQualityPolicy.computeEffective(quality, saver, metered)
                saver
            }.collect { active ->
                com.example.tsuki.network.AudioQualityPolicy.setDataSaverActive(active)
                if (active) {
                    nextTrackPrecacheJob?.cancel()
                    dropPreAppended()
                    crossfadeController.enabled = false
                    crossfadeController.abortHard("data saver enabled")
                }
                val qualityKey = com.example.tsuki.network.AudioQualityPolicy.effectiveQuality
                val qualityChanged = lastStreamQualityKey.isNotEmpty() && lastStreamQualityKey != qualityKey
                lastStreamQualityKey = qualityKey
                if (qualityChanged) reloadCurrentForQuality()
            }
        }
        scope.launch {
            playerPreferences.defaultVideoQuality.collect { quality ->
                preferredVideoQuality = quality
                if (_uiState.value.currentTrack == null) {
                    _uiState.update { it.copy(selectedQuality = quality) }
                }
            }
        }
        scope.launch {
            playerPreferences.preferredVideoAudioLanguage.collect { lang ->
                preferredVideoAudioLang = lang
            }
        }
        scope.launch {
            connectivityObserver.networkStatus.collect { online ->
                if (!online) return@collect
                val mediaId = waitingForNetworkMediaId ?: return@collect
                val state = _uiState.value
                val idx = state.queueIndex
                val track = state.queue.getOrNull(idx) ?: run { waitingForNetworkMediaId = null; return@collect }
                if (track.id != mediaId && track.videoId != mediaId) {
                    waitingForNetworkMediaId = null
                    return@collect
                }
                waitingForNetworkMediaId = null
                val pos = waitingForNetworkPositionMs.takeIf { it > 2000L } ?: -1L
                waitingForNetworkPositionMs = -1L
                if (state.queue.isNotEmpty()) playQueue(state.queue, idx, state.isVideoMode, isRetry = true, resumePositionMs = pos)
            }
        }
        scope.launch {
            kotlinx.coroutines.flow.combine(
                playerPreferences.crossfadeEnabled,
                playerPreferences.crossfadeDurationSeconds,
                playerPreferences.crossfadeGapless,
                com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow,
                bitPerfectBypassFlow
            ) { enabled, duration, gapless, saver, bypass ->
                val effectiveEnabled = enabled && !saver && !bypass
                crossfadeController.enabled = effectiveEnabled
                crossfadeController.durationMs = (duration * 1000).toLong()
                crossfadeController.gapless = gapless
                if (saver) {
                    crossfadeController.abortHard("data saver enabled")
                } else if (bypass) {
                    crossfadeController.abortHard("bit-perfect enabled")
                } else if (effectiveEnabled && !gapless) {
                    dropPreAppended()
                }
                _uiState.update {
                    it.copy(
                        crossfadeEnabled = effectiveEnabled,
                        crossfadeDurationSeconds = duration
                    )
                }
            }.collect {}
        }
        scope.launch {
            playerPreferences.autoMixEnabled.collect { crossfadeController.autoMixEnabled = it }
        }
        scope.launch {
            playerPreferences.autoMixThreads.collect { com.example.tsuki.playback.automix.NeuralAutoMixEngine.setThreads(it) }
        }
        scope.launch {
            playerPreferences.preferredLyricsProvider.collect { provider ->
                preferredLyricsProvider = provider
                _uiState.update { it.copy(lyricsProvider = provider) }
            }
        }
        scope.launch {
            playerPreferences.precacheLyrics.collect { enabled ->
                precacheLyricsEnabled = enabled
            }
        }
        scope.launch {
            com.example.tsuki.data.local.HomePreferences(context).contentMode.collect { mode ->
                musicOnlyMode = mode == com.example.tsuki.data.local.HomePreferences.CONTENT_MODE_MUSIC_ONLY
            }
        }
        scope.launch {
            playerPreferences.autoQueueEnabled.collect { enabled ->
                autoQueueEnabled = enabled
                _uiState.update { it.copy(autoQueueEnabled = enabled) }
            }
        }
        scope.launch {
            kotlinx.coroutines.flow.combine(
                playerPreferences.playbackSpeed,
                playerPreferences.playbackPitchSemitones,
                bitPerfectBypassFlow
            ) { speed, semitones, bypass -> if (bypass) Pair(1f, 0) else Pair(speed, semitones) }.collect { (speed, semitones) ->
                _uiState.update { it.copy(playbackSpeed = speed, playbackPitchSemitones = semitones) }
                val pitchFactor = Math.pow(2.0, semitones / 12.0).toFloat()
                mediaController?.playbackParameters = androidx.media3.common.PlaybackParameters(speed, pitchFactor)
            }
        }
        scope.launch {
            com.example.tsuki.playback.audio.BitPerfectMode.state.collect { state ->
                _uiState.update { it.copy(bitPerfect = state) }
            }
        }
        scope.launch {
            BluetoothCodecMonitor.info.collect { codec ->
                _uiState.update {
                    it.copy(
                        audioDiagnostics = it.audioDiagnostics.copy(
                            bluetoothCodecLabel = codec?.codecName,
                            bluetoothSampleRateHz = codec?.sampleRateHz ?: 0,
                            bluetoothBitsPerSample = codec?.bitsPerSample ?: 0
                        )
                    )
                }
            }
        }
        scope.launch {
            playerPreferences.skipSilenceEnabled.collect { enabled ->
                _uiState.update { it.copy(skipSilenceEnabled = enabled) }
            }
        }
        scope.launch {
            playerPreferences.loudnessNormalizerLevel.collect { level ->
                _uiState.update { it.copy(loudnessNormalizerLevel = level) }
                AudioEqualizerHelper.disableLegacyLoudness()
                if (level <= 0) {
                    NormalizationAudioGain.gain = 1f
                } else {
                    applyNormalizationForTrack(_uiState.value.currentTrack)
                }
            }
        }
        scope.launch {
            com.example.tsuki.util.AppForegroundState.isInForeground.collect { inFg ->
                if (!inFg) return@collect
                if (mediaController?.isConnected != true || pendingPlayAction != null) {
                    ensureConnected()
                }
                if (!dataSaverActive) {
                    val pending = pendingLyricsTrack
                    val current = _uiState.value.currentTrack
                    if (pending != null && current != null && pending.id == current.id) {
                        pendingLyricsTrack = null
                        loadLyricsForTrack(current)
                    }
                }
                val waitingId = waitingForNetworkMediaId
                if (waitingId != null && connectivityObserver.isCurrentlyOnline()) {
                    val state = _uiState.value
                    val idx = state.queueIndex
                    val track = state.queue.getOrNull(idx)
                    if (track == null || (track.id != waitingId && track.videoId != waitingId)) {
                        waitingForNetworkMediaId = null
                    } else {
                        waitingForNetworkMediaId = null
                        val pos = waitingForNetworkPositionMs.takeIf { it > 2000L } ?: -1L
                        waitingForNetworkPositionMs = -1L
                        if (state.queue.isNotEmpty()) {
                            playQueue(state.queue, idx, state.isVideoMode, isRetry = true, resumePositionMs = pos)
                        }
                    }
                }
            }
        }
        scope.launch {
            _uiState
                .map { s ->
                    val t = s.currentTrack
                    val id = t?.let { it.videoId ?: it.id }.orEmpty()
                    DiscordTrackSignal(
                        trackKey = id,
                        title = t?.title.orEmpty(),
                        artist = t?.artist.orEmpty(),
                        album = t?.album.orEmpty(),
                        artworkUrl = t?.artworkUrl.orEmpty(),
                        isPlaying = s.isPlaying,
                        isBuffering = s.isBuffering
                    )
                }
                .distinctUntilChanged()
                .collect { sig ->
                    val track = _uiState.value.currentTrack
                    val tick = _playbackTick.value
                    val effectiveDuration = if (tick.durationMs > 0L) tick.durationMs else track?.durationMs ?: 0L
                    com.example.tsuki.discord.DiscordPresenceManager.onPlaybackChanged(
                        context = context,
                        track = track,
                        positionMs = tick.positionMs,
                        durationMs = effectiveDuration,
                        isPlaying = sig.isPlaying,
                        isBuffering = sig.isBuffering
                    )
                }
        }
        restoreQueueIfNeeded()
    }


    fun ensureConnected() {
        val mc = mediaController
        if (mc != null) {
            if (mc.isConnected) {
                val pending = pendingPlayAction
                pendingPlayAction = null
                pending?.invoke()
                return
            }
            try { mc.release() } catch (_: Exception) {}
            mediaController = null
        }
        val fut = controllerFuture
        if (fut != null && fut.isDone && !fut.isCancelled) {
            try {
                val c = fut.get()
                if (c != null && c.isConnected) {
                    mediaController = c
                    setupPlayerListener()
                    syncStateFromController(c)
                    if (c.isPlaying || crossfadeController.handingOff) startProgressTracker()
                    val pending = pendingPlayAction
                    pendingPlayAction = null
                    pending?.invoke()
                    return
                }
                try { c?.release() } catch (_: Exception) {}
            } catch (_: Exception) {}
            controllerFuture = null
        }
        if (fut == null || fut.isCancelled || fut.isDone) {
            initMediaController()
        }
    }

    @Volatile internal var pendingPlayAction: (() -> Unit)? = null

    @Volatile internal var sessionStarted = false

    fun startSession() {
        if (sessionStarted) return
        sessionStarted = true
        initMediaController()
    }

    internal fun initMediaController() {
        val sessionToken = SessionToken(context, ComponentName(context, TSukiPlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            if (controllerFuture !== future) {
                try { future.get()?.release() } catch (_: Exception) {}
                return@addListener
            }
            try {
                val c = future.get()
                mediaController = c
                setupPlayerListener()
                if (c != null) syncStateFromController(c)
                if (c?.isPlaying == true || crossfadeController.handingOff) startProgressTracker()
                val pending = pendingPlayAction
                pendingPlayAction = null
                pending?.invoke()
            } catch (e: Exception) {
                Log.e("PlayerController", "Failed to connect MediaController", e)
            }
        }, MoreExecutors.directExecutor())
    }

    internal fun syncStateFromController(mc: MediaController) {
        val item = mc.currentMediaItem
        val isPlaying = mc.isPlaying
        val shuffle = mc.shuffleModeEnabled
        val repeat = mc.repeatMode
        if (item != null) {
            val id = item.mediaId
            val title = item.mediaMetadata.title?.toString().orEmpty()
            val artist = item.mediaMetadata.artist?.toString().orEmpty()
            val artworkUrl = item.mediaMetadata.artworkUri?.toString()
            val q = _uiState.value.queue
            val existing = q.find { it.id == id }
            val track = existing ?: MediaTrack(
                id = id,
                title = title.ifBlank { id },
                artist = artist,
                artworkUrl = artworkUrl,
                videoId = id.takeIf { it.length == 11 }
            )
            val idx = q.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: 0
            _uiState.update {
                it.copy(
                    isPlaying = isPlaying,
                    shuffleEnabled = shuffle,
                    repeatMode = repeat,
                    currentTrack = track,
                    queueIndex = idx
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isPlaying = isPlaying,
                    shuffleEnabled = shuffle,
                    repeatMode = repeat
                )
            }
        }
    }

    internal fun setupPlayerListener() {
        val mc = mediaController ?: return
        mc.removeListener(playerListener)
        mc.addListener(playerListener)
    }


    fun playQueue(tracks: List<MediaTrack>, startIndex: Int = 0, playAsVideo: Boolean? = null, isRetry: Boolean = false, startMuted: Boolean = false, resumePositionMs: Long = -1L, silentSwap: Boolean = false, playWhenReady: Boolean = true, isRadio: Boolean? = null, queueTitle: String? = null) {
        if (tracks.isEmpty()) return
        dropPreAppended()
        var effectiveTracks = tracks
        var effectiveIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val prevState = _uiState.value
        val isSameQueue = tracks === prevState.queue ||
            isRetry ||
            silentSwap ||
            (queueTitle == null && prevState.queue.isNotEmpty() && tracks.size >= prevState.queue.size && tracks.firstOrNull()?.id == prevState.queue.firstOrNull()?.id)
        val resolvedQueueSourceTitle = when {
            queueTitle != null -> queueTitle.trim().takeIf { it.isNotEmpty() }
            isSameQueue -> prevState.queueSourceTitle
            else -> null
        }
        val resolvedQueueSeedTitle = when {
            isSameQueue && !prevState.queueSeedTitle.isNullOrBlank() -> prevState.queueSeedTitle
            else -> effectiveTracks.getOrNull(effectiveIndex)?.title?.takeIf { it.isNotBlank() } ?: effectiveTracks.firstOrNull()?.title
        }
        val resolvedRadio = QueueAutomationPolicy.resolveIsRadioQueue(
            explicitIsRadio = isRadio,
            isSameQueue = tracks === prevState.queue,
            previousIsRadio = prevState.isRadioQueue,
            incomingSize = tracks.size
        )
        val allowInitialTrim = QueueAutomationPolicy.shouldAllowRadioTrim(
            isRadioQueue = resolvedRadio,
            shuffleEnabled = prevState.shuffleEnabled,
            isCrossfadeActive = crossfadeController.isActive
        )
        val initialPruned = if (allowInitialTrim) {
            RadioTrimPolicy.pruneIfNeeded(effectiveTracks, effectiveIndex, resolvedRadio)
        } else {
            RadioTrimPolicy.PrunedQueue(effectiveTracks, effectiveIndex, 0)
        }
        effectiveTracks = initialPruned.queue
        effectiveIndex = initialPruned.queueIndex
        val safeIndex = effectiveIndex
        if (prevState.shuffleEnabled && (shuffleIndices.size != effectiveTracks.size || !shuffleIndices.contains(safeIndex))) {
            rebuildShuffleIndices(effectiveTracks.size, safeIndex)
        } else if (prevState.shuffleEnabled) {
            val ptr = shuffleIndices.indexOf(safeIndex)
            if (ptr >= 0) shufflePointer = ptr
        }
        val currentGen = playGeneration.incrementAndGet()
        endedTransitionGuard.reset()
        playJob?.cancel()
        playJob = null
        if (playWhenReady) {
            TSukiPlaybackService.instance?.beginTrackTransition()
        }
        val track = effectiveTracks[safeIndex]
        val isVideo = if (musicOnlyMode) false else (playAsVideo ?: track.isVideoItem)
        val switchingToDifferentVideo = isVideo && !silentSwap && !isRetry &&
            mediaController?.currentMediaItem?.mediaId != track.id

        if (!isRetry) {
            recentlyFailed.remove(track.id)
            track.videoId?.let { recentlyFailed.remove(it) }
            retryCountMap.remove(track.id)
            track.videoId?.let { retryCountMap.remove(it) }
            networkBlockedIds.remove(track.id)
            track.videoId?.let { networkBlockedIds.remove(it) }
            if (waitingForNetworkMediaId == track.id || waitingForNetworkMediaId == track.videoId) {
                waitingForNetworkMediaId = null
                waitingForNetworkPositionMs = -1L
            }
            pendingRetryJob?.cancel()
            pendingRetryJob = null
            val resolvedRadioSeedId = when {
                isSameQueue -> prevState.radioSeedId
                resolvedRadio -> (track.videoId ?: track.id).takeIf { it.isNotBlank() }?.let { "RDAMVM$it" }
                else -> null
            }
            val resolvedRadioContinuation = if (isSameQueue) prevState.radioContinuation else null
            _uiState.update {
                it.copy(
                    queue = effectiveTracks,
                    queueIndex = safeIndex,
                    queueSourceTitle = resolvedQueueSourceTitle,
                    queueSeedTitle = resolvedQueueSeedTitle,
                    isRadioQueue = resolvedRadio,
                    radioSeedId = resolvedRadioSeedId,
                    radioContinuation = resolvedRadioContinuation,
                    currentTrack = track,
                    playerMode = if (isVideo) PlayerMode.VideoExpanded else PlayerMode.AudioOnly,
                    isPlaying = if (switchingToDifferentVideo) false else it.isPlaying,
                    videoStreamUrl = if (switchingToDifferentVideo) null else it.videoStreamUrl,
                    isBuffering = if (silentSwap) it.isBuffering else true,
                    errorMessage = null,
                    dislikesData = null,
                    sponsorSegments = emptyList()
                )
            }
            scheduleQueueSave()
        }
        if (!isRetry && !startMuted) {
            if (crossfadeController.isActive) crossfadeController.abortHard("new playback requested")
        }

        playJob = scope.launch {
            if (currentGen != playGeneration.get()) return@launch
            if (!isRetry) {
                withContext(Dispatchers.Main.immediate) {
                    if (switchingToDifferentVideo) {
                        mediaController?.stop()
                        mediaController?.clearMediaItems()
                    } else {
                        val preLoadAction = BackgroundTransitionPolicy.resolvePreLoadPlayerAction(
                            isPlaying = mediaController?.isPlaying == true,
                            silentSwap = silentSwap,
                            playWhenReady = playWhenReady
                        )
                        if (preLoadAction == PreLoadPlayerAction.PAUSE) {
                            mediaController?.pause()
                        }
                    }
                    autoQueueAttemptedForIndex = -1
                    radioRefillAttemptedForIndex = -1
                    _uiState.update {
                        it.copy(
                            queue = effectiveTracks,
                            queueIndex = safeIndex,
                            isRadioQueue = resolvedRadio,
                            currentTrack = track,
                            playerMode = if (isVideo) PlayerMode.VideoExpanded else PlayerMode.AudioOnly,
                            isPlaying = if (switchingToDifferentVideo) false else it.isPlaying,
                            videoStreamUrl = if (switchingToDifferentVideo) null else it.videoStreamUrl,
                            isBuffering = if (silentSwap) it.isBuffering else true,
                            errorMessage = null,
                            dislikesData = null,
                            sponsorSegments = emptyList()
                        )
                    }
                    if (!silentSwap) {
                        _playbackTick.value = PlaybackTick()
                seekEndRecoveryAttempted = false
                } else if (resumePositionMs > 0L) {
                    _playbackTick.update { it.copy(positionMs = resumePositionMs) }
                }
                if (progressJob?.isActive != true) startProgressTracker()
                }
                launch(Dispatchers.IO) { historyManager.recordPlayback(track) }
                onStatsTrackStarted(track)
                deferredTrackMetaJob?.cancel()
                val videoIdForMeta = track.videoId ?: track.id
                deferredTrackMetaJob = launch {
                    delay(350L)
                    if (currentGen != playGeneration.get()) return@launch
                    scheduleNextTrackPrecache()
                    launch { maybeRefillRadioQueue(track) }
                    if (!track.isLocal && videoIdForMeta.length == 11 &&
                        !com.example.tsuki.network.AudioQualityPolicy.isActive() &&
                        (com.example.tsuki.util.AppForegroundState.isInForeground.value || _uiState.value.isVideoMode)
                    ) {
                        launch {
                            val segs = sponsorBlockClient.getSkipSegments(videoIdForMeta)
                            if (currentGen == playGeneration.get()) {
                                _uiState.update { st ->
                                    if ((st.currentTrack?.videoId ?: st.currentTrack?.id) == videoIdForMeta) st.copy(sponsorSegments = segs)
                                    else st
                                }
                            }
                        }
                        if (_uiState.value.isVideoMode) {
                            launch {
                                val ryd = rydClient.getDislikes(videoIdForMeta)
                                if (currentGen == playGeneration.get()) {
                                    _uiState.update { st ->
                                        if ((st.currentTrack?.videoId ?: st.currentTrack?.id) == videoIdForMeta) st.copy(dislikesData = ryd)
                                        else st
                                    }
                                }
                            }
                        }
                    }
                    loadLyricsForTrack(track)
                    maybeFillQueueWithRelated(tracks, safeIndex, isVideo)
                }
            } else {
                _uiState.update { it.copy(isBuffering = true) }
            }

            withContext(Dispatchers.Main) {
                if (mediaController?.isConnected != true) ensureConnected()
            }

            val streamUrlToPlay: String?
            var videoUrlResult: String? = null
            var audioUrlResult: String? = null
            var qualityForState: String? = "Auto"
            var channelAvatarResult: String? = null
            var channelIdResult: String? = null
            var uploaderNameResult: String? = null
            var isSelectedVideoOnly: Boolean = true
            var resolvedDetailed: StreamResult? = null

            val videoId = track.videoId ?: track.id
            val isOfflineDownloaded = !track.isLocal && videoId.isNotBlank() && downloadEngine.isDownloaded(videoId)
            val offlineTrack = if (isOfflineDownloaded) {
                downloadEngine.offlineTracks.value.find { (it.videoId ?: it.id) == videoId }
                    ?: downloadEngine.getDownloadedTracks().find { (it.videoId ?: it.id) == videoId }
            } else null

            if (track.isLocal) {
                val raw = track.streamUrl
                streamUrlToPlay = when {
                    raw == null -> null
                    raw.startsWith("content://") || raw.startsWith("file://") || raw.startsWith("http") -> raw
                    else -> try { android.net.Uri.fromFile(java.io.File(raw)).toString() } catch (_: Exception) { raw }
                }
                _uiState.update { it.copy(availableQualities = emptyList(), selectedQuality = "Auto") }
                lastAdvertisedAudioBitrate = 0
            } else if (offlineTrack?.streamUrl != null) {
                streamUrlToPlay = offlineTrack.streamUrl
                _uiState.update { it.copy(availableQualities = emptyList(), selectedQuality = "Auto") }
                lastAdvertisedAudioBitrate = 0
            } else {
                val cached = getFreshCachedStream(videoId)
                val detailed: StreamResult = if (cached != null && !isRetry && (!isVideo || cached.availableQualities.isNotEmpty()) && (cached.availableAudioTracks.isNotEmpty() || cached.availableQualities.isNotEmpty())) {
                    cached
                } else {
                    var attempt = 0
                    var extracted = youtubeExtractor.getStreamUrlsDetailed(videoId)
                    while (
                        extracted.audioUrl == null &&
                        extracted.videoUrl == null &&
                        BackgroundTransitionPolicy.shouldRetryStreamExtraction(
                            attempt = attempt,
                            maxRetries = BackgroundTransitionPolicy.MAX_EXTRACTION_RETRIES,
                            isOnline = connectivityObserver.isCurrentlyOnline(),
                            sameGeneration = currentGen == playGeneration.get()
                        )
                    ) {
                        attempt++
                        removeCachedStream(videoId)
                        com.example.tsuki.network.YouTubeExtractor.evictStreamCache(videoId)
                        delay(800L * attempt)
                        if (currentGen != playGeneration.get()) break
                        extracted = youtubeExtractor.getStreamUrlsDetailed(videoId)
                    }
                    if (extracted.audioUrl != null || extracted.videoUrl != null) putCachedStream(videoId, extracted)
                    extracted
                }
                resolvedDetailed = detailed
                channelAvatarResult = detailed.channelAvatarUrl
                channelIdResult = detailed.channelId
                uploaderNameResult = detailed.uploaderName

                val currentPref = preferredVideoQuality.ifBlank { _uiState.value.selectedQuality ?: "Auto" }
                var option = VideoStreamSelector.selectQualityOption(
                    qualities = detailed.availableQualities,
                    preferredLabel = currentPref,
                    isDataSaver = isDataSaverEnabled,
                    isMetered = meteredNetworkMonitor.isMetered.value
                )
                val chosenAudio = if (isVideo) {
                    VideoStreamSelector.selectAudioTrackOption(detailed.availableAudioTracks, preferredVideoAudioLang)
                } else null
                if (isVideo && chosenAudio != null && !chosenAudio.isOriginal && option != null && !option.isVideoOnly) {
                    option = detailed.availableQualities
                        .filter { it.isVideoOnly }
                        .minByOrNull { kotlin.math.abs(it.height - option.height) }
                        ?: option
                }

                val useProgressiveFallback = isVideo && isRetry &&
                    retryCountMap.getOrDefault(track.id, 0) >= 2 &&
                    !detailed.progressiveVideoUrl.isNullOrBlank()
                val dynamicAudioChoice = detailed.resolveAudioChoiceForPolicy()
                activeQualityOption = option
                activeAudioTrackOption = chosenAudio
                videoUrlResult = if (useProgressiveFallback) detailed.progressiveVideoUrl else (option?.url ?: detailed.videoUrl)
                audioUrlResult = if (isVideo) {
                    if (dataSaverActive && (chosenAudio == null || chosenAudio.isOriginal)) {
                        dynamicAudioChoice?.url ?: chosenAudio?.url ?: detailed.audioUrl
                    } else {
                        chosenAudio?.url ?: detailed.audioUrl
                    }
                } else {
                    dynamicAudioChoice?.url ?: detailed.audioUrl
                }
                isSelectedVideoOnly = if (useProgressiveFallback) false else (option?.isVideoOnly ?: true)
                streamUrlToPlay = if (isVideo && videoUrlResult != null) videoUrlResult else (audioUrlResult ?: detailed.videoUrl)
                val qualitiesForState = detailed.availableQualities
                val audioTracksForState = detailed.availableAudioTracks
                val selectedAudioTrackForState = chosenAudio?.label ?: detailed.selectedAudioTrack ?: "Audio original"
                qualityForState = if (currentPref.equals("Auto", ignoreCase = true)) "Auto" else (option?.label ?: "Auto")
                val concreteQualityForCache = option?.label ?: qualityForState ?: "default"
                lastAdvertisedAudioBitrate = if (isVideo) {
                    chosenAudio?.bitrate?.takeIf { it > 0 } ?: detailed.audioBitrate
                } else {
                    dynamicAudioChoice?.bitrate?.takeIf { it > 0 } ?: detailed.audioBitrate
                }
                val activeAudioCodec = if (isVideo) detailed.audioCodecLabel else (dynamicAudioChoice?.codec ?: detailed.audioCodecLabel)
                _uiState.update {
                    it.copy(
                        availableQualities = qualitiesForState,
                        selectedQuality = qualityForState,
                        availableAudioTracks = audioTracksForState,
                        selectedAudioTrack = selectedAudioTrackForState,
                        availableAudioStreams = detailed.availableAudioStreams,
                        selectedAudioCodec = activeAudioCodec,
                        selectedAudioBitrate = lastAdvertisedAudioBitrate,
                        audioQualityLabel = audioQualityLabelText(lastAdvertisedAudioBitrate, activeAudioCodec)
                    )
                }
            }

            if (streamUrlToPlay != null) {
                if (currentGen != playGeneration.get()) return@launch
                val extras = Bundle().apply {
                    if (isVideo) putBoolean("is_video_stream", true)
                    if (audioUrlResult != null && isVideo && videoUrlResult != null && isSelectedVideoOnly) {
                        putString("audio_stream_url", audioUrlResult)
                        putString("audio_cache_key", buildAudioCacheKey(track.id, activeAudioTrackOption, audioUrlResult))
                    }
                }
                val mergedAudio = extras.containsKey("audio_stream_url")
                val effectiveTitle = if (track.title.isBlank() && !resolvedDetailed?.title.isNullOrBlank()) resolvedDetailed.title.orEmpty() else track.title
                val effectiveArtist = if ((track.artist.isBlank() || track.artist == "YouTube" || track.artist == "YouTube Music") && !uploaderNameResult.isNullOrBlank()) uploaderNameResult else track.artist
                val rawArtwork = if (!dataSaverActive && (track.artworkUrl.isNullOrBlank() || track.artworkUrl?.contains("hqdefault.jpg") == true) && !resolvedDetailed?.thumbnailUrl.isNullOrBlank()) {
                    resolvedDetailed.thumbnailUrl
                } else {
                    track.artworkUrl?.takeIf { it.isNotBlank() } ?: resolvedDetailed?.thumbnailUrl
                }
                val effectiveArtwork = if (dataSaverActive) {
                    com.example.tsuki.ui.components.optimizeListThumbnail(rawArtwork, dataSaver = true) ?: rawArtwork
                } else {
                    rawArtwork
                }
                val effectiveDurationMs = if (track.durationMs <= 0L && (resolvedDetailed?.durationMs ?: 0L) > 0L) resolvedDetailed!!.durationMs else track.durationMs
                val effectiveDurationSec = if (track.durationSeconds <= 0 && effectiveDurationMs > 0L) (effectiveDurationMs / 1000).toInt() else track.durationSeconds

                val metadata = MediaMetadata.Builder()
                    .setTitle(effectiveTitle)
                    .setArtist(effectiveArtist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(effectiveArtwork?.let { Uri.parse(it) })
                    .setExtras(extras)
                    .build()
                val concreteCacheLabel = activeQualityOption?.label ?: qualityForState ?: "default"
                val mediaItem = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(streamUrlToPlay)
                    .setCustomCacheKey(
                        when {
                            mergedAudio -> "${track.id}_${concreteCacheLabel}_vo"
                            isVideo -> "${track.id}_$concreteCacheLabel"
                            else -> com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id)
                        }
                    )
                    .setMediaMetadata(metadata)
                    .build()
                withContext(Dispatchers.Main) {
                    if (currentGen != playGeneration.get()) return@withContext
                    crossfadeController.releaseSecondaryIfNotHandingOff()
                    val mc = mediaController?.takeIf { it.isConnected }
                    if (mc == null) {
                        pendingPlayAction = {
                            playQueue(tracks, startIndex, playAsVideo, isRetry, startMuted, resumePositionMs, silentSwap, playWhenReady)
                        }
                        ensureConnected()
                        return@withContext
                    }
                    mc.run {
                        if (isVideo) {
                            TSukiPlaybackService.instance?.setAudioOffloadImmediate(false)
                        }
                        if (resumePositionMs > 0L) {
                            setMediaItem(mediaItem, resumePositionMs)
                            prepare()
                            if (playWhenReady) play()
                        } else {
                            setMediaItem(mediaItem, true)
                            seekToDefaultPosition()
                            prepare()
                            if (playWhenReady) play()
                        }
                        volume = if (startMuted) 0f else 1f
                    }
                }
                val resolvedTrack = track.copy(
                    title = effectiveTitle,
                    artist = effectiveArtist,
                    artworkUrl = effectiveArtwork,
                    durationMs = effectiveDurationMs,
                    durationSeconds = effectiveDurationSec,
                    streamUrl = streamUrlToPlay,
                    videoStreamUrl = videoUrlResult,
                    audioStreamUrl = audioUrlResult,
                    channelThumbnailUrl = channelAvatarResult ?: track.channelThumbnailUrl,
                    channelId = channelIdResult ?: track.channelId
                )
                updateStatsMetadata(resolvedTrack)
                _uiState.update { state ->
                    val updatedQueue = if (safeIndex in state.queue.indices && state.queue[safeIndex].id == resolvedTrack.id) {
                        state.queue.toMutableList().apply { set(safeIndex, resolvedTrack) }
                    } else state.queue
                    state.copy(
                        isBuffering = mediaController?.playbackState != Player.STATE_READY,
                        videoStreamUrl = videoUrlResult,
                        currentTrack = resolvedTrack,
                        queue = updatedQueue
                    )
                }
                applyNormalizationForTrack(resolvedTrack)
            } else {
                if (currentGen != playGeneration.get()) return@launch
                if (!track.isLocal && !connectivityObserver.isCurrentlyOnline()) {
                    waitingForNetworkMediaId = track.id
                    waitingForNetworkPositionMs = resumePositionMs
                    TSukiPlaybackService.instance?.endTrackTransition()
                    _uiState.update { it.copy(isBuffering = false, isPlaying = false, errorMessage = context.getString(R.string.pc_offline_retry)) }
                } else {
                    _uiState.update { it.copy(isBuffering = false, errorMessage = "No se pudo reproducir la pista.") }
                    delay(1200)
                    if (currentGen != playGeneration.get()) return@launch
                    skipToNextAfterError()
                }
            }
        }
    }


    fun playNext() {
        val state = _uiState.value
        if (state.shuffleEnabled && state.queue.size > 1 && state.repeatMode != Player.REPEAT_MODE_ONE) {
            val candidateIndices = synchronized(shuffleHistory) {
                shuffleHistory.push(state.queueIndex)
                if (shuffleHistory.size > 50) shuffleHistory.removeLast()
                val recentSet = shuffleHistory.take(minOf(state.queue.size / 2, 20)).toSet()
                state.queue.indices.filter { it != state.queueIndex && it !in recentSet }
            }
            val target = if (candidateIndices.isNotEmpty()) {
                candidateIndices.random()
            } else {
                var t = kotlin.random.Random.nextInt(state.queue.size)
                if (t == state.queueIndex) (t + 1) % state.queue.size else t
            }
            manualAdvance = true
            playQueue(state.queue, target, state.isVideoMode)
            return
        }
        if (state.queue.isNotEmpty()) {
            manualAdvance = true
            val nextIndex = if (state.repeatMode == Player.REPEAT_MODE_ONE) state.queueIndex else (state.queueIndex + 1) % state.queue.size
            if (state.repeatMode == Player.REPEAT_MODE_OFF && state.queueIndex == state.queue.lastIndex) {
                if (!extendQueueAtEnd(state, playNow = true)) {
                    _uiState.update { it.copy(isPlaying = false) }
                    mediaController?.pause()
                }
                return
            }
            playQueue(state.queue, nextIndex, state.isVideoMode)
        }
    }

    fun playPrevious() {
        val mc = mediaController?.takeIf { it.isConnected }
        if (mc == null) {
            pendingPlayAction = { playPrevious() }
            ensureConnected()
            return
        }
        val state = _uiState.value
        if (state.queue.isNotEmpty()) {
            if (mc.currentPosition > 3000) {
                mc.seekTo(0)
                return
            }
            manualAdvance = true
            val shuffleTarget = synchronized(shuffleHistory) {
                if (state.shuffleEnabled && shuffleHistory.isNotEmpty()) {
                    shuffleHistory.pop().takeIf { it in state.queue.indices }
                } else null
            }
            if (shuffleTarget != null) {
                playQueue(state.queue, shuffleTarget, state.isVideoMode)
                return
            }
            val prevIndex = if (state.queueIndex - 1 < 0) state.queue.lastIndex else state.queueIndex - 1
            playQueue(state.queue, prevIndex, state.isVideoMode)
        }
    }

    fun togglePlayPause() {
        val mc = mediaController?.takeIf { it.isConnected }
        if (mc == null) {
            pendingPlayAction = { togglePlayPause() }
            ensureConnected()
            return
        }
        pendingPauseAfterRemoteStart = false
        if (mc.isPlaying) {
            TSukiPlaybackService.instance?.onUserManualPause()
            mc.pause()
        } else {
            TSukiPlaybackService.instance?.onUserManualPlay()
            if (mc.mediaItemCount > 0) {
                mc.play()
            } else {
                scope.launch {
                    val recent = historyManager.getRecentTracks(1).firstOrNull()
                    if (recent != null) {
                        playQueue(listOf(recent), 0)
                    }
                }
            }
        }
    }

    fun pause() {
        TSukiPlaybackService.instance?.endTrackTransition()
        val mc = mediaController?.takeIf { it.isConnected } ?: return
        if (mc.isPlaying) {
            TSukiPlaybackService.instance?.onUserManualPause()
            mc.pause()
        }
    }

    fun resume() {
        val mc = mediaController?.takeIf { it.isConnected } ?: return
        if (!mc.isPlaying && mc.mediaItemCount > 0) {
            TSukiPlaybackService.instance?.onUserManualPlay()
            mc.play()
        }
    }

    fun currentPositionNow(): Long =
        mediaController?.currentPosition?.coerceAtLeast(0L)
            ?: _playbackTick.value.positionMs

    fun seekTo(positionMs: Long) {
        if (crossfadeController.isActive && crossfadeController.handingOff) {
            mediaController?.seekTo(positionMs)
            return
        }
        if (crossfadeController.isActive) {
            crossfadeController.cancel("user seek during crossfade", suppressCurrent = false)
        }
        lastSeekAtMs = android.os.SystemClock.uptimeMillis()
        seekEndRecoveryAttempted = false
        val knownDuration = liveDurationMs(mediaController).takeIf { it > 0L }
            ?: _playbackTick.value.durationMs.takeIf { it > 0L }
            ?: _uiState.value.currentTrack?.durationMs?.takeIf { it > 0L }
        val safePosition = clampSeekTargetMs(positionMs, knownDuration)
        pendingSeekPosition = safePosition
        if (knownDuration == null || knownDuration - safePosition > 2_000L) {
            crossfadeController.clearSuppression()
        }
        mediaController?.seekTo(safePosition)
        _playbackTick.value = PlaybackTick(positionMs = safePosition, durationMs = _playbackTick.value.durationMs)
    }


    data class SleepTimerInfo(val endsAtMillis: Long?, val stopAtSongEnd: Boolean, val selectedMinutes: Int? = null)
    internal val _sleepTimerState = MutableStateFlow(SleepTimerInfo(null, false, null))
    internal var sleepTimerJob: Job? = null
    internal var sleepAtSongEnd: Boolean = false
    internal var sleepEndsAtMillis: Long? = null
    val sleepTimerState: StateFlow<SleepTimerInfo> = _sleepTimerState.asStateFlow()


    fun isSleepAtSongEnd(): Boolean = sleepAtSongEnd


    fun setSkipSilenceEnabled(enabled: Boolean) {
        _uiState.update { it.copy(skipSilenceEnabled = enabled) }
        scope.launch { playerPreferences.setSkipSilenceEnabled(enabled) }
    }

    fun setBitPerfectEnabled(enabled: Boolean) {
        scope.launch { playerPreferences.setBitPerfectEnabled(enabled) }
    }

    fun setSpatialDsp(config: SpatialDspConfig) {
        SpatialDspSettings.config = config
        scope.launch { playerPreferences.setSpatialDsp(config) }
    }

    fun setLoudnessNormalizerLevel(level: Int) {
        val clamped = level.coerceIn(0, 3)
        _uiState.update { it.copy(loudnessNormalizerLevel = clamped) }
        AudioEqualizerHelper.disableLegacyLoudness()
        scope.launch { playerPreferences.setLoudnessNormalizerLevel(clamped) }
        if (clamped <= 0) {
            NormalizationAudioGain.gain = 1f
        } else {
            applyNormalizationForTrack(_uiState.value.currentTrack)
        }
    }


    fun toggleVideoMode() { if (musicOnlyMode && !_uiState.value.isVideoMode) return; if (_uiState.value.isVideoMode) setPlayerMode(PlayerMode.AudioOnly) else setPlayerMode(PlayerMode.VideoExpanded) }

    fun toggleShuffle() {
        val newShuffle = !_uiState.value.shuffleEnabled
        mediaController?.shuffleModeEnabled = newShuffle
        _uiState.update { it.copy(shuffleEnabled = newShuffle) }
    }

    fun toggleRepeat() {
        val current = _uiState.value.repeatMode
        val next = when (current) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
        mediaController?.repeatMode = next
        _uiState.update { it.copy(repeatMode = next) }
    }


    val isLoadPending: Boolean
        get() = playJob?.isActive == true || pendingRetryJob?.isActive == true || waitingForNetworkMediaId != null

    fun stopAndClearPlayback() {
        TSukiPlaybackService.instance?.endTrackTransition()
        TSukiPlaybackService.instance?.onUserManualPause()
        playGeneration.incrementAndGet()
        endedTransitionGuard.reset()
        playJob?.cancel()
        playJob = null
        pendingRetryJob?.cancel()
        pendingRetryJob = null
        deferredTrackMetaJob?.cancel()
        deferredTrackMetaJob = null
        radioJob?.cancel()
        radioJob = null
        nextTrackPrecacheJob?.cancel()
        nextTrackPrecacheJob = null
        lyricsJob?.cancel()
        lyricsJob = null
        waitingForNetworkMediaId = null
        waitingForNetworkPositionMs = -1L
        dropPreAppended()
        crossfadeController.cancel("stopAndClear")
        progressJob?.cancel()
        try {
            mediaController?.pause()
            mediaController?.stop()
            mediaController?.clearMediaItems()
        } catch (_: Exception) {}
        _uiState.update { it.copy(queue = emptyList(), queueIndex = 0, currentTrack = null, isPlaying = false, isBuffering = false, isRadioQueue = false) }
        _playbackTick.value = PlaybackTick()
        com.example.tsuki.discord.DiscordPresenceManager.clearAndStop()
        scheduleQueueSave()
    }

    fun release() {
        crossfadeController.cancel("controller released")
        playJob?.cancel()
        progressJob?.cancel()
        pendingRetryJob?.cancel()
        lyricsJob?.cancel()
        queueSaveJob?.cancel()
        flushListenTime()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        scope.cancel()
    }

    @Volatile internal var pendingLyricsTrack: MediaTrack? = null


    fun setAudioQualitySetting(quality: String) {
        scope.launch { playerPreferences.setAudioQuality(quality) }
    }

    fun currentEffectiveQuality(): String = com.example.tsuki.network.AudioQualityPolicy.effectiveQuality


    fun setCrossfadeEnabled(enabled: Boolean) {
        scope.launch { playerPreferences.setCrossfadeEnabled(enabled) }
    }

    fun setCrossfadeDuration(seconds: Float) {
        val rounded = kotlin.math.round(seconds * 2f) / 2f
        scope.launch { playerPreferences.setCrossfadeDuration(rounded) }
    }

    fun postToast(message: String) {
        mainHandlerCompat.post {
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun playQueueInternal(index: Int, positionMs: Long) {
        val s = _uiState.value
        if (index in s.queue.indices) playQueue(s.queue, index, resumePositionMs = positionMs)
    }

    fun setRepeatModeInternal(mode: Int) {
        if (_uiState.value.repeatMode == mode) return
        mediaController?.repeatMode = mode
        _uiState.update { it.copy(repeatMode = mode) }
    }

    fun setShuffleInternal(enabled: Boolean) {
        if (_uiState.value.shuffleEnabled == enabled) return
        mediaController?.shuffleModeEnabled = enabled
        _uiState.update { it.copy(shuffleEnabled = enabled) }
    }

    fun applyCrossfadePreferredAudioDevice(device: android.media.AudioDeviceInfo?) {
        crossfadeController.applyPreferredAudioDevice(device)
    }

    private suspend fun ListenableFuture<SessionResult>.awaitSuccess(): Boolean = suspendCancellableCoroutine { cont ->
        addListener(
            {
                val ok = runCatching { get().resultCode == SessionResult.RESULT_SUCCESS }.getOrDefault(false)
                if (cont.isActive) cont.resumeWith(Result.success(ok))
            },
            MoreExecutors.directExecutor()
        )
    }

    val castState: StateFlow<com.example.tsuki.playback.cast.CastSessionState>
        get() = castCoordinator.state

    fun startCastDiscovery() = castCoordinator.startDiscovery()

    fun stopCastDiscovery() = castCoordinator.stopDiscovery()

    fun setCastVolume(fraction: Float) = castCoordinator.setVolume(fraction)

    suspend fun selectCastDevice(device: com.example.tsuki.playback.cast.CastDevice): Boolean {
        val controller = mediaController?.takeIf { it.isConnected } ?: return false
        val args = Bundle().apply { putString(TSukiPlaybackService.EXTRA_CAST_DEVICE_ID, device.id) }
        val command = SessionCommand(TSukiPlaybackService.COMMAND_CAST_SELECT, Bundle.EMPTY)
        return controller.sendCustomCommand(command, args).awaitSuccess()
    }

    suspend fun disconnectCast(): Boolean {
        val controller = mediaController?.takeIf { it.isConnected } ?: return false
        val command = SessionCommand(TSukiPlaybackService.COMMAND_CAST_DISCONNECT, Bundle.EMPTY)
        return controller.sendCustomCommand(command, Bundle.EMPTY).awaitSuccess()
    }

    suspend fun selectAudioOutput(preference: AudioOutputPreference?): Boolean {
        if (castState.value.activeDevice != null) disconnectCast()
        val controller = mediaController
        if (controller != null) {
            val args = Bundle().apply {
                putBoolean(TSukiPlaybackService.EXTRA_AUDIO_OUTPUT_AUTO, preference == null)
                if (preference != null) {
                    putInt(TSukiPlaybackService.EXTRA_AUDIO_DEVICE_TYPE, preference.deviceType)
                    putString(TSukiPlaybackService.EXTRA_AUDIO_DEVICE_NAME, preference.productName)
                    putString(TSukiPlaybackService.EXTRA_AUDIO_DEVICE_ADDRESS, preference.address)
                }
            }
            val command = SessionCommand(TSukiPlaybackService.COMMAND_SET_AUDIO_OUTPUT, Bundle.EMPTY)
            return controller.sendCustomCommand(command, args).awaitSuccess()
        }
        val service = TSukiPlaybackService.instance
        if (service != null) {
            return withContext(Dispatchers.Main) {
                service.applyAudioOutputPreference(preference, persist = true)
            }
        }
        playerPreferences.setPreferredAudioOutput(preference)
        return true
    }

    fun applyRemoteIndex(index: Int, positionMs: Long, playWhenReady: Boolean) {
        val s = _uiState.value
        if (index !in s.queue.indices) return
        pendingPauseAfterRemoteStart = !playWhenReady
        playQueue(s.queue, index, resumePositionMs = positionMs, playWhenReady = playWhenReady)
    }

    val availableLyricsProviders: List<String>
        get() = listOf(com.example.tsuki.data.local.PlayerPreferences.LYRICS_PROVIDER_AUTO) + lyricsHelper.availableProviderNames

    val audioQualitySetting = playerPreferences.audioQuality
    val dataSaverActiveFlow: StateFlow<Boolean> = com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow

    companion object {
        @Volatile private var activeInstance: PlayerController? = null
        fun peekInstance(): PlayerController? = activeInstance
    }

    private data class DiscordTrackSignal(
        val trackKey: String,
        val title: String,
        val artist: String,
        val album: String,
        val artworkUrl: String,
        val isPlaying: Boolean,
        val isBuffering: Boolean
    )
}
