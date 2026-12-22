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
import com.example.tsuki.playback.audio.NormalizationAudioGain
import com.example.tsuki.playback.audio.SleepTimerAudioGain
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

@Immutable
data class PlayerUiState(
    val currentTrack: MediaTrack? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val errorMessage: String? = null,
    val playerMode: PlayerMode = PlayerMode.MiniPlayer,
    val videoStreamUrl: String? = null,
    val queue: List<MediaTrack> = emptyList(),
    val queueIndex: Int = 0,
    val queueSourceTitle: String? = null,
    val queueSeedTitle: String? = null,
    val isRadioQueue: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val dislikesData: RydVoteData? = null,
    val sponsorSegments: List<Pair<Long, Long>> = emptyList(),
    val availableQualities: List<QualityOption> = emptyList(),
    val selectedQuality: String = "Auto",
    val availableAudioTracks: List<AudioTrackOption> = emptyList(),
    val selectedAudioTrack: String? = null,
    val availableAudioStreams: List<AudioStreamChoice> = emptyList(),
    val selectedAudioCodec: String? = null,
    val selectedAudioBitrate: Int = 0,
    val lyrics: List<LyricsEntry> = emptyList(),
    val isLyricsLoading: Boolean = false,
    val lyricsRaw: String? = null,
    val sleepTimerActive: Boolean = false,
    val sleepTimerRemainingMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val playbackPitchSemitones: Int = 0,
    val skipSilenceEnabled: Boolean = false,
    val loudnessNormalizerLevel: Int = 0,
    val audioQualityLabel: String? = null,
    val crossfadeEnabled: Boolean = false,
    val crossfadeDurationSeconds: Float = 5f,
    val lyricsProvider: String = "Auto"
) {
    val isVideoMode: Boolean get() = playerMode is PlayerMode.VideoExpanded
}

@Immutable
data class PlaybackTick(val positionMs: Long = 0L, val durationMs: Long = 0L)

@UnstableApi
class PlayerController private constructor(private val context: Context) {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _playbackTick = MutableStateFlow(PlaybackTick())
    val playbackTick: StateFlow<PlaybackTick> = _playbackTick.asStateFlow()
    private val youtubeExtractor = YouTubeExtractor(context)
    private val historyManager = WatchHistoryManager.getInstance(context)
    private val sponsorBlockClient = SponsorBlockClient.getInstance()
    private val rydClient = ReturnYouTubeDislikeClient()
    val equalizerHelper: AudioEqualizerHelper get() = AudioEqualizerHelper
    val downloadEngine = DownloadEngine.getInstance(context)
    private val lyricsHelper = LyricsHelper.getInstance(context)
    private val lyricsPreloadManager = com.example.tsuki.lyrics.LyricsPreloadManager(context)
    private val playerPreferences = com.example.tsuki.data.local.PlayerPreferences(context)
    private val crossfadeController = CrossfadeController(context)
    val crossfadeVisualState: StateFlow<CrossfadeVisualState>
        get() = crossfadeController.visualState
    private val autoQueueHelper = AutoQueueHelper.getInstance(context)
    private val meteredNetworkMonitor = com.example.tsuki.network.MeteredNetworkMonitor(context)
    private val connectivityObserver = com.example.tsuki.util.ConnectivityObserver.getInstance(context)

    @Volatile private var preferredLyricsProvider: String = com.example.tsuki.data.local.PlayerPreferences.LYRICS_PROVIDER_AUTO
    @Volatile private var precacheLyricsEnabled: Boolean = true
    @Volatile private var autoQueueEnabled: Boolean = true
    @Volatile private var recoSourceMode: String = com.example.tsuki.data.local.PlayerPreferences.RECO_SOURCE_MIXED
    private val dataSaverActive: Boolean
        get() = com.example.tsuki.network.AudioQualityPolicy.isActive()
    private val isDataSaverEnabled: Boolean
        get() = com.example.tsuki.network.AudioQualityPolicy.isActive()
    @Volatile private var preferredVideoQuality: String = com.example.tsuki.data.local.PlayerPreferences.VIDEO_QUALITY_AUTO
    @Volatile private var preferredVideoAudioLang: String = com.example.tsuki.data.local.PlayerPreferences.VIDEO_AUDIO_LANG_ORIGINAL
    @Volatile private var activeAudioTrackOption: AudioTrackOption? = null
    @Volatile private var activeQualityOption: QualityOption? = null
    @Volatile private var lastStreamQualityKey: String = ""
    @Volatile private var lastAdvertisedAudioBitrate: Int = 0
    private var autoQueueAttemptedForIndex: Int = -1
    private var pendingAdvanceAfterExtend: Boolean = false
    private var radioRefillAttemptedForIndex: Int = -1
    @Volatile private var isExtendingQueue: Boolean = false
    @Volatile private var lastWidgetProgressUpdateMs: Long = 0L
    private val queuePersistence = com.example.tsuki.data.local.QueuePersistenceManager.getInstance(context)
    private var queueSaveJob: Job? = null
    private var queueRestored = false
    private var lastQueuePersistAt = 0L

    private val crossfadeHost = object : CrossfadeController.Host {
        override val mediaController: MediaController?
            get() = this@PlayerController.mediaController

        override fun crossfadeNextTrack(): MediaTrack? {
            if (sleepAtSongEnd) return null
            val state = _uiState.value
            if (state.queue.isEmpty() || state.queue.size < 2) return null
            val nextIndex = if (state.shuffleEnabled) {
                if (shuffleIndices.isNotEmpty() && shufflePointer in shuffleIndices.indices) {
                    val nextPtr = (shufflePointer + 1) % shuffleIndices.size
                    shuffleIndices[nextPtr]
                } else {
                    val candidateIndices = state.queue.indices.filter { it != state.queueIndex }
                    if (candidateIndices.isNotEmpty()) candidateIndices.random() else (state.queueIndex + 1) % state.queue.size
                }
            } else if (state.repeatMode == Player.REPEAT_MODE_ONE) {
                return null
            } else {
                val sequential = state.queueIndex + 1
                if (state.repeatMode == Player.REPEAT_MODE_OFF && sequential >= state.queue.size) return null
                sequential % state.queue.size
            }
            val next = state.queue.getOrNull(nextIndex) ?: return null
            if (crossfadeController.gapless) {
                val current = state.queue.getOrNull(state.queueIndex)
                if (current != null && current.album.isNotBlank() && current.album == next.album) return null
            }
            return next
        }

        override suspend fun resolveAudioUrl(track: MediaTrack): String? {
            if (track.isLocal) {
                val raw = track.streamUrl ?: return null
                return when {
                    raw.startsWith("content://") || raw.startsWith("file://") || raw.startsWith("http") -> raw
                    else -> try { android.net.Uri.fromFile(java.io.File(raw)).toString() } catch (_: Exception) { raw }
                }
            }
            val videoId = track.videoId ?: track.id
            if (videoId.isNotBlank() && downloadEngine.isDownloaded(videoId)) {
                val offline = downloadEngine.offlineTracks.value.find { (it.videoId ?: it.id) == videoId }
                    ?: downloadEngine.getDownloadedTracks().find { (it.videoId ?: it.id) == videoId }
                if (offline?.streamUrl != null) return offline.streamUrl
            }
            if (videoId.length != 11) return null
            val cached = getFreshCachedStream(videoId)
            val detailed = cached ?: youtubeExtractor.getStreamUrlsDetailed(videoId)?.also {
                if (it.audioUrl != null || it.videoUrl != null) putCachedStream(videoId, it)
            } ?: return null
            return detailed.resolveAudioChoiceForPolicy()?.url ?: detailed.audioUrl ?: detailed.videoUrl
        }

        override fun crossfadeCurrentTrack(): MediaTrack? = _uiState.value.currentTrack

        override fun onCrossfadeStarting() {
            dropPreAppended()
        }

        override fun onCrossfadeHandoff(secondary: ExoPlayer, track: MediaTrack): Boolean {
            val service = TSukiPlaybackService.instance ?: return false
            lastCrossfadeHandoffTrackId = track.id
            lastCrossfadeHandoffAtMs = android.os.SystemClock.elapsedRealtime()
            preAppendedKey = null
            preAppendJob?.cancel()
            preAppendJob = null
            preExtendedForIndex = -1
            autoQueueAttemptedForIndex = -1
            service.swapPlayer(secondary)
            val q = _uiState.value.queue
            val idx = q.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: _uiState.value.queueIndex
            if (_uiState.value.shuffleEnabled && shuffleIndices.isNotEmpty()) {
                val ptr = shuffleIndices.indexOf(idx)
                if (ptr >= 0) shufflePointer = ptr
            }
            _playbackTick.value = PlaybackTick(
                positionMs = secondary.currentPosition.coerceAtLeast(0L),
                durationMs = secondary.duration.coerceAtLeast(0L)
            )
            _uiState.update {
                it.copy(
                    currentTrack = track,
                    queueIndex = idx.coerceAtLeast(0),
                    isPlaying = true,
                    sponsorSegments = emptyList(),
                    dislikesData = null
                )
            }
            loadLyricsForTrack(track)
            scope.launch(Dispatchers.IO) { historyManager.recordPlayback(track) }
            onStatsTrackStarted(track)
            scheduleNextTrackPrecache()
            applyNormalizationForTrack(track)
            val handoffVid = track.videoId ?: track.id
            if (!track.isLocal && handoffVid.length == 11 &&
                !com.example.tsuki.network.AudioQualityPolicy.isActive() &&
                (com.example.tsuki.util.AppForegroundState.isInForeground.value || _uiState.value.isVideoMode)
            ) {
                scope.launch {
                    val segs = sponsorBlockClient.getSkipSegments(handoffVid)
                    if (_uiState.value.currentTrack?.id == track.id) {
                        _uiState.update { it.copy(sponsorSegments = segs) }
                    }
                }
            }
            return true
        }

        override fun loadNextOnPrimarySilently(track: MediaTrack, startPositionMs: Long) {
            val state = _uiState.value
            val nextIndex = state.queue.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: return
            playQueue(
                tracks = state.queue,
                startIndex = nextIndex,
                playAsVideo = false,
                startMuted = true,
                resumePositionMs = startPositionMs,
                silentSwap = true
            )
        }

        override fun onCrossfadeAborted(primaryEnded: Boolean) {
            if (primaryEnded) {
                mainHandlerCompat.post {
                    if (!crossfadeController.isActive &&
                        !crossfadeController.handingOff &&
                        mediaController?.playbackState == Player.STATE_ENDED
                    ) {
                        val endedId = mediaController?.currentMediaItem?.mediaId ?: _uiState.value.currentTrack?.id
                        if (endedTransitionGuard.tryClaim(playGeneration.get(), endedId)) {
                            playNext()
                        }
                    }
                }
            }
        }
    }

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val _mediaControllerFlow = MutableStateFlow<MediaController?>(null)
    val mediaControllerFlow: StateFlow<MediaController?> = _mediaControllerFlow.asStateFlow()

    var mediaController: MediaController? = null
        private set(value) {
            field = value
            _mediaControllerFlow.value = value
        }

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var progressJob: Job? = null
    private var pendingRetryJob: Job? = null
    private var lyricsJob: Job? = null
    private var nextTrackPrecacheJob: Job? = null
    private var playJob: Job? = null
    private var deferredTrackMetaJob: Job? = null

    private val urlCache = android.util.LruCache<String, StreamResult>(50)
    private val urlCacheTimestamps = ConcurrentHashMap<String, Long>()

    private fun getFreshCachedStream(videoId: String): StreamResult? {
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

    private fun putCachedStream(videoId: String, result: StreamResult) {
        urlCache.put(videoId, result)
        urlCacheTimestamps[videoId] = System.currentTimeMillis()
    }

    private fun removeCachedStream(videoId: String) {
        urlCache.remove(videoId)
        urlCacheTimestamps.remove(videoId)
    }
    private val mainHandlerCompat = android.os.Handler(android.os.Looper.getMainLooper())
    private val retryCountMap = ConcurrentHashMap<String, Int>()
    private val lastErrorAtMap = ConcurrentHashMap<String, Long>()
    private val recentlyFailed = LinkedHashSet<String>()
    private val networkBlockedIds = mutableSetOf<String>()
    @Volatile private var waitingForNetworkMediaId: String? = null
    @Volatile private var waitingForNetworkPositionMs: Long = -1L
    @Volatile private var lastKnownPositionForMediaId: Pair<String, Long>? = null
    private var lastSeekAtMs: Long = 0L
    private var lastSponsorSeekAtMs: Long = 0L
    private var pendingSeekPosition: Long = -1L
    private var seekEndRecoveryAttempted: Boolean = false
    @Volatile private var pendingPauseAfterRemoteStart: Boolean = false
    @Volatile private var musicOnlyMode: Boolean = false
    @Volatile private var preAppendedKey: String? = null
    private var preAppendJob: Job? = null
    private var preExtendedForIndex: Int = -1
    @Volatile private var lastCrossfadeHandoffTrackId: String? = null
    @Volatile private var lastCrossfadeHandoffAtMs: Long = 0L
    private val MAX_RETRY_PER_SONG = 2
    private val RADIO_REFILL_THRESHOLD = 3
    private val RADIO_REFILL_INSERT_COUNT = 4
    private val BASE_RETRY_MS = 2000L
    private val MAX_RETRY_DELAY_MS = 15000L
    private val RECOVERY_GRACE_MS = 120_000L
    private val AUTO_RESUME_MS = 2L * 60L * 60L * 1000L
    private val shuffleHistory = java.util.ArrayDeque<Int>()
    private val playGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    private val endedTransitionGuard = EndedTransitionGuard()
    private var shuffleIndices: List<Int> = emptyList()
    private var shufflePointer: Int = -1
    private var lastPrebufferedId: String? = null

    private fun rebuildShuffleIndices(queueSize: Int, currentIndex: Int) {
        if (queueSize <= 1) {
            shuffleIndices = if (queueSize == 1) listOf(0) else emptyList()
            shufflePointer = 0
            return
        }
        val others = (0 until queueSize).filter { it != currentIndex }.shuffled()
        shuffleIndices = listOf(currentIndex) + others
        shufflePointer = 0
    }

    private fun pruneRadioQueue(state: PlayerUiState): PlayerUiState {
        if (!state.isRadioQueue || state.queue.size <= 120) return state
        val excessHistory = state.queueIndex - 100
        if (excessHistory <= 0) return state
        val prunedQueue = state.queue.drop(excessHistory)
        val prunedIndex = state.queueIndex - excessHistory
        return state.copy(queue = prunedQueue, queueIndex = prunedIndex)
    }

    private fun applyNormalizationForTrack(track: MediaTrack?) {
        if (track == null || _uiState.value.loudnessNormalizerLevel <= 0) {
            NormalizationAudioGain.gain = 1f
            return
        }
        val videoId = track.videoId ?: track.id
        if (videoId.isBlank() || track.isLocal) {
            NormalizationAudioGain.gain = 1f
            return
        }
        val client = com.example.tsuki.network.TSukiInnerTubeClient.getInstance()
        val cachedDb = client.getCachedLoudnessDb(videoId)
        if (cachedDb != null) {
            NormalizationAudioGain.gain = NormalizationAudioGain.calculateFactor(cachedDb)
        } else if (com.example.tsuki.network.AudioQualityPolicy.isActive()) {
            NormalizationAudioGain.gain = 1f
        } else {
            scope.launch(Dispatchers.IO) {
                val cfg = client.fetchPlayerAudioConfig(videoId)
                val factor = NormalizationAudioGain.calculateFactor(cfg?.loudnessDb)
                withContext(Dispatchers.Main) {
                    if (_uiState.value.currentTrack?.id == track.id && _uiState.value.loudnessNormalizerLevel > 0) {
                        NormalizationAudioGain.gain = factor
                    }
                }
            }
        }
    }

    fun abortCrossfadeForExternalPlayback() {
        crossfadeController.abortHard("external playback")
        crossfadeController.releaseSecondaryIfNotHandingOff()
    }

    private fun maybePrebufferNextTrack(posMs: Long, durMs: Long) {
        if (dataSaverActive) return
        if (preAppendedKey != null) return
        if (durMs <= 0L) return
        val remaining = durMs - posMs
        if (remaining !in 1..15_000L) return
        val state = _uiState.value
        if (state.isVideoMode) return
        val targetIndex = computeAdvanceIndex(state) ?: return
        val next = state.queue.getOrNull(targetIndex) ?: return
        if (next.isLocal) return
        val nextVid = next.videoId ?: next.id
        if (nextVid.length != 11) return
        if (lastPrebufferedId == nextVid) return
        lastPrebufferedId = nextVid
        val pref = state.selectedQuality ?: "Auto"
        scope.launch(Dispatchers.IO) {
            runCatching { NextTrackPrecacher.precache(context, next, youtubeExtractor, pref) }
        }
    }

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
                com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow
            ) { enabled, duration, gapless, saver ->
                val effectiveEnabled = enabled && !saver
                crossfadeController.enabled = effectiveEnabled
                crossfadeController.durationMs = (duration * 1000).toLong()
                crossfadeController.gapless = gapless
                if (saver) {
                    crossfadeController.abortHard("data saver enabled")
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
            }
        }
        scope.launch {
            playerPreferences.recoSource.collect { mode ->
                recoSourceMode = mode
            }
        }
        scope.launch {
            kotlinx.coroutines.flow.combine(
                playerPreferences.playbackSpeed,
                playerPreferences.playbackPitchSemitones
            ) { speed, semitones -> Pair(speed, semitones) }.collect { (speed, semitones) ->
                _uiState.update { it.copy(playbackSpeed = speed, playbackPitchSemitones = semitones) }
                val pitchFactor = Math.pow(2.0, semitones / 12.0).toFloat()
                mediaController?.playbackParameters = androidx.media3.common.PlaybackParameters(speed, pitchFactor)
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

    @Volatile private var pendingPlayAction: (() -> Unit)? = null

    @Volatile private var sessionStarted = false

    fun startSession() {
        if (sessionStarted) return
        sessionStarted = true
        initMediaController()
    }

    private fun initMediaController() {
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

    private fun syncStateFromController(mc: MediaController) {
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

    private fun setupPlayerListener() {
        val mc = mediaController ?: return
        mc.removeListener(playerListener)
        mc.addListener(playerListener)
    }

    private val playerListener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _uiState.update { it.copy(isPlaying = isPlaying) }
                if (isPlaying) {
                    statsLastPlayingElapsedMs = android.os.SystemClock.elapsedRealtime()
                    startProgressTracker()
                } else {
                    captureLivePlayingDelta()
                    statsLastPlayingElapsedMs = 0L
                    flushListenTime()
                    if (!crossfadeController.handingOff) {
                        progressJob?.cancel()
                        progressJob = null
                        val qs = _uiState.value
                        if (qs.queue.isNotEmpty()) {
                            val pos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: 0L
                            scope.launch(Dispatchers.IO) {
                                runCatching { queuePersistence.save(qs.queue, qs.queueIndex, pos, false) }
                            }
                        }
                    }
                }
                if (!isPlaying && crossfadeController.isActive && mediaController?.playbackState != Player.STATE_ENDED) {
                    crossfadeController.onPrimaryPaused()
                }
                if (isPlaying && pendingPauseAfterRemoteStart) {
                    pendingPauseAfterRemoteStart = false
                    mediaController?.pause()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val isBuffering = playbackState == Player.STATE_BUFFERING
                val duration = mediaController?.duration?.coerceAtLeast(0L) ?: 0L
                _uiState.update {
                    it.copy(
                        isBuffering = isBuffering,
                        errorMessage = if (playbackState == Player.STATE_READY) null else it.errorMessage
                    )
                }
                if (duration > 0L && _playbackTick.value.durationMs != duration) {
                    _playbackTick.update { it.copy(durationMs = duration) }
                }
                if (duration > 0L && statsDurationMs <= 0L) {
                    statsDurationMs = duration
                }
                if (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING) {
                    endedTransitionGuard.reset()
                }
                if (playbackState == Player.STATE_READY) {
                    mediaController?.currentMediaItem?.mediaId?.let { id ->
                        val lastErr = lastErrorAtMap[id] ?: 0L
                        if (System.currentTimeMillis() - lastErr > RECOVERY_GRACE_MS) {
                            retryCountMap.remove(id)
                            recentlyFailed.remove(id)
                            networkBlockedIds.remove(id)
                            lastErrorAtMap.remove(id)
                        }
                    }
                }
                if (playbackState == Player.STATE_ENDED) {
                    val knownDur = liveDurationMs(mediaController).takeIf { it > 0L }
                        ?: _playbackTick.value.durationMs.takeIf { it > 0L }
                        ?: _uiState.value.currentTrack?.durationMs ?: 0L
                    val recoveryPos = computePrematureSeekEndRecoveryMs(
                        msSinceUserSeek = android.os.SystemClock.uptimeMillis() - lastSeekAtMs,
                        alreadyRecovered = seekEndRecoveryAttempted,
                        knownDurationMs = knownDur,
                        pendingSeekMs = pendingSeekPosition
                    )
                    if (recoveryPos != null && !crossfadeController.isActive && !crossfadeController.handingOff) {
                        seekEndRecoveryAttempted = true
                        pendingSeekPosition = recoveryPos
                        mediaController?.seekTo(recoveryPos)
                        mediaController?.play()
                        _playbackTick.value = PlaybackTick(positionMs = recoveryPos, durationMs = knownDur)
                        return
                    }
                    val repeat = _uiState.value.repeatMode
                    if (sleepAtSongEnd) {
                        sleepAtSongEnd = false
                        mediaController?.pause()
                        _sleepTimerState.value = SleepTimerInfo(null, false)
                        _uiState.update { it.copy(sleepTimerActive = false, sleepTimerRemainingMs = 0L) }
                    } else if (repeat == Player.REPEAT_MODE_ONE) {
                        mediaController?.seekTo(0)
                        mediaController?.play()
                    } else {
                        val endedId = mediaController?.currentMediaItem?.mediaId ?: _uiState.value.currentTrack?.id
                        if (!crossfadeController.isActive && !crossfadeController.handingOff) {
                            if (endedTransitionGuard.tryClaim(playGeneration.get(), endedId)) {
                                playNext()
                            }
                        } else if (crossfadeController.isActive && !crossfadeController.handingOff && !crossfadeController.fadeLoopStarted) {
                            val claimed = endedTransitionGuard.tryClaim(playGeneration.get(), endedId)
                            crossfadeController.abortHard(
                                reason = "primary ended before fade started",
                                notifyPrimaryEnded = BackgroundTransitionPolicy.shouldAbortCrossfadeNotifyEnded(callerHandlesAdvance = claimed)
                            )
                            if (claimed) {
                                playNext()
                            }
                        }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("PlayerController", "Playback error: ${error.errorCodeName} code=${error.errorCode}", error)
                val mediaId = mediaController?.currentMediaItem?.mediaId ?: _uiState.value.currentTrack?.id
                if (mediaId == null) {
                    _uiState.update { it.copy(isBuffering = false, errorMessage = error.message ?: context.getString(R.string.pc_playback_error)) }
                    return
                }
                lastErrorAtMap[mediaId] = System.currentTimeMillis()
                if (recentlyFailed.contains(mediaId)) {
                    Log.w("PlayerController", "$mediaId en recentlyFailed, skip")
                    skipToNextAfterError()
                    return
                }
                val currentRetry = retryCountMap.getOrDefault(mediaId, 0)
                if (currentRetry >= MAX_RETRY_PER_SONG) {
                    handleFinalFailure(mediaId)
                    return
                }
                removeCachedStream(mediaId)
                com.example.tsuki.network.YouTubeExtractor.evictStreamCache(mediaId)
                val code = getHttpResponseCode(error)
                when {
                    isNetworkError(error) -> {
                        networkBlockedIds.add(mediaId)
                        _uiState.update { it.copy(errorMessage = context.getString(R.string.pc_offline_retry)) }
                        scheduleRetry(mediaId, currentRetry, 1.5)
                    }
                    code == 403 -> {
                        _uiState.update { it.copy(isBuffering = true, errorMessage = "Enlace expirado, refrescando...") }
                        val mult = if (currentRetry == 0) 0.2 else 0.6
                        scheduleRetry(mediaId, currentRetry, mult, clearCache = true)
                    }
                    code == 416 -> {
                        _uiState.update { it.copy(errorMessage = "Reintentando segmento...") }
                        scheduleRetry(mediaId, currentRetry, 0.8)
                    }
                    else -> {
                        _uiState.update { it.copy(isBuffering = true, errorMessage = context.getString(R.string.pc_retrying, currentRetry + 1, MAX_RETRY_PER_SONG)) }
                        scheduleRetry(mediaId, currentRetry, 1.0)
                    }
                }
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                val isRecentOwnSeek = (android.os.SystemClock.uptimeMillis() - lastSeekAtMs) < 400L &&
                    crossfadeController.startedAtUptimeMs >= lastSeekAtMs
                if ((reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) &&
                    crossfadeController.isActive &&
                    !crossfadeController.handingOff &&
                    !isRecentOwnSeek
                ) {
                    crossfadeController.cancel("seek", suppressCurrent = false)
                }
                _playbackTick.value = _playbackTick.value.copy(positionMs = newPosition.positionMs)
                if (newPosition.positionMs > 2_000L) {
                    val activeId = mediaController?.currentMediaItem?.mediaId ?: _uiState.value.currentTrack?.id
                    if (activeId != null) lastKnownPositionForMediaId = activeId to newPosition.positionMs
                }
                if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                    val st = _uiState.value
                    val curTrack = st.currentTrack
                    if (curTrack != null) {
                        val dur = _playbackTick.value.durationMs.takeIf { it > 0L } ?: curTrack.durationMs
                        com.example.tsuki.discord.DiscordPresenceManager.onPlaybackChanged(
                            context = context,
                            track = curTrack,
                            positionMs = newPosition.positionMs.coerceAtLeast(0L),
                            durationMs = dur,
                            isPlaying = st.isPlaying,
                            isBuffering = st.isBuffering,
                            force = true
                        )
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val recentHandoff = isRecentCrossfadeHandoff(
                    transitionTrackId = mediaItem?.mediaId,
                    handoffTrackId = lastCrossfadeHandoffTrackId,
                    handoffAtMs = lastCrossfadeHandoffAtMs,
                    nowMs = android.os.SystemClock.elapsedRealtime()
                )
                if (recentHandoff) {
                    val pos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: _playbackTick.value.positionMs
                    val dur = mediaController?.duration?.coerceAtLeast(0L) ?: _playbackTick.value.durationMs
                    _playbackTick.value = PlaybackTick(positionMs = pos, durationMs = dur)
                    return
                }
                _playbackTick.value = PlaybackTick()
                seekEndRecoveryAttempted = false
                endedTransitionGuard.reset()
                val currentPos = mediaController?.currentPosition ?: 0L
                if (BackgroundTransitionPolicy.shouldResetPositionAfterAutoTransition(reason, isRecentCrossfadeHandoff = false, currentPositionMs = currentPos)) {
                    mediaController?.seekTo(0L)
                }
                mediaItem?.let { item ->
                    val trackId = item.mediaId
                    val q = _uiState.value.queue
                    val idx = q.indexOfFirst { it.id == trackId || (it.videoId != null && it.videoId == trackId) }.takeIf { it >= 0 } ?: mediaController?.currentMediaItemIndex ?: _uiState.value.queueIndex
                    val track = q.getOrNull(idx) ?: q.find { it.id == trackId || (it.videoId != null && it.videoId == trackId) } ?: MediaTrack(
                        id = trackId,
                        title = item.mediaMetadata.title?.toString().orEmpty().ifBlank { trackId },
                        artist = item.mediaMetadata.artist?.toString().orEmpty(),
                        album = item.mediaMetadata.albumTitle?.toString().orEmpty(),
                        artworkUrl = item.mediaMetadata.artworkUri?.toString(),
                        videoId = trackId.takeIf { it.length == 11 }
                    )
                    if (_uiState.value.shuffleEnabled && shuffleIndices.isNotEmpty()) {
                        val ptr = shuffleIndices.indexOf(idx)
                        if (ptr >= 0) shufflePointer = ptr
                    }
                    _uiState.update { current ->
                        val updated = current.copy(currentTrack = track, queueIndex = idx.coerceAtLeast(0))
                        if (updated.isRadioQueue && updated.queue.size > 120) {
                            pruneRadioQueue(updated)
                        } else updated
                    }
                    _playbackTick.value = PlaybackTick()
                seekEndRecoveryAttempted = false
                    loadLyricsForTrack(track)
                    applyNormalizationForTrack(track)
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                        val hadPreAppend = preAppendedKey != null
                        preAppendedKey = null
                        preExtendedForIndex = -1
                        if (hadPreAppend && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                            runCatching {
                                val c = mediaController
                                if (c != null && c.mediaItemCount == 2) c.removeMediaItem(0)
                            }
                        }
                        autoQueueAttemptedForIndex = -1
                        Log.d("PlayerController", "AUTO/REPEAT transition to ${track.id}, gapless advance")
                        scope.launch(Dispatchers.IO) { historyManager.recordPlayback(track) }
                        onStatsTrackStarted(track)
                        scheduleNextTrackPrecache()
                        val autoVid = track.videoId ?: track.id
                        _uiState.update { it.copy(sponsorSegments = emptyList(), dislikesData = null) }
                        if (!track.isLocal && autoVid.length == 11 &&
                            !com.example.tsuki.network.AudioQualityPolicy.isActive() &&
                            (com.example.tsuki.util.AppForegroundState.isInForeground.value || _uiState.value.isVideoMode)
                        ) {
                            scope.launch {
                                val segs = sponsorBlockClient.getSkipSegments(autoVid)
                                _uiState.update { st ->
                                    if ((st.currentTrack?.videoId ?: st.currentTrack?.id) == autoVid) st.copy(sponsorSegments = segs)
                                    else st
                                }
                            }
                            if (_uiState.value.isVideoMode) {
                                scope.launch {
                                    val ryd = rydClient.getDislikes(autoVid)
                                    _uiState.update { st ->
                                        if ((st.currentTrack?.videoId ?: st.currentTrack?.id) == autoVid) st.copy(dislikesData = ryd)
                                        else st
                                    }
                                }
                            }
                        }
                    }
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _uiState.update { it.copy(repeatMode = repeatMode) }
            }

            override fun onTracksChanged(tracks: Tracks) {
                var realMime: String? = null
                var realCodecs: String? = null
                var realBitrate = 0
                outer@ for (group in tracks.groups) {
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        val mime = format.sampleMimeType ?: continue
                        if (mime.startsWith("audio/")) {
                            realMime = mime
                            realCodecs = format.codecs
                            realBitrate = (if (format.averageBitrate > 0) format.averageBitrate else format.bitrate).takeIf { it > 0 } ?: 0
                            break@outer
                        }
                    }
                }
                val codecName = realCodecName(realMime, realCodecs)
                val labelBitrate = if (realBitrate > 0) realBitrate else lastAdvertisedAudioBitrate
                if (codecName != null || labelBitrate > 0) {
                    _uiState.update {
                        it.copy(
                            audioQualityLabel = audioQualityLabelText(labelBitrate, codecName),
                            selectedAudioCodec = codecName ?: it.selectedAudioCodec,
                            selectedAudioBitrate = if (labelBitrate > 0) labelBitrate else it.selectedAudioBitrate
                        )
                    }
                }
            }
        }

    private fun realCodecName(sampleMimeType: String?, codecs: String?): String? {
        val mime = sampleMimeType?.lowercase().orEmpty()
        val codecId = codecs?.lowercase().orEmpty()
        return when {
            mime.contains("opus") || codecId.contains("opus") -> "Opus"
            mime.contains("flac") || codecId.contains("flac") -> "FLAC"
            mime.contains("vorbis") || codecId.contains("vorbis") -> "Vorbis"
            mime.contains("mp4a") || mime == "audio/mp4" || mime.contains("aac") || codecId.startsWith("mp4a.40") -> "AAC"
            mime.contains("mpeg") || codecId.contains("mp3") -> "MP3"
            mime.contains("wav") -> "WAV"
            else -> null
        }
    }

    private fun getHttpResponseCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) return cause.responseCode
            cause = cause.cause
        }
        return null
    }
    private fun isNetworkError(error: PlaybackException): Boolean =
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT

    private fun scheduleRetry(mediaId: String, currentRetry: Int, multiplier: Double, clearCache: Boolean = false) {
        if (clearCache) removeCachedStream(mediaId)
        retryCountMap[mediaId] = currentRetry + 1
        val delayMs = (BASE_RETRY_MS.toDouble() * multiplier * (1 shl currentRetry)).toLong().coerceAtMost(MAX_RETRY_DELAY_MS)
        Log.d("PlayerController", "Retry $mediaId ${currentRetry+1}/$MAX_RETRY_PER_SONG in ${delayMs}ms")
        pendingRetryJob?.cancel()
        val expectedGen = playGeneration.get()
        TSukiPlaybackService.instance?.beginTrackTransition(delayMs + 10_000L)
        val livePos = mediaController?.currentPosition?.takeIf { it > 2_000L }
        val tickPos = _playbackTick.value.positionMs.takeIf { it > 2_000L }
        val savedPos = lastKnownPositionForMediaId?.takeIf { it.first == mediaId }?.second?.takeIf { it > 2_000L }
        val resumeAt = livePos ?: tickPos ?: savedPos ?: -1L
        pendingRetryJob = scope.launch {
            delay(delayMs)
            if (expectedGen != playGeneration.get()) return@launch
            val idx = _uiState.value.queueIndex
            val q = _uiState.value.queue
            if (q.isNotEmpty()) playQueue(q, idx, _uiState.value.isVideoMode, isRetry = true, resumePositionMs = resumeAt)
        }
    }

    fun retryCurrentTrack() {
        val state = _uiState.value
        val track = state.currentTrack ?: return
        val mediaId = track.id
        val videoId = track.videoId ?: track.id
        retryCountMap.remove(mediaId)
        retryCountMap.remove(videoId)
        recentlyFailed.remove(mediaId)
        recentlyFailed.remove(videoId)
        networkBlockedIds.remove(mediaId)
        networkBlockedIds.remove(videoId)
        removeCachedStream(videoId)
        YouTubeExtractor.evictStreamCache(videoId)
        val livePos = mediaController?.currentPosition?.takeIf { it > 2_000L }
        val tickPos = _playbackTick.value.positionMs.takeIf { it > 2_000L }
        val savedPos = lastKnownPositionForMediaId?.takeIf { it.first == mediaId || it.first == videoId }?.second?.takeIf { it > 2_000L }
        val resumeAt = livePos ?: tickPos ?: savedPos ?: -1L
        val q = state.queue.ifEmpty { listOf(track) }
        val idx = state.queueIndex.coerceIn(0, q.lastIndex)
        playQueue(q, idx, state.isVideoMode, isRetry = true, resumePositionMs = resumeAt)
    }

    private fun handleFinalFailure(mediaId: String) {
        Log.w("PlayerController", "Max retries exhausted for $mediaId")
        retryCountMap.remove(mediaId)
        val wasNetworkError = networkBlockedIds.remove(mediaId)
        val isOnline = connectivityObserver.isCurrentlyOnline()
        val isInFg = com.example.tsuki.util.AppForegroundState.isInForeground.value
        val shouldAutoSkip = BackgroundTransitionPolicy.shouldAutoSkipAfterFinalFailure(
            isVideoMode = _uiState.value.isVideoMode,
            isInForeground = isInFg,
            isNetworkError = wasNetworkError,
            isOnline = isOnline
        )
        if (!shouldAutoSkip) {
            if (wasNetworkError || !isOnline) {
                val livePos = mediaController?.currentPosition?.takeIf { it > 2_000L }
                val tickPos = _playbackTick.value.positionMs.takeIf { it > 2_000L }
                val savedPos = lastKnownPositionForMediaId?.takeIf { it.first == mediaId }?.second?.takeIf { it > 2_000L }
                val pos = livePos ?: tickPos ?: savedPos ?: -1L
                waitingForNetworkMediaId = mediaId
                waitingForNetworkPositionMs = pos
            }
            TSukiPlaybackService.instance?.endTrackTransition()
            try { mediaController?.pause() } catch (_: Exception) {}
            _uiState.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = if (wasNetworkError || !isOnline) {
                        context.getString(R.string.pc_offline_retry)
                    } else {
                        "Error de reproducción. Toca Reintentar."
                    }
                )
            }
            return
        }
        if (recentlyFailed.size >= 50) recentlyFailed.remove(recentlyFailed.first())
        recentlyFailed.add(mediaId)
        _uiState.update { it.copy(isBuffering = false, isPlaying = false, errorMessage = "No se pudo reproducir. Saltando...") }
        val failedIndex = _uiState.value.queueIndex
        scope.launch {
            delay(1500)
            val stillOnFailedTrack = mediaController?.currentMediaItem?.mediaId == mediaId &&
                _uiState.value.queueIndex == failedIndex
            if (!stillOnFailedTrack) return@launch
            skipToNextAfterError()
        }
    }

    private fun skipToNextAfterError() {
        val state = _uiState.value
        if (state.queue.size > 1) {
            if (state.shuffleEnabled) {
                playNext()
                return
            }
            val nextIndex = if (state.queueIndex < state.queue.lastIndex) {
                state.queueIndex + 1
            } else if (state.repeatMode == Player.REPEAT_MODE_ALL) {
                0
            } else {
                -1
            }
            if (nextIndex >= 0) {
                playQueue(state.queue, nextIndex, state.isVideoMode)
                return
            }
        }
        _uiState.update { it.copy(isBuffering = false, isPlaying = false, errorMessage = "Error al reproducir la pista") }
    }

    private fun liveDurationMs(controller: MediaController?): Long =
        TSukiPlaybackService.instance?.let { svc ->
            runCatching { svc.player.duration.takeIf { it > 0L } }.getOrNull()
        } ?: controller?.duration?.takeIf { it > 0L } ?: 0L

    private fun startProgressTracker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            var lastLoopAt = System.currentTimeMillis()
            while (isActive) {
                mediaController?.let { controller ->
                    val nowMs = System.currentTimeMillis()
                    val loopDelta = (nowMs - lastLoopAt).coerceIn(0L, 1000L)
                    lastLoopAt = nowMs
                    val handingOff = crossfadeController.isActive && crossfadeController.handingOff
                    val secondaryPos = if (handingOff) crossfadeController.getSecondaryPosition() else null
                    if (controller.isPlaying || handingOff) {
                        val rawPos = if (handingOff && secondaryPos != null) secondaryPos.coerceAtLeast(0L) else controller.currentPosition.coerceAtLeast(0L)
                        val dur = liveDurationMs(controller)
                        val nowUp = android.os.SystemClock.uptimeMillis()
                        val timeSinceSeek = nowUp - lastSeekAtMs
                        val pos = if (handingOff) rawPos else if (pendingSeekPosition >= 0L) {
                            if (kotlin.math.abs(rawPos - pendingSeekPosition) < 3_000L || timeSinceSeek > 1_500L) {
                                pendingSeekPosition = -1L
                                rawPos
                            } else {
                                pendingSeekPosition
                            }
                        } else {
                            rawPos
                        }
                        if (!handingOff) {
                            val segments = _uiState.value.sponsorSegments
                            val match = segments.find { (s, e) -> pos in s until e }
                            if (match != null) {
                                val (segStart, segEnd) = match
                                val segmentValid = segEnd > segStart &&
                                    (segEnd - segStart) < (dur.takeIf { it > 0 } ?: Long.MAX_VALUE) * 0.8
                                if (segmentValid && pos >= segStart && pos < segEnd && lastSponsorSeekAtMs + 1200L < System.currentTimeMillis()) {
                                    lastSponsorSeekAtMs = System.currentTimeMillis()
                                    controller.seekTo(segEnd + 200)
                                }
                            }
                        }
                        _playbackTick.value = PlaybackTick(positionMs = pos, durationMs = dur)
                        if (pos > 2_000L) {
                            val activeId = controller.currentMediaItem?.mediaId ?: _uiState.value.currentTrack?.id
                            if (activeId != null) lastKnownPositionForMediaId = activeId to pos
                        }
                        if (controller.isPlaying && !handingOff) {
                            maybePreAppendNext(pos, dur)
                            maybePrebufferNextTrack(pos, dur)
                        }
                        if (!handingOff && timeSinceSeek >= 1_500L) {
                            crossfadeController.maybeStart(crossfadeHost, scope, pos, dur, _uiState.value.isVideoMode)
                        }
                        if (controller.isPlaying || handingOff) {
                            if (statsLastPlayingElapsedMs == 0L) {
                                statsLastPlayingElapsedMs = android.os.SystemClock.elapsedRealtime()
                            }
                            captureLivePlayingDelta()
                        }
                        if (controller.isPlaying && nowMs - lastQueuePersistAt > 60_000L) {
                            lastQueuePersistAt = nowMs
                            val qs = _uiState.value
                            if (qs.queue.isNotEmpty()) {
                                scope.launch(Dispatchers.IO) {
                                    runCatching { queuePersistence.save(qs.queue, qs.queueIndex, pos, true) }
                                }
                            }
                        }
                    } else {
                        if (statsLastPlayingElapsedMs > 0L) {
                            captureLivePlayingDelta()
                            statsLastPlayingElapsedMs = 0L
                        }
                        flushListenTime()
                        break
                    }
                }
                val cur = mediaController
                val curDur = liveDurationMs(cur)
                val curPos = cur?.currentPosition?.coerceAtLeast(0L) ?: 0L
                val remaining = if (curDur > 0L) (curDur - curPos).coerceAtLeast(0L) else Long.MAX_VALUE
                val sponsorSegments = _uiState.value.sponsorSegments
                val nextSponsorInMs = sponsorSegments
                    .mapNotNull { (start, end) ->
                        when {
                            curPos in start until end -> 1L
                            start > curPos -> start - curPos
                            else -> null
                        }
                    }
                    .minOrNull() ?: Long.MAX_VALUE
                val delayMs = AudioOffloadPolicy.computeProgressPollDelayMs(
                    isForeground = com.example.tsuki.util.AppForegroundState.isInForeground.value,
                    isPlaying = cur?.isPlaying == true,
                    remainingMs = remaining,
                    hasSponsorSegments = sponsorSegments.isNotEmpty(),
                    crossfadeActive = crossfadeController.isActive || crossfadeController.handingOff,
                    nextSponsorSegmentInMs = nextSponsorInMs
                )
                if (delayMs <= 0L) break
                delay(delayMs)
            }
        }
    }

    private var statsVideoId: String? = null
    private var statsTitle: String? = null
    private var statsArtist: String? = null
    private var statsAlbum: String = ""
    private var statsArtworkUrl: String? = null
    private var statsAccumulatedMs: Long = 0L
    private var statsTotalListenedMs: Long = 0L
    private var statsDurationMs: Long = 0L
    private var statsSessionId: String? = null
    private var statsLastPlayingElapsedMs: Long = 0L
    private var playRecordedForTrack = false
    private var skipRecordedForTrack = false

    private var manualAdvance = false

    private fun captureLivePlayingDelta() {
        val last = statsLastPlayingElapsedMs
        if (last <= 0L) return
        val now = android.os.SystemClock.elapsedRealtime()
        statsLastPlayingElapsedMs = now
        val delta = (now - last).coerceIn(0L, 300_000L)
        if (delta > 0L) {
            accumulateListenTime(delta)
        }
    }

    private fun updateStatsMetadata(track: MediaTrack) {
        val vid = track.videoId ?: track.id
        if (statsVideoId != vid) return
        if (track.title.isNotBlank()) statsTitle = track.title
        val cleanArtist = com.example.tsuki.data.local.ArtistNameNormalizer.extractPrimaryArtist(track.artist, track.album)
            .ifBlank { track.artist }
        if (cleanArtist.isNotBlank()) statsArtist = cleanArtist
        if (track.album.isNotBlank()) statsAlbum = track.album.trim()
        if (!track.artworkUrl.isNullOrBlank()) statsArtworkUrl = track.artworkUrl
        val resolvedDur = track.durationMs.takeIf { it > 0L } ?: (track.durationSeconds * 1000L)
        if (resolvedDur > 0L) statsDurationMs = resolvedDur
    }

    fun onStatsTrackStarted(track: MediaTrack) {
        captureLivePlayingDelta()
        flushListenTime()
        val vid = track.videoId ?: track.id
        statsVideoId = vid
        statsTitle = track.title
        statsArtist = com.example.tsuki.data.local.ArtistNameNormalizer.extractPrimaryArtist(track.artist, track.album)
            .ifBlank { track.artist }
        statsAlbum = track.album.trim()
        statsArtworkUrl = track.artworkUrl
        statsAccumulatedMs = 0L
        statsTotalListenedMs = 0L
        statsDurationMs = track.durationMs.takeIf { it > 0L } ?: (track.durationSeconds * 1000L)
        statsSessionId = "${vid}_${System.currentTimeMillis()}"
        statsLastPlayingElapsedMs = if (mediaController?.isPlaying == true) android.os.SystemClock.elapsedRealtime() else 0L
        playRecordedForTrack = false
        skipRecordedForTrack = false
    }

    private fun accumulateListenTime(deltaMs: Long) {
        if (statsVideoId == null) {
            val track = _uiState.value.currentTrack
            if (track != null) {
                val vid = track.videoId ?: track.id
                statsVideoId = vid
                statsTitle = track.title
                statsArtist = com.example.tsuki.data.local.ArtistNameNormalizer.extractPrimaryArtist(track.artist, track.album)
                    .ifBlank { track.artist }
                statsAlbum = track.album.trim()
                statsArtworkUrl = track.artworkUrl
                statsDurationMs = track.durationMs.takeIf { it > 0L } ?: (track.durationSeconds * 1000L)
                statsSessionId = "${vid}_${System.currentTimeMillis()}"
            } else {
                return
            }
        }
        statsAccumulatedMs += deltaMs
        statsTotalListenedMs += deltaMs
        if (statsAccumulatedMs >= 60_000L) {
            val vid = statsVideoId ?: return
            val title = statsTitle ?: return
            val artist = statsArtist ?: "Desconocido"
            val album = statsAlbum
            val artwork = statsArtworkUrl
            val listened = statsAccumulatedMs
            val session = statsSessionId
            statsAccumulatedMs = 0L
            scope.launch(Dispatchers.IO) {
                historyManager.recordPlayEvent(vid, title, artist, artwork, listened, sessionId = session, album = album)
            }
        }
    }

    fun flushListenTime() {
        val accumulated = statsAccumulatedMs
        val vid = statsVideoId ?: return
        val title = statsTitle ?: return
        val artist = statsArtist ?: "Desconocido"
        val duration = statsDurationMs
        val totalListened = statsTotalListenedMs
        val session = statsSessionId
        val wasManualAdvance = manualAdvance
        manualAdvance = false
        val repository = MusicTasteRepository.getInstance(context)
        if (wasManualAdvance && !skipRecordedForTrack && MusicTasteEngine.isSkip(totalListened)) {
            skipRecordedForTrack = true
            scope.launch(Dispatchers.IO) {
                repository.recordSkip(artist, vid)
            }
        }
        if (accumulated < 1_000L) return
        val artwork = statsArtworkUrl
        val album = statsAlbum
        statsAccumulatedMs = 0L
        scope.launch(Dispatchers.IO) {
            historyManager.recordPlayEvent(vid, title, artist, artwork, accumulated, sessionId = session, album = album)
        }
        if (!playRecordedForTrack && MusicTasteEngine.isQualifiedPlay(totalListened, duration)) {
            playRecordedForTrack = true
            scope.launch(Dispatchers.IO) {
                repository.recordPlayIfQualified(vid, artist, title, totalListened, duration)
            }
        }
    }

    fun playTrack(track: MediaTrack, playAsVideo: Boolean = track.isVideoItem) {
        playQueue(listOf(track), 0, playAsVideo)
    }





    private fun currentAuthTriple(): Triple<String?, String?, String?> {
        val acc = com.example.tsuki.auth.YouTubeAuthManager.getInstance(context).activeAccount.value
        return Triple(acc?.cookie, acc?.visitorData, acc?.dataSyncId)
    }

    fun playFromSharedVideoId(videoId: String, asVideo: Boolean = false) {
        val vid = videoId.trim()
        if (vid.length != 11) return
        scope.launch(Dispatchers.Main) {
            _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
            val detailed =
                withContext(Dispatchers.IO) {
                    runCatching { youtubeExtractor.getStreamUrlsDetailed(vid) }.getOrNull()
                }
            val playable = detailed != null && (detailed.audioUrl != null || detailed.videoUrl != null)
            if (!playable) {
                Log.w("PlayerController", "Shared link could not be resolved for $vid")
                _uiState.update {
                    it.copy(isBuffering = false, errorMessage = "No se pudo abrir el enlace de YouTube.")
                }
                return@launch
            }
            val seed =
                MediaTrack(
                    id = vid,
                    videoId = vid,
                    title = detailed.title ?: "YouTube",
                    artist = detailed.uploaderName ?: "YouTube",
                    artworkUrl = detailed.thumbnailUrl,
                    durationMs = detailed.durationMs,
                    isVideoItem = asVideo,
                )

            val (cookie, visitorData, dataSyncId) = currentAuthTriple()
            val related = autoQueueHelper.extendQueue(
                current = seed,
                existingQueue = listOf(seed),
                forVideo = asVideo,
                cookie = cookie,
                visitorData = visitorData,
                dataSyncId = dataSyncId
            )
            playQueue(listOf(seed) + related, 0, asVideo, isRadio = true)
        }
    }

    fun startRadio(track: MediaTrack, asVideo: Boolean = false) {
        val seedId = track.videoId ?: track.id
        val currentId = _uiState.value.currentTrack?.let { it.videoId ?: it.id }
        val resumeAt = if (currentId == seedId) currentPositionNow().takeIf { it > 2000L } ?: -1L else -1L
        if (!track.isLocal && seedId.length != 11 && (seedId.startsWith("RD") || seedId.startsWith("VL"))) {
            _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
            playMixContents(seedId, asVideo)
            return
        }
        scope.launch(Dispatchers.Main) {
            _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
            val (cookie, visitorData, dataSyncId) = currentAuthTriple()
            val related = withContext(Dispatchers.IO) {
                autoQueueHelper.extendQueue(
                    current = track,
                    existingQueue = listOf(track),
                    forVideo = asVideo,
                    cookie = cookie,
                    visitorData = visitorData,
                    dataSyncId = dataSyncId
                )
            }
            val queue = listOf(track) + related
            playQueue(queue, 0, asVideo, resumePositionMs = resumeAt, isRadio = true)
        }
    }

    private fun maybeFillQueueWithRelated(tracks: List<MediaTrack>, startIndex: Int, playAsVideo: Boolean) {
        if (!com.example.tsuki.network.DataSaverNetworkPolicy.shouldAutoExtendQueue(dataSaverActive)) return
        if (!autoQueueEnabled || tracks.size != 1 || startIndex != 0) return
        val seed = tracks.first()
        if (seed.isLocal) return
        val seedId = seed.videoId ?: seed.id
        if (seedId.length != 11 || isExtendingQueue) return

        isExtendingQueue = true
        val (cookie, visitorData, dataSyncId) = currentAuthTriple()
        scope.launch(Dispatchers.IO) {
            try {
                val newTracks = autoQueueHelper.extendQueue(
                    current = seed,
                    existingQueue = tracks,
                    forVideo = playAsVideo,
                    cookie = cookie,
                    visitorData = visitorData,
                    dataSyncId = dataSyncId
                )
                if (newTracks.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        val current = _uiState.value
                        val stillSameSinglePlayback =
                            current.queue.size == 1 &&
                                current.currentTrack?.let { it.videoId ?: it.id } == seedId
                        if (stillSameSinglePlayback) {
                            dropPreAppended()
                            _uiState.update { state -> state.copy(queue = state.queue + newTracks) }
                            prefetchTracks(newTracks)
                        }
                    }
                } else {

                    autoQueueAttemptedForIndex = -1
                }
            } catch (e: Exception) {
                Log.w("PlayerController", "Upfront AutoQueue error: ${e.message}")
                autoQueueAttemptedForIndex = -1
            } finally {
                isExtendingQueue = false
            }
        }
    }

    private fun maybeRefillRadioQueue(track: MediaTrack) {
        if (!com.example.tsuki.network.DataSaverNetworkPolicy.shouldAutoExtendQueue(dataSaverActive)) return
        if (!autoQueueEnabled) return
        val state = _uiState.value
        if (!state.isRadioQueue) return
        if (state.repeatMode == Player.REPEAT_MODE_ONE) return
        if (crossfadeController.isActive) return
        if (track.isLocal) return
        val seedId = track.videoId ?: track.id
        if (seedId.length != 11) return
        if (state.queue.size - state.queueIndex - 1 > RADIO_REFILL_THRESHOLD) return
        if (isExtendingQueue || radioRefillAttemptedForIndex == state.queueIndex) return
        radioRefillAttemptedForIndex = state.queueIndex
        isExtendingQueue = true
        scope.launch(Dispatchers.IO) {
            try {
                val latest = _uiState.value
                if (!latest.isRadioQueue) return@launch
                val current = latest.currentTrack
                val currentId = current?.let { it.videoId ?: it.id } ?: return@launch
                if (currentId != seedId) return@launch
                val existingIds = latest.queue.mapNotNull { it.videoId ?: it.id }.toSet()
                val (cookie, visitorData, dataSyncId) = currentAuthTriple()
                val refilled = autoQueueHelper.extendQueue(
                    current = current,
                    existingQueue = latest.queue,
                    forVideo = latest.isVideoMode,
                    cookie = cookie,
                    visitorData = visitorData,
                    dataSyncId = dataSyncId
                )
                    .filter { (it.videoId ?: it.id) !in existingIds }
                    .take(RADIO_REFILL_INSERT_COUNT)
                if (refilled.isEmpty()) return@launch
                withContext(Dispatchers.Main) {
                    val s = _uiState.value
                    if (!s.isRadioQueue) return@withContext
                    val nowId = s.currentTrack?.let { it.videoId ?: it.id } ?: return@withContext
                    if (nowId != seedId) return@withContext
                    dropPreAppended()
                    val updated = s.queue.toMutableList()
                    var pos = (s.queueIndex + 1).coerceAtMost(updated.size)
                    for (t in refilled) {
                        updated.add(pos, t)
                        pos++
                    }
                    var finalQueue: List<MediaTrack> = updated
                    var finalIndex = s.queueIndex
                    if (finalQueue.size > 120) {
                        val excess = finalIndex - 100
                        if (excess > 0) {
                            finalQueue = finalQueue.drop(excess)
                            finalIndex -= excess
                        }
                    }
                    _uiState.update { it.copy(queue = finalQueue, queueIndex = finalIndex) }
                    prefetchTracks(refilled)
                }
            } catch (e: Exception) {
                Log.w("PlayerController", "Radio refill error: ${e.message}")
            } finally {
                isExtendingQueue = false
            }
        }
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
        val resolvedRadio = isRadio ?: if (tracks === prevState.queue) prevState.isRadioQueue else tracks.size == 1
        if (resolvedRadio && effectiveTracks.size > 120) {
            val excess = effectiveIndex - 100
            if (excess > 0) {
                effectiveTracks = effectiveTracks.drop(excess)
                effectiveIndex -= excess
            }
        }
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
            _uiState.update {
                it.copy(
                    queue = effectiveTracks,
                    queueIndex = safeIndex,
                    queueSourceTitle = resolvedQueueSourceTitle,
                    queueSeedTitle = resolvedQueueSeedTitle,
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
                val rawArtwork = if (!dataSaverActive && (track.artworkUrl.isNullOrBlank() || track.artworkUrl.contains("hqdefault.jpg")) && !resolvedDetailed?.thumbnailUrl.isNullOrBlank()) {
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

    fun prefetchTracks(tracks: List<MediaTrack>) {
        if (dataSaverActive) return
        scope.launch(Dispatchers.IO) {
            tracks.take(2).forEach { track ->
                val videoId = track.videoId ?: track.id
                if (!track.isLocal && videoId.length == 11 && urlCache.get(videoId) == null) {
                    runCatching {
                        val res = youtubeExtractor.getStreamUrlsDetailed(videoId)
                        if (res.audioUrl != null || res.videoUrl != null) {
                            urlCache.put(videoId, res)
                        }
                    }
                }
            }
        }
    }

    private fun scheduleNextTrackPrecache() {
        nextTrackPrecacheJob?.cancel()
        if (dataSaverActive) return
        if (com.example.tsuki.network.AudioQualityPolicy.isActive()) return
        if (!com.example.tsuki.util.AppForegroundState.isInForeground.value) return
        val state = _uiState.value
        if (state.isVideoMode) return
        val next = state.queue.getOrNull(state.queueIndex + 1) ?: return
        if (next.isLocal) return
        val pref = state.selectedQuality ?: "Auto"
        nextTrackPrecacheJob = scope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(12_000)
            runCatching { NextTrackPrecacher.precache(context, next, youtubeExtractor, pref) }
        }
    }

    private fun computeAdvanceIndex(state: PlayerUiState): Int? {
        if (state.queue.isEmpty()) return null
        if (state.shuffleEnabled && state.queue.size > 1 && state.repeatMode != Player.REPEAT_MODE_ONE) {
            if (shuffleIndices.size == state.queue.size && shufflePointer in shuffleIndices.indices) {
                return shuffleIndices[(shufflePointer + 1) % shuffleIndices.size]
            }
            val recentSet = synchronized(shuffleHistory) {
                shuffleHistory.take(minOf(state.queue.size / 2, 20)).toSet()
            }
            val candidates = state.queue.indices.filter { it != state.queueIndex && it !in recentSet }
            return if (candidates.isNotEmpty()) candidates.random()
            else {
                val t = kotlin.random.Random.nextInt(state.queue.size)
                if (t == state.queueIndex) (t + 1) % state.queue.size else t
            }
        }
        if (state.repeatMode == Player.REPEAT_MODE_ONE) return null
        if (state.repeatMode == Player.REPEAT_MODE_OFF && state.queueIndex == state.queue.lastIndex) return null
        return (state.queueIndex + 1) % state.queue.size
    }

    private fun dropPreAppended() {
        preAppendedKey = null
        preAppendJob?.cancel()
        preAppendJob = null
        try {
            val mc = mediaController
            if (mc != null && mc.mediaItemCount == 2) mc.removeMediaItem(1)
        } catch (_: Exception) {}
    }

    private fun maybePreAppendNext(posMs: Long, durMs: Long) {
        if (dataSaverActive) return
        if (durMs <= 0L) return
        val remaining = durMs - posMs
        if (remaining <= 0L || remaining > 30_000L) return
        if (crossfadeController.isActive) return
        if (preAppendJob?.isActive == true) return
        val state = _uiState.value
        val target = computeAdvanceIndex(state)
        if (target == null) {
            if (state.repeatMode == Player.REPEAT_MODE_OFF &&
                state.queueIndex == state.queue.lastIndex &&
                preExtendedForIndex != state.queueIndex
            ) {
                preExtendedForIndex = state.queueIndex
                extendQueueAtEnd(state, playNow = false)
            }
            return
        }
        if (remaining > 30_000L) return
        val next = state.queue.getOrNull(target) ?: return
        val currentTrack = state.queue.getOrNull(state.queueIndex)
        val gaplessSameAlbum = crossfadeController.enabled &&
            crossfadeController.gapless &&
            currentTrack != null &&
            currentTrack.album.isNotBlank() &&
            currentTrack.album == next.album
        if (!shouldPreAppendNextTrack(crossfadeController.enabled, crossfadeController.isActive, gaplessSameAlbum)) {
            return
        }
        val nextVid = next.videoId ?: next.id
        val isOfflineDownloaded = !next.isLocal && nextVid.isNotBlank() && downloadEngine.isDownloaded(nextVid)
        if (!next.isLocal && !isOfflineDownloaded && nextVid.length != 11) return
        val key = "${state.queueIndex}_$nextVid"
        if (preAppendedKey == key) return
        val mc = mediaController ?: return
        if (mc.mediaItemCount != 1) return
        preAppendJob?.cancel()
        preAppendJob = scope.launch(Dispatchers.IO) {
            try {
                val item = buildPreAppendItem(next, state.isVideoMode) ?: return@launch
                withContext(Dispatchers.Main) {
                    val now = _uiState.value
                    val cur = mediaController
                    if (cur == null || cur.mediaItemCount != 1) return@withContext
                    if (now.queueIndex != state.queueIndex) return@withContext
                    val check = now.queue.getOrNull(target)
                    if ((check?.videoId ?: check?.id) != nextVid) return@withContext
                    if (!(cur.isPlaying || (cur.playWhenReady && cur.playbackState == Player.STATE_BUFFERING))) return@withContext
                    runCatching { cur.addMediaItem(item) }
                    preAppendedKey = key
                    Log.d("PlayerController", "Pre-appended $nextVid for gapless advance")
                }
            } catch (_: Exception) {}
        }
    }

    private suspend fun buildPreAppendItem(track: MediaTrack, isVideo: Boolean): MediaItem? {
        val videoId = track.videoId ?: track.id
        if (track.isLocal) {
            val raw = track.streamUrl ?: return null
            val localUrl = when {
                raw.startsWith("content://") || raw.startsWith("file://") || raw.startsWith("http") -> raw
                else -> try { android.net.Uri.fromFile(java.io.File(raw)).toString() } catch (_: Exception) { raw }
            }
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(track.artworkUrl?.let { Uri.parse(it) })
                .build()
            return MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(localUrl)
                .setCustomCacheKey(com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id))
                .setMediaMetadata(metadata)
                .build()
        }
        if (videoId.isNotBlank() && downloadEngine.isDownloaded(videoId)) {
            val offlineTrack = downloadEngine.offlineTracks.value.find { (it.videoId ?: it.id) == videoId }
                ?: downloadEngine.getDownloadedTracks().find { (it.videoId ?: it.id) == videoId }
            val offlineUrl = offlineTrack?.streamUrl
            if (!offlineUrl.isNullOrBlank()) {
                val offlineArtwork = if (dataSaverActive) {
                    com.example.tsuki.ui.components.optimizeListThumbnail(track.artworkUrl, dataSaver = true) ?: track.artworkUrl
                } else track.artworkUrl
                val metadata = MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(offlineArtwork?.let { Uri.parse(it) })
                    .build()
                return MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(offlineUrl)
                    .setCustomCacheKey(com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id))
                    .setMediaMetadata(metadata)
                    .build()
            }
        }
        if (videoId.length != 11) return null
        val cached = getFreshCachedStream(videoId)
        val detailed: StreamResult =
            if (cached != null && (cached.availableAudioTracks.isNotEmpty() || cached.availableQualities.isNotEmpty())) cached
            else {
                val res = youtubeExtractor.getStreamUrlsDetailed(videoId)
                if (res.audioUrl != null || res.videoUrl != null) putCachedStream(videoId, res)
                res
            }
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
        val videoOnly = option?.isVideoOnly ?: true
        val effectiveAudioUrl = if (isVideo) {
            if (dataSaverActive && (chosenAudio == null || chosenAudio.isOriginal)) {
                detailed.resolveAudioChoiceForPolicy()?.url ?: chosenAudio?.url ?: detailed.audioUrl
            } else {
                chosenAudio?.url ?: detailed.audioUrl
            }
        } else {
            detailed.resolveAudioChoiceForPolicy()?.url ?: detailed.audioUrl
        }
        val url = if (isVideo && option?.url != null) option.url else (effectiveAudioUrl ?: detailed.videoUrl)
        if (url.isNullOrBlank()) return null
        val qualityLabel = option?.label ?: (if (currentPref.equals("Auto", ignoreCase = true)) "Auto" else currentPref)
        val extras = Bundle().apply {
            if (isVideo) putBoolean("is_video_stream", true)
            if (effectiveAudioUrl != null && isVideo && detailed.videoUrl != null && videoOnly) {
                putString("audio_stream_url", effectiveAudioUrl)
                putString("audio_cache_key", buildAudioCacheKey(track.id, chosenAudio, effectiveAudioUrl))
            }
        }
        val mergedAudio = extras.containsKey("audio_stream_url")
        val resolvedTrackArtwork = if (dataSaverActive) {
            com.example.tsuki.ui.components.optimizeListThumbnail(track.artworkUrl, dataSaver = true) ?: track.artworkUrl
        } else track.artworkUrl
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(resolvedTrackArtwork?.let { Uri.parse(it) })
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(url)
            .setCustomCacheKey(
                when {
                    mergedAudio -> "${track.id}_${qualityLabel}_vo"
                    isVideo -> "${track.id}_$qualityLabel"
                    else -> com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id)
                }
            )
            .setMediaMetadata(metadata)
            .build()
    }

    private fun extendQueueAtEnd(state: PlayerUiState, playNow: Boolean): Boolean {
        if (!com.example.tsuki.network.DataSaverNetworkPolicy.shouldAutoExtendQueue(dataSaverActive)) return false
        if (!autoQueueEnabled) return false
        if (isExtendingQueue) {
            if (playNow) pendingAdvanceAfterExtend = true
            return true
        }
        if (autoQueueAttemptedForIndex == state.queueIndex) return false
        val currentTrack = state.currentTrack ?: state.queue.lastOrNull()
        if (currentTrack == null || currentTrack.isLocal) return false
        autoQueueAttemptedForIndex = state.queueIndex
        isExtendingQueue = true
        if (playNow) _uiState.update { it.copy(isBuffering = true) }
        scope.launch(Dispatchers.IO) {
            try {
                val (cookie, visitorData, dataSyncId) = currentAuthTriple()
                val newTracks = autoQueueHelper.extendQueue(
                    current = currentTrack,
                    existingQueue = state.queue,
                    forVideo = state.isVideoMode,
                    cookie = cookie,
                    visitorData = visitorData,
                    dataSyncId = dataSyncId
                )
                if (newTracks.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        val latestState = _uiState.value
                        if (latestState.queue.isNotEmpty() && latestState.queueIndex == state.queueIndex) {
                            val existingIds = latestState.queue.mapNotNull { it.videoId ?: it.id }.toSet()
                            val uniqueNewTracks = newTracks.filter { (it.videoId ?: it.id) !in existingIds }
                            if (uniqueNewTracks.isEmpty()) {
                                autoQueueAttemptedForIndex = -1
                                if (playNow) {
                                    _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
                                    mediaController?.pause()
                                }
                            } else {
                                val updatedQueue = latestState.queue + uniqueNewTracks
                                _uiState.update { it.copy(queue = updatedQueue) }
                                if (playNow || pendingAdvanceAfterExtend) {
                                    pendingAdvanceAfterExtend = false
                                    playQueue(updatedQueue, latestState.queueIndex + 1, latestState.isVideoMode)
                                }
                            }
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        autoQueueAttemptedForIndex = -1
                        if (playNow) {
                            _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
                            mediaController?.pause()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("PlayerController", "AutoQueue error: ${e.message}")
                withContext(Dispatchers.Main) {
                    autoQueueAttemptedForIndex = -1
                    if (playNow) {
                        _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
                        mediaController?.pause()
                    }
                }
            } finally {
                isExtendingQueue = false
                pendingAdvanceAfterExtend = false
            }
        }
        return true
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

    private fun buildAudioCacheKey(trackId: String, audioTrack: AudioTrackOption?, audioUrl: String): String {
        val suffix = audioTrack?.trackKey?.takeIf { it.isNotBlank() } ?: audioUrl.hashCode().toString()
        return "${trackId}_audio_$suffix"
    }

    fun refreshQualities() {
        val state = _uiState.value
        val track = state.currentTrack ?: return
        val videoId = track.videoId ?: track.id
        if (!track.isLocal && videoId.length == 11) {
            scope.launch {
                val detailed = youtubeExtractor.getStreamUrlsDetailed(videoId)
                if (detailed.availableQualities.isNotEmpty() || detailed.availableAudioTracks.isNotEmpty()) {
                    urlCache.put(videoId, detailed)
                    _uiState.update {
                        it.copy(
                            availableQualities = detailed.availableQualities.ifEmpty { it.availableQualities },
                            availableAudioTracks = detailed.availableAudioTracks.ifEmpty { it.availableAudioTracks },
                            selectedAudioTrack = it.selectedAudioTrack ?: detailed.selectedAudioTrack,
                            selectedQuality = it.selectedQuality
                        )
                    }
                }
            }
        }
    }

    fun setQuality(label: String) {
        val state = _uiState.value
        val track = state.currentTrack ?: return
        val videoId = track.videoId ?: track.id
        val currentGen = playGeneration.incrementAndGet()
        pendingRetryJob?.cancel()
        pendingRetryJob = null
        val pos = mediaController?.currentPosition ?: 0L
        preferredVideoQuality = label
        scope.launch { playerPreferences.setDefaultVideoQuality(label) }
        _uiState.update { it.copy(selectedQuality = label, isBuffering = true) }

        scope.launch {
            try {
                if (currentGen != playGeneration.get()) return@launch
                var detailed = getFreshCachedStream(videoId)
                if (detailed == null || detailed.availableQualities.isEmpty()) {
                    detailed = youtubeExtractor.getStreamUrlsDetailed(videoId)
                    if (detailed.audioUrl != null || detailed.videoUrl != null) {
                        putCachedStream(videoId, detailed)
                    }
                }
                if (currentGen != playGeneration.get()) return@launch

                var option = VideoStreamSelector.selectQualityOption(
                    qualities = detailed.availableQualities,
                    preferredLabel = label,
                    isDataSaver = isDataSaverEnabled,
                    isMetered = meteredNetworkMonitor.isMetered.value
                )
                val preservedAudio = activeAudioTrackOption?.takeIf { cur ->
                    detailed.availableAudioTracks.any { it.url == cur.url }
                } ?: detailed.availableAudioTracks.find {
                    it.label.equals(state.selectedAudioTrack, ignoreCase = true)
                }
                if (preservedAudio != null && !preservedAudio.isOriginal && option != null && !option.isVideoOnly) {
                    option = detailed.availableQualities
                        .filter { it.isVideoOnly }
                        .minByOrNull { kotlin.math.abs(it.height - option.height) }
                        ?: option
                }

                activeQualityOption = option
                if (preservedAudio != null) activeAudioTrackOption = preservedAudio

                val targetUrl = option?.url ?: detailed.videoUrl ?: detailed.audioUrl ?: return@launch
                val stateQualityLabel = if (label.equals("Auto", ignoreCase = true)) "Auto" else (option?.label ?: label)
                val concreteResLabel = option?.label ?: label
                val isVideoOnly = option?.isVideoOnly ?: true
                val audioUrl = if (dataSaverActive && (preservedAudio == null || preservedAudio.isOriginal)) {
                    detailed.resolveAudioChoiceForPolicy()?.url ?: preservedAudio?.url ?: detailed.audioUrl
                } else {
                    preservedAudio?.url ?: detailed.audioUrl
                }
                val extras = Bundle().apply {
                    putBoolean("is_video_stream", true)
                    if (isVideoOnly && !audioUrl.isNullOrEmpty()) {
                        putString("audio_stream_url", audioUrl)
                        putString("audio_cache_key", buildAudioCacheKey(track.id, preservedAudio, audioUrl))
                    }
                }

                val cacheKey = "${track.id}_${concreteResLabel}" + if (extras.containsKey("audio_stream_url")) "_vo" else ""

                val streamArtwork = if (dataSaverActive) {
                    com.example.tsuki.ui.components.optimizeListThumbnail(track.artworkUrl, dataSaver = true) ?: track.artworkUrl
                } else track.artworkUrl
                val metadata = MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(streamArtwork?.let { Uri.parse(it) })
                    .setExtras(extras)
                    .build()
                val item = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(targetUrl)
                    .setCustomCacheKey(cacheKey)
                    .setMediaMetadata(metadata)
                    .build()

                withContext(Dispatchers.Main) {
                    if (currentGen != playGeneration.get()) return@withContext
                    mediaController?.run {
                        setMediaItem(item, pos)
                        prepare()
                        play()
                    }
                    _playbackTick.update { it.copy(positionMs = pos) }
                }
                if (currentGen != playGeneration.get()) return@launch
                _uiState.update {
                    it.copy(
                        selectedQuality = stateQualityLabel,
                        videoStreamUrl = targetUrl,
                        availableQualities = detailed.availableQualities,
                        availableAudioTracks = detailed.availableAudioTracks.ifEmpty { it.availableAudioTracks },
                        isBuffering = mediaController?.playbackState != Player.STATE_READY,
                        currentTrack = track.copy(
                            streamUrl = targetUrl,
                            videoStreamUrl = targetUrl,
                            audioStreamUrl = audioUrl ?: track.audioStreamUrl
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e("PlayerController", "Error setting video quality: ${e.message}", e)
                _uiState.update { it.copy(isBuffering = false) }
            }
        }
    }

    fun setAudioTrack(option: AudioTrackOption) {
        val state = _uiState.value
        val track = state.currentTrack ?: return
        val videoId = track.videoId ?: track.id
        val currentGen = playGeneration.incrementAndGet()
        val isVideo = state.isVideoMode
        val pos = mediaController?.currentPosition ?: 0L
        activeAudioTrackOption = option
        _uiState.update { it.copy(selectedAudioTrack = option.label, isBuffering = true) }

        scope.launch {
            try {
                if (currentGen != playGeneration.get()) return@launch
                var videoUrl = state.videoStreamUrl ?: track.videoStreamUrl
                if (isVideo && !option.isOriginal) {
                    val currentOpt = activeQualityOption
                    if (currentOpt != null && !currentOpt.isVideoOnly) {
                        val cached = urlCache.get(videoId)
                        val voMatch = cached?.availableQualities
                            ?.filter { it.isVideoOnly }
                            ?.minByOrNull { kotlin.math.abs(it.height - currentOpt.height) }
                        if (voMatch != null) {
                            activeQualityOption = voMatch
                            videoUrl = voMatch.url
                        }
                    }
                }
                val streamUrlToPlay = if (isVideo && videoUrl != null) videoUrl else option.url
                val audioCacheKey = buildAudioCacheKey(track.id, option, option.url)

                val extras = Bundle().apply {
                    if (isVideo) putBoolean("is_video_stream", true)
                    if (isVideo && videoUrl != null) {
                        putString("audio_stream_url", option.url)
                        putString("audio_cache_key", audioCacheKey)
                    }
                }

                val streamArtwork = if (dataSaverActive) {
                    com.example.tsuki.ui.components.optimizeListThumbnail(track.artworkUrl, dataSaver = true) ?: track.artworkUrl
                } else track.artworkUrl
                val metadata = MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(streamArtwork?.let { Uri.parse(it) })
                    .setExtras(extras)
                    .build()

                val concreteQuality = activeQualityOption?.label ?: state.selectedQuality
                val item = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(streamUrlToPlay)
                    .setCustomCacheKey(
                        if (isVideo && videoUrl != null) "${track.id}_${concreteQuality}_vo"
                        else audioCacheKey
                    )
                    .setMediaMetadata(metadata)
                    .build()

                withContext(Dispatchers.Main) {
                    if (currentGen != playGeneration.get()) return@withContext
                    mediaController?.run {
                        setMediaItem(item, pos)
                        prepare()
                        play()
                    }
                    _playbackTick.update { it.copy(positionMs = pos) }
                }

                if (currentGen != playGeneration.get()) return@launch
                _uiState.update {
                    it.copy(
                        selectedAudioTrack = option.label,
                        videoStreamUrl = videoUrl ?: it.videoStreamUrl,
                        isBuffering = mediaController?.playbackState != Player.STATE_READY,
                        selectedAudioCodec = null,
                        selectedAudioBitrate = option.bitrate,
                        audioQualityLabel = audioQualityLabelText(option.bitrate, null),
                        currentTrack = track.copy(
                            streamUrl = streamUrlToPlay,
                            videoStreamUrl = videoUrl ?: track.videoStreamUrl,
                            audioStreamUrl = option.url
                        )
                    )
                }
                lastAdvertisedAudioBitrate = option.bitrate
            } catch (e: Exception) {
                Log.e("PlayerController", "Error setting audio track: ${e.message}", e)
                _uiState.update { it.copy(isBuffering = false) }
            }
        }
    }

    fun selectAudioStream(choice: AudioStreamChoice) {
        val state = _uiState.value
        val track = state.currentTrack ?: return
        val effectiveChoice = if (
            dataSaverActive &&
            com.example.tsuki.network.AudioQualityPolicy.normalizeBitrateBps(choice.bitrate) >
                com.example.tsuki.network.AudioQualityPolicy.LOW_TARGET_BITRATE
        ) {
            val videoId = track.videoId ?: track.id
            urlCache.get(videoId)?.resolveAudioChoiceForPolicy()
                ?: state.availableAudioStreams
                    .filter {
                        com.example.tsuki.network.AudioQualityPolicy.normalizeBitrateBps(it.bitrate) <=
                            com.example.tsuki.network.AudioQualityPolicy.LOW_TARGET_BITRATE
                    }
                    .minByOrNull {
                        kotlin.math.abs(
                            com.example.tsuki.network.AudioQualityPolicy.normalizeBitrateBps(it.bitrate) -
                                com.example.tsuki.network.AudioQualityPolicy.LOW_TARGET_BITRATE
                        )
                    }
                ?: return
        } else {
            choice
        }
        val currentGen = playGeneration.incrementAndGet()
        val isVideo = state.isVideoMode
        val pos = mediaController?.currentPosition ?: 0L
        _uiState.update {
            it.copy(
                selectedAudioCodec = effectiveChoice.codec,
                selectedAudioBitrate = effectiveChoice.bitrate,
                isBuffering = true
            )
        }

        scope.launch {
            try {
                if (currentGen != playGeneration.get()) return@launch
                val videoUrl = state.videoStreamUrl ?: track.videoStreamUrl
                val streamUrlToPlay = if (isVideo && videoUrl != null) videoUrl else effectiveChoice.url

                val extras = Bundle().apply {
                    if (isVideo) putBoolean("is_video_stream", true)
                    if (isVideo && videoUrl != null) {
                        putString("audio_stream_url", effectiveChoice.url)
                        putString("audio_cache_key", "${track.id}_audio_${effectiveChoice.codec}_${effectiveChoice.bitrate}")
                    }
                }

                val streamArtwork = if (dataSaverActive) {
                    com.example.tsuki.ui.components.optimizeListThumbnail(track.artworkUrl, dataSaver = true) ?: track.artworkUrl
                } else track.artworkUrl
                val metadata = MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(streamArtwork?.let { Uri.parse(it) })
                    .setExtras(extras)
                    .build()

                val item = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(streamUrlToPlay)
                    .setCustomCacheKey("${track.id}_audio_${effectiveChoice.codec}_${effectiveChoice.bitrate}")
                    .setMediaMetadata(metadata)
                    .build()

                withContext(Dispatchers.Main) {
                    if (currentGen != playGeneration.get()) return@withContext
                    mediaController?.run {
                        setMediaItem(item, pos)
                        prepare()
                        play()
                    }
                    _playbackTick.update { it.copy(positionMs = pos) }
                }

                if (currentGen != playGeneration.get()) return@launch
                _uiState.update {
                    it.copy(
                        selectedAudioCodec = effectiveChoice.codec,
                        selectedAudioBitrate = effectiveChoice.bitrate,
                        isBuffering = mediaController?.playbackState != Player.STATE_READY,
                        audioQualityLabel = audioQualityLabelText(effectiveChoice.bitrate, effectiveChoice.codec),
                        currentTrack = track.copy(streamUrl = streamUrlToPlay, audioStreamUrl = effectiveChoice.url)
                    )
                }
                lastAdvertisedAudioBitrate = effectiveChoice.bitrate
            } catch (e: Exception) {
                Log.e("PlayerController", "Error setting audio stream: ${e.message}", e)
                _uiState.update { it.copy(isBuffering = false) }
            }
        }
    }

    private fun audioQualityLabelText(bitrate: Int, codec: String?): String? {
        val codecPart = codec?.takeIf { it.isNotBlank() } ?: ""
        return when {
            bitrate > 0 -> {
                val kbpsValue = if (bitrate >= 1000) bitrate / 1000 else bitrate
                listOf(codecPart, "$kbpsValue kbps").filter { it.isNotBlank() }.joinToString(" ")
            }
            codecPart.isNotBlank() -> codecPart
            else -> null
        }
    }

    private var sleepTimerJob: Job? = null
    private var sleepAtSongEnd: Boolean = false
    private var sleepEndsAtMillis: Long? = null
    data class SleepTimerInfo(val endsAtMillis: Long?, val stopAtSongEnd: Boolean, val selectedMinutes: Int? = null)
    private val _sleepTimerState = MutableStateFlow(SleepTimerInfo(null, false, null))
    val sleepTimerState: StateFlow<SleepTimerInfo> = _sleepTimerState.asStateFlow()

    fun setSleepTimerEndOfSong() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepAtSongEnd = true
        sleepEndsAtMillis = null
        _sleepTimerState.value = SleepTimerInfo(null, true, null)
        _uiState.update { it.copy(sleepTimerActive = true, sleepTimerRemainingMs = -1L) }
    }

    fun isSleepAtSongEnd(): Boolean = sleepAtSongEnd

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepAtSongEnd = false
        sleepEndsAtMillis = null
        SleepTimerAudioGain.gain = 1f
        _sleepTimerState.value = SleepTimerInfo(null, false, null)
        _uiState.update { it.copy(sleepTimerActive = false, sleepTimerRemainingMs = 0L) }
    }

    fun addSleepTimerMinutes(extraMinutes: Int) {
        val currentEnd = sleepEndsAtMillis
        if (currentEnd != null && currentEnd > System.currentTimeMillis()) {
            val newEnd = currentEnd + extraMinutes * 60_000L
            val remainingMs = newEnd - System.currentTimeMillis()
            val remainingMins = (remainingMs / 60_000L).toInt()
            sleepEndsAtMillis = newEnd
            if (remainingMs > 30_000L) {
                SleepTimerAudioGain.gain = 1f
            }
            _sleepTimerState.value = SleepTimerInfo(newEnd, false, remainingMins)
            _uiState.update { it.copy(sleepTimerRemainingMs = remainingMs) }
        } else {
            setSleepTimer(extraMinutes)
        }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepAtSongEnd = false
        if (minutes == null || minutes <= 0) {
            sleepEndsAtMillis = null
            SleepTimerAudioGain.gain = 1f
            _sleepTimerState.value = SleepTimerInfo(null, false, null)
            _uiState.update { it.copy(sleepTimerActive = false, sleepTimerRemainingMs = 0L) }
            return
        }
        val endAt = System.currentTimeMillis() + minutes * 60_000L
        sleepEndsAtMillis = endAt
        _sleepTimerState.value = SleepTimerInfo(endAt, false, minutes)
        _uiState.update { it.copy(sleepTimerActive = true, sleepTimerRemainingMs = minutes * 60_000L) }
        sleepTimerJob = scope.launch {
            while (true) {
                val currentEnd = sleepEndsAtMillis ?: break
                val remaining = currentEnd - System.currentTimeMillis()
                if (remaining <= 0) {
                    SleepTimerAudioGain.gain = 0f
                    mediaController?.pause()
                    SleepTimerAudioGain.gain = 1f
                    sleepEndsAtMillis = null
                    _sleepTimerState.value = SleepTimerInfo(null, false, null)
                    _uiState.update { it.copy(sleepTimerActive = false, sleepTimerRemainingMs = 0L) }
                    break
                }
                if (remaining in 1..30_000) {
                    val progress = (remaining.toFloat() / 30_000f).coerceIn(0f, 1f)
                    val factor = Math.pow(progress.toDouble(), 1.8).toFloat().coerceIn(0.01f, 1f)
                    SleepTimerAudioGain.gain = factor
                    _uiState.update { it.copy(sleepTimerRemainingMs = remaining) }
                    delay(1_000)
                } else if (com.example.tsuki.util.AppForegroundState.isInForeground.value) {
                    _uiState.update { it.copy(sleepTimerRemainingMs = remaining) }
                    delay(1_000)
                } else {
                    val step = (remaining - 30_000L).coerceIn(1_000L, 15_000L)
                    delay(step)
                }
            }
        }
    }

    private fun applyPlaybackParameters(
        newSpeed: Float,
        newPitchSemitones: Int
    ) {
        val pitchFactor = Math.pow(2.0, newPitchSemitones / 12.0).toFloat()
        val params = androidx.media3.common.PlaybackParameters(newSpeed, pitchFactor)
        mediaController?.playbackParameters = params
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3f)
        val currentPitch = _uiState.value.playbackPitchSemitones
        applyPlaybackParameters(clamped, currentPitch)
        _uiState.update { it.copy(playbackSpeed = clamped) }
        scope.launch { playerPreferences.setPlaybackSpeed(clamped) }
    }

    fun setPlaybackPitch(semitones: Int) {
        val clamped = semitones.coerceIn(-6, 6)
        val currentSpeed = _uiState.value.playbackSpeed
        applyPlaybackParameters(currentSpeed, clamped)
        _uiState.update { it.copy(playbackPitchSemitones = clamped) }
        scope.launch { playerPreferences.setPlaybackPitchSemitones(clamped) }
    }

    fun setAudioPreset(speed: Float, semitones: Int) {
        val clampedSpeed = speed.coerceIn(0.25f, 3f)
        val clampedPitch = semitones.coerceIn(-6, 6)
        applyPlaybackParameters(clampedSpeed, clampedPitch)
        _uiState.update { it.copy(playbackSpeed = clampedSpeed, playbackPitchSemitones = clampedPitch) }
        scope.launch {
            playerPreferences.setPlaybackSpeed(clampedSpeed)
            playerPreferences.setPlaybackPitchSemitones(clampedPitch)
        }
    }

    fun setSkipSilenceEnabled(enabled: Boolean) {
        _uiState.update { it.copy(skipSilenceEnabled = enabled) }
        scope.launch { playerPreferences.setSkipSilenceEnabled(enabled) }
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

    fun setPlayerMode(mode: PlayerMode) {        val currentState = _uiState.value
        val track = currentState.currentTrack ?: return
        val wasVideo = currentState.isVideoMode
        val isNowVideo = mode is PlayerMode.VideoExpanded

        if (wasVideo == isNowVideo) return

        _uiState.update { it.copy(playerMode = mode) }

        if (!wasVideo && isNowVideo) {
            crossfadeController.abortHard("switching to video")
            crossfadeController.releaseSecondaryIfNotHandingOff()
            val expectedGen = playGeneration.get()
            scope.launch {
                val videoId = track.videoId ?: track.id
                val cached = if (!track.isLocal && videoId.length == 11) {
                    getFreshCachedStream(videoId) ?: youtubeExtractor.getStreamUrlsDetailed(videoId).also {
                        if (it.videoUrl != null || it.audioUrl != null) putCachedStream(videoId, it)
                    }
                } else null
                if (expectedGen != playGeneration.get()) return@launch

                val currentPref = preferredVideoQuality.ifBlank { _uiState.value.selectedQuality ?: "Auto" }
                val option = cached?.let {
                    VideoStreamSelector.selectQualityOption(
                        qualities = it.availableQualities,
                        preferredLabel = currentPref,
                        isDataSaver = com.example.tsuki.network.AudioQualityPolicy.dataSaverActive,
                        isMetered = meteredNetworkMonitor.isMetered.value
                    )
                }
                val vUrl = option?.url ?: track.videoStreamUrl ?: cached?.videoUrl
                val aUrl = if (dataSaverActive) {
                    cached?.resolveAudioChoiceForPolicy()?.url ?: track.audioStreamUrl ?: cached?.audioUrl
                } else {
                    track.audioStreamUrl ?: cached?.audioUrl
                }
                val isVideoOnly = option?.isVideoOnly ?: true

                if (vUrl != null) {
                    val newTrack = track.copy(videoStreamUrl = vUrl, audioStreamUrl = aUrl)
                    _uiState.update { it.copy(currentTrack = newTrack, videoStreamUrl = vUrl) }
                    withContext(Dispatchers.Main) {
                        playTrackUrl(newTrack, vUrl, isVideo = true, audioUrl = aUrl, isVideoOnly = isVideoOnly)
                    }
                }
            }
        } else if (wasVideo && !isNowVideo) {
            crossfadeController.abortHard("switching to audio")
            crossfadeController.releaseSecondaryIfNotHandingOff()
            val aUrl = track.audioStreamUrl
            if (aUrl != null) {
                val newTrack = track.copy(isVideoItem = false)
                _uiState.update { it.copy(currentTrack = newTrack) }
                playTrackUrl(newTrack, aUrl, isVideo = false)
            }
        }
    }

    private fun playTrackUrl(
        track: MediaTrack,
        url: String,
        isVideo: Boolean = false,
        audioUrl: String? = track.audioStreamUrl,
        isVideoOnly: Boolean = true
    ) {
        val currentPos = mediaController?.currentPosition ?: 0L
        val extras = Bundle().apply {
            if (isVideo) putBoolean("is_video_stream", true)
            if (isVideo && isVideoOnly && !audioUrl.isNullOrEmpty() && url != audioUrl) {
                putString("audio_stream_url", audioUrl)
                putString("audio_cache_key", com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id))
            }
        }
        val resolvedTrackArtwork = if (dataSaverActive) {
            com.example.tsuki.ui.components.optimizeListThumbnail(track.artworkUrl, dataSaver = true) ?: track.artworkUrl
        } else track.artworkUrl
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(resolvedTrackArtwork?.let { Uri.parse(it) })
            .setExtras(extras)
            .build()
        val mediaItem = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(url)
            .setCustomCacheKey(
                if (isVideo) {
                    if (extras.containsKey("audio_stream_url")) "${track.id}_video_vo" else "${track.id}_video"
                } else com.example.tsuki.network.AudioQualityPolicy.audioCacheKey(track.id)
            )
            .setMediaMetadata(metadata)
            .build()
        if (isVideo) {
            TSukiPlaybackService.instance?.setAudioOffloadImmediate(false)
        }
        mediaController?.run {
            volume = 1f
            setMediaItem(mediaItem, currentPos)
            prepare()
            play()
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

    private fun resyncQueueFromPlayer(reason: String) {
        dropPreAppended()
        val mc = mediaController ?: return
        Log.w("PlayerController", "Playlist mutation failed ($reason), resyncing queue from player")
        val count = mc.mediaItemCount
        if (count <= 1) {
            val currentId = mc.currentMediaItem?.mediaId ?: return
            _uiState.update { st ->
                val idx = st.queue.indexOfFirst { it.id == currentId }
                if (idx >= 0) st.copy(queueIndex = idx, currentTrack = st.queue[idx]) else st
            }
            return
        }
        val state = _uiState.value
        val synced = (0 until count).mapNotNull { i -> state.queue.find { it.id == mc.getMediaItemAt(i).mediaId } }
        if (synced.isEmpty()) return
        val currentIdx = mc.currentMediaItemIndex.coerceIn(0, synced.lastIndex)
        _uiState.update {
            it.copy(
                queue = synced,
                queueIndex = currentIdx,
                currentTrack = synced.getOrNull(currentIdx) ?: it.currentTrack
            )
        }
    }

    fun syncExternalQueue(tracks: List<MediaTrack>, startIndex: Int) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        playGeneration.incrementAndGet()
        playJob?.cancel()
        playJob = null
        pendingRetryJob?.cancel()
        pendingRetryJob = null
        val track = tracks[safeIndex]
        _uiState.update {
            it.copy(
                queue = tracks,
                queueIndex = safeIndex,
                isRadioQueue = false,
                currentTrack = track,
                playerMode = if (track.isVideoItem) PlayerMode.VideoExpanded else PlayerMode.AudioOnly,
                errorMessage = null
            )
        }
        scheduleQueueSave()
    }

    fun persistCurrentQueueSnapshot() {
        val s = _uiState.value
        if (s.queue.isEmpty()) return
        val pos = try {
            mediaController?.currentPosition ?: _playbackTick.value.positionMs
        } catch (_: Exception) { _playbackTick.value.positionMs }
        scope.launch(Dispatchers.IO) {
            runCatching { queuePersistence.save(s.queue, s.queueIndex, pos, s.isPlaying) }
        }
    }

    private fun scheduleQueueSave() {
        queueSaveJob?.cancel()
        queueSaveJob = scope.launch(Dispatchers.IO) {
            delay(1500)
            runCatching {
                val s = _uiState.value
                if (s.queue.isEmpty()) {
                    queuePersistence.clear()
                    return@launch
                }
                val pos = try {
                    mediaController?.currentPosition ?: _playbackTick.value.positionMs
                } catch (_: Exception) { _playbackTick.value.positionMs }
                queuePersistence.save(s.queue, s.queueIndex, pos, s.isPlaying)
            }
        }
    }

    private fun restoreQueueIfNeeded() {
        if (queueRestored) return
        queueRestored = true
        scope.launch(Dispatchers.IO) {
            runCatching {
                val enabled = playerPreferences.queueRestoreEnabled.first()
                if (!enabled) return@launch
                val persisted = queuePersistence.load() ?: return@launch
                if (_uiState.value.queue.isNotEmpty()) return@launch
                if (persisted.tracks.isEmpty()) return@launch
                val musicOnly = com.example.tsuki.data.local.HomePreferences(context).contentMode.first() == com.example.tsuki.data.local.HomePreferences.CONTENT_MODE_MUSIC_ONLY
                val restoreTracks = if (musicOnly) persisted.tracks.filterNot { it.isVideoItem } else persisted.tracks
                if (restoreTracks.isEmpty()) return@launch
                val currentId = persisted.tracks.getOrNull(persisted.index)?.id
                val startIndex = restoreTracks.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
                val resumePlaying = persisted.wasPlaying &&
                    System.currentTimeMillis() - persisted.savedAt < AUTO_RESUME_MS
                withContext(Dispatchers.Main) {
                    playQueue(restoreTracks, startIndex, playAsVideo = if (musicOnly) false else null, resumePositionMs = persisted.positionMs, playWhenReady = resumePlaying)
                }
            }
        }
    }

    fun appendExternalTracks(tracks: List<MediaTrack>) {
        if (tracks.isEmpty()) return
        _uiState.update { it.copy(queue = it.queue + tracks) }
        scheduleQueueSave()
    }

    fun moveQueueItem(from: Int, to: Int) {
        dropPreAppended()
        val state = _uiState.value
        if (from !in state.queue.indices || to !in state.queue.indices || from == to) return
        val newQueue = state.queue.toMutableList().apply { add(to, removeAt(from)) }
        val newIndex = when {
            state.queueIndex == from -> to
            state.queueIndex in (minOf(from, to)..maxOf(from, to)) -> if (from < to) state.queueIndex - 1 else state.queueIndex + 1
            else -> state.queueIndex
        }
        _uiState.update { it.copy(queue = newQueue, queueIndex = newIndex.coerceAtLeast(0)) }
        scheduleQueueSave()
        try {
            val mc = mediaController
            if (mc != null && from in 0 until mc.mediaItemCount && to in 0 until mc.mediaItemCount) {
                mc.moveMediaItem(from, to)
            }
        } catch (_: Exception) {}
    }

    fun removeQueueItem(index: Int): MediaTrack? {
        dropPreAppended()
        val state = _uiState.value
        if (index !in state.queue.indices) return null
        val removed = state.queue[index]
        val newQueue = state.queue.toMutableList().apply { removeAt(index) }
        val newIndex = when {
            newQueue.isEmpty() -> 0
            index < state.queueIndex -> state.queueIndex - 1
            index == state.queueIndex -> index.coerceAtMost(newQueue.lastIndex)
            else -> state.queueIndex
        }
        val newTrack = if (index == state.queueIndex) newQueue.getOrNull(newIndex) else null
        _uiState.update { it.copy(queue = newQueue, queueIndex = newIndex, currentTrack = newTrack ?: it.currentTrack) }
        scheduleQueueSave()
        if (newQueue.isEmpty()) {
            progressJob?.cancel()
            mediaController?.stop()
            mediaController?.clearMediaItems()
            _playbackTick.value = PlaybackTick()
            _uiState.update { it.copy(isPlaying = false, currentTrack = null, queueIndex = 0) }
        } else if (index == state.queueIndex) {
            newTrack?.let { playQueue(newQueue, newIndex, state.isVideoMode) }
        }
        return removed
    }

    fun restoreQueueItem(index: Int, track: MediaTrack) {
        dropPreAppended()
        val state = _uiState.value
        val safeIndex = index.coerceIn(0, state.queue.size)
        val newQueue = state.queue.toMutableList().apply { add(safeIndex, track) }
        val newQueueIndex = if (safeIndex <= state.queueIndex) state.queueIndex + 1 else state.queueIndex
        _uiState.update { it.copy(queue = newQueue, queueIndex = newQueueIndex) }
        scheduleQueueSave()
    }

    fun deduplicateQueue(): Int {
        val state = _uiState.value
        val result = deduplicateQueuePreservingCurrent(state.queue, state.queueIndex)
        if (result.removedCount == 0) return 0
        dropPreAppended()
        _uiState.update { it.copy(queue = result.queue, queueIndex = result.queueIndex) }
        scheduleQueueSave()
        return result.removedCount
    }

    fun addToQueue(track: MediaTrack) {
        dropPreAppended()
        val state = _uiState.value
        if (state.queue.isEmpty()) {
            playQueue(listOf(track), 0, track.isVideoItem)
            return
        }
        val newQueue = state.queue + track
        _uiState.update { it.copy(queue = newQueue) }
        scheduleQueueSave()
    }

    fun playNext(track: MediaTrack) {
        dropPreAppended()
        val state = _uiState.value
        if (state.queue.isEmpty()) {
            playQueue(listOf(track), 0, track.isVideoItem)
            return
        }
        val insertIndex = (state.queueIndex + 1).coerceAtMost(state.queue.size)
        val newQueue = state.queue.toMutableList().apply { add(insertIndex, track) }
        _uiState.update { it.copy(queue = newQueue) }
        scheduleQueueSave()
    }

    private var radioJob: Job? = null

    private fun playMixContents(seedId: String, playAsVideo: Boolean) {
        radioJob?.cancel()
        radioJob = scope.launch(Dispatchers.IO) {
            val startId = _uiState.value.currentTrack?.let { it.videoId ?: it.id }
            try {
                val client = com.example.tsuki.network.TSukiInnerTubeClient.getInstance()
                val contents = if (seedId.startsWith("RD")) client.fetchMixTracks(seedId)
                else client.fetchYouTubePlaylistVideos(seedId)
                Log.i("PlayerController", "playMixContents id=$seedId fetched=${contents.size}")
                withContext(Dispatchers.Main) {
                    val nowId = _uiState.value.currentTrack?.let { it.videoId ?: it.id }
                    if (nowId != startId) return@withContext
                    if (contents.isNotEmpty()) {
                        dropPreAppended()
                        playQueue(contents, 0, playAsVideo)
                    } else {
                        _uiState.update { it.copy(isBuffering = false, errorMessage = context.getString(R.string.pc_playback_error)) }
                    }
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(isBuffering = false) }
                }
            }
        }
    }

    fun playWithRadio(track: MediaTrack, playAsVideo: Boolean = track.isVideoItem) {
        radioJob?.cancel()
        val seedId = track.videoId ?: track.id
        val currentId = _uiState.value.currentTrack?.let { it.videoId ?: it.id }
        val resumeAt = if (currentId == seedId) currentPositionNow().takeIf { it > 2000L } ?: -1L else -1L
        if (!track.isLocal && seedId.length != 11 && (seedId.startsWith("RD") || seedId.startsWith("VL"))) {
            _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
            playMixContents(seedId, playAsVideo)
            return
        }
        playQueue(listOf(track), 0, playAsVideo, resumePositionMs = resumeAt, isRadio = true)
        if (track.isLocal || seedId.length != 11) return
        if (!com.example.tsuki.network.DataSaverNetworkPolicy.shouldAutoExtendQueue(dataSaverActive)) return
        radioJob = scope.launch(Dispatchers.IO) {
            try {
                val (cookie, visitorData, dataSyncId) = currentAuthTriple()
                val related = autoQueueHelper.extendQueue(
                    current = track,
                    existingQueue = listOf(track),
                    forVideo = playAsVideo,
                    cookie = cookie,
                    visitorData = visitorData,
                    dataSyncId = dataSyncId
                )
                if (related.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        val current = _uiState.value
                        val currentId = current.currentTrack?.let { it.videoId ?: it.id }
                        if (currentId == seedId) {
                            val existingIds = setOf(seedId)
                            val uniqueRelated = related.filter { (it.videoId ?: it.id) !in existingIds }
                            val headTrack = current.currentTrack ?: track
                            val newQueue = listOf(headTrack) + uniqueRelated
                            dropPreAppended()
                            _uiState.update { it.copy(queue = newQueue) }
                            prefetchTracks(uniqueRelated)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("PlayerController", "playWithRadio error: ${e.message}")
            }
        }
    }

    fun shuffleQueue() {
        dropPreAppended()
        val state = _uiState.value
        if (state.queue.size < 2) return
        val current = state.currentTrack
        val remaining = state.queue.filter { it.id != current?.id }.shuffled()
        val newQueue = listOfNotNull(current) + remaining
        _uiState.update { it.copy(queue = newQueue, queueIndex = 0) }
    }

    fun clearQueue() {
        TSukiPlaybackService.instance?.endTrackTransition()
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
        _uiState.update { it.copy(queue = emptyList(), queueIndex = 0, queueSourceTitle = null, queueSeedTitle = null, currentTrack = null, isPlaying = false, isRadioQueue = false) }
        try { mediaController?.clearMediaItems(); mediaController?.stop() } catch (e: Exception) { resyncQueueFromPlayer("clearQueue") }
        com.example.tsuki.discord.DiscordPresenceManager.clearAndStop()
        scheduleQueueSave()
    }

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

    @Volatile private var pendingLyricsTrack: MediaTrack? = null

    fun loadLyricsForTrack(track: MediaTrack, forceRefresh: Boolean = false, userOpenedLyrics: Boolean = false) {
        lyricsJob?.cancel()
        val isFg = com.example.tsuki.util.AppForegroundState.isInForeground.value
        val isVid = _uiState.value.isVideoMode
        val skipNetworkForSaver = !forceRefresh && !userOpenedLyrics &&
            !com.example.tsuki.network.DataSaverNetworkPolicy.shouldAutoLoadLyricsOnPlay(dataSaverActive, false)
        if ((!forceRefresh && !isFg && !isVid) || skipNetworkForSaver) {
            pendingLyricsTrack = track
            lyricsJob = scope.launch(Dispatchers.IO) {
                val videoId = track.videoId ?: track.id
                val cachedRaw = runCatching {
                    com.example.tsuki.data.local.LyricsDatabase.getInstance(context).getLyrics(videoId)
                }.getOrNull()
                if (!cachedRaw.isNullOrBlank()) {
                    val parsed = com.example.tsuki.lyrics.LyricsUtils.parseLyrics(cachedRaw)
                    if (_uiState.value.currentTrack?.id == track.id) {
                        _uiState.update { it.copy(lyrics = parsed, lyricsRaw = cachedRaw, isLyricsLoading = false) }
                    }
                    pendingLyricsTrack = null
                } else if (_uiState.value.currentTrack?.id == track.id) {
                    _uiState.update { it.copy(lyrics = emptyList(), lyricsRaw = null, isLyricsLoading = false) }
                }
            }
            return
        }
        pendingLyricsTrack = null
        _uiState.update { it.copy(lyrics = emptyList(), isLyricsLoading = true, lyricsRaw = null) }


        val state = _uiState.value
        val currentIndex = state.queue.indexOfFirst { it.id == track.id }
        if (!dataSaverActive && precacheLyricsEnabled && currentIndex >= 0 && currentIndex + 1 < state.queue.size) {
            val upcoming = state.queue.subList(currentIndex + 1, state.queue.size)
            lyricsPreloadManager.preloadNext(
                tracks = upcoming,
                count = 2,
                preferredProvider = preferredLyricsProvider.takeIf { it != com.example.tsuki.data.local.PlayerPreferences.LYRICS_PROVIDER_AUTO }
            )
        }

        lyricsJob = scope.launch(Dispatchers.IO) {
            val durationSec = if (track.durationSeconds > 0) track.durationSeconds else (track.durationMs / 1000).toInt()
            val videoId = track.videoId ?: track.id
            val rawLyrics = lyricsHelper.getLyrics(
                videoId = videoId,
                title = track.title,
                artist = track.artist,
                durationSeconds = durationSec,
                forceRefresh = forceRefresh,
                preferredProvider = preferredLyricsProvider.takeIf { it != com.example.tsuki.data.local.PlayerPreferences.LYRICS_PROVIDER_AUTO }
            )
            val parsed = com.example.tsuki.lyrics.LyricsUtils.parseLyrics(rawLyrics)
            if (_uiState.value.currentTrack?.id == track.id) {
                _uiState.update {
                    it.copy(
                        lyrics = parsed,
                        lyricsRaw = rawLyrics,
                        isLyricsLoading = false
                    )
                }
            }
        }
    }

    fun ensureLyricsLoadedForVisibleTab() {
        val state = _uiState.value
        val track = state.currentTrack ?: return
        if (state.lyrics.isEmpty() && !state.isLyricsLoading) {
            loadLyricsForTrack(track, forceRefresh = false, userOpenedLyrics = true)
        }
    }

    fun refreshLyrics() {
        _uiState.value.currentTrack?.let { loadLyricsForTrack(it, forceRefresh = true) }
    }

    val availableLyricsProviders: List<String>
        get() = listOf(com.example.tsuki.data.local.PlayerPreferences.LYRICS_PROVIDER_AUTO) + lyricsHelper.availableProviderNames

    fun setPreferredLyricsProvider(name: String) {
        scope.launch {
            playerPreferences.setPreferredLyricsProvider(name)
            _uiState.value.currentTrack?.let { loadLyricsForTrack(it, forceRefresh = true) }
        }
    }

    val audioQualitySetting = playerPreferences.audioQuality
    val dataSaverActiveFlow: StateFlow<Boolean> = com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow

    fun setAudioQualitySetting(quality: String) {
        scope.launch { playerPreferences.setAudioQuality(quality) }
    }

    fun currentEffectiveQuality(): String = com.example.tsuki.network.AudioQualityPolicy.effectiveQuality

    private fun reloadCurrentForQuality() {
        val s = _uiState.value
        val track = s.currentTrack ?: return
        if (track.isLocal) return
        val vid = track.videoId ?: track.id
        if (vid.length != 11 || s.queue.isEmpty()) return
        Log.i("PlayerController", "quality reload vid=$vid effective=${com.example.tsuki.network.AudioQualityPolicy.effectiveQuality}")
        val pos = mediaController?.currentPosition?.takeIf { it > 2000L } ?: 0L
        playQueue(s.queue, s.queueIndex, s.isVideoMode, isRetry = true, resumePositionMs = pos, silentSwap = true, playWhenReady = s.isPlaying)
    }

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

    suspend fun selectAudioOutput(preference: AudioOutputPreference?): Boolean {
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
            val future = controller.sendCustomCommand(command, args)
            return suspendCancellableCoroutine { cont ->
                future.addListener(
                    {
                        val ok = runCatching {
                            future.get().resultCode == SessionResult.RESULT_SUCCESS
                        }.getOrDefault(false)
                        if (cont.isActive) cont.resumeWith(Result.success(ok))
                    },
                    MoreExecutors.directExecutor()
                )
            }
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

    companion object {
        @Volatile private var instance: PlayerController? = null
        fun peekInstance(): PlayerController? = instance
        fun getInstance(context: Context): PlayerController {
            return instance ?: synchronized(this) { instance ?: PlayerController(context.applicationContext).also { instance = it } }
        }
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
