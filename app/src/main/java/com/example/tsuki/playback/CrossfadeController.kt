package com.example.tsuki.playback

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.playback.audio.resolveSystemRoutedDeviceInfo
import com.example.tsuki.playback.audio.DjTransitionFilterAudioProcessor
import com.example.tsuki.playback.audio.SingleClockMixAudioProcessor
import com.example.tsuki.playback.audio.trackSinkLatency
import com.example.tsuki.playback.automix.AutoMixCacheStore
import com.example.tsuki.playback.automix.AutoMixMode
import com.example.tsuki.playback.automix.AutoMixPcmExtractor
import com.example.tsuki.playback.automix.AutoMixPlan
import com.example.tsuki.playback.automix.AutoMixPlanner
import com.example.tsuki.playback.automix.AutoMixTrackFeatures
import com.example.tsuki.playback.automix.NeuralAutoMixEngine
import com.example.tsuki.playback.automix.OfflineTempoStretcher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max
import kotlin.math.min

sealed interface CrossfadeVisualState {
    data object Idle : CrossfadeVisualState
    data class Armed(
        val outgoingTrack: MediaTrack?,
        val incomingTrack: MediaTrack,
        val durationMs: Long,
        val mixStartFraction: Float? = null
    ) : CrossfadeVisualState
    data class Mixing(
        val outgoingTrack: MediaTrack?,
        val incomingTrack: MediaTrack,
        val audioProgress: Float,
        val durationMs: Long,
        val mixStartedElapsedMs: Long,
        val generation: Long,
        val mixLabel: String? = null,
        val effectiveBpm: Float? = null,
        val mixStartFraction: Float? = null
    ) : CrossfadeVisualState
}

@UnstableApi
class CrossfadeController(private val context: Context) {

    interface Host {
        val mediaController: MediaController?
        fun crossfadeNextTrack(): MediaTrack?
        fun crossfadeCurrentTrack(): MediaTrack? = null
        suspend fun resolveAudioUrl(track: MediaTrack): String?
        fun downloadedAudioUrl(track: MediaTrack): String? = null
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
        private const val SINGLE_CLOCK_HANDOFF_MS = 1_500L
        private const val AUTOMIX_TIMEOUT_MS = 4_500L
        private const val PLAN_RESERVE_MS = 12_000L
        private const val SPEED_STEP_MS = 200L
        private const val PRE_ANALYZE_MS = 75_000L
        private const val ANALYSIS_RETRY_MS = 3_000L
        private const val MAX_ANALYSIS_ATTEMPTS = 5
        private const val AUTOMIX_LOOKAHEAD_MS = 35_000L
        private const val DEFAULT_START_LATENCY_MS = 120f
        private const val MIN_START_LATENCY_MS = 40f
        private const val MAX_START_LATENCY_MS = 450f
        private const val START_LATENCY_WEIGHT = 0.5f
        private const val MIX_DECODE_ATTEMPTS = 4
        private const val MIX_DECODE_RETRY_MS = 700L
        private const val MIX_DECODE_SLACK_MS = 5_000L
        private const val LATE_START_MARGIN_MS = 3_000L
        private const val ARM_AHEAD_MS = 2_500L
        private const val MIXER_PROBE_MS = 1_000L
        private const val ARM_TIMEOUT_MS = 8_000L
        private const val SECONDARY_CACHE_FRAGMENT_BYTES = 256L * 1024L
        private const val MAX_START_DRIFT_MS = 40L
        private const val MAX_PHASE_DRIFT_MS = 120L
        private const val PHASE_LOCK_STEP_MS = 240L
    }

    @Volatile var enabled: Boolean = false
    @Volatile var durationMs: Long = 5_000L
    @Volatile var gapless: Boolean = false
    @Volatile var autoMixEnabled: Boolean = false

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
    @Volatile private var secondaryDjFilter: DjTransitionFilterAudioProcessor? = null
    @Volatile private var secondaryMixProcessor: SingleClockMixAudioProcessor? = null
    private val analysisScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var analysisKey: String? = null
    private var analysisAttempts = 0
    private val startLatencies = mutableMapOf<Int?, Float>()
    private var outputType: Int? = null
    private var startLatencyMs: Float
        get() = startLatencies[outputType] ?: DEFAULT_START_LATENCY_MS
        set(value) {
            startLatencies[outputType] = value
        }
    @Volatile private var analysisGeneration = 0L
    private var analysisStartedAt = 0L
    private var analysis: Deferred<Pair<AutoMixTrackFeatures?, AutoMixTrackFeatures?>>? = null

    val lookaheadMs: Long
        get() = (durationMs + PREPARE_AHEAD_MS).let { if (autoMixEnabled) max(it, AUTOMIX_LOOKAHEAD_MS) else it }

    fun wakeLeadMs(remainingMs: Long): Long =
        if (autoMixEnabled && remainingMs > PRE_ANALYZE_MS) PRE_ANALYZE_MS else lookaheadMs

    @Synchronized
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun preAnalyzeTracks(host: Host, current: MediaTrack, next: MediaTrack) {
        val key = "${current.id}->${next.id}"
        if (key != analysisKey) {
            analysisAttempts = 0
            startAnalysis(host, key, current, next)
            return
        }
        val finished = analysis?.takeIf { it.isCompleted } ?: return
        val complete = finished.getCompletionExceptionOrNull() == null &&
            finished.getCompleted().let { it.first != null && it.second != null }
        val waitedMs = SystemClock.elapsedRealtime() - analysisStartedAt
        if (!complete && analysisAttempts < MAX_ANALYSIS_ATTEMPTS && waitedMs >= ANALYSIS_RETRY_MS) {
            startAnalysis(host, key, current, next)
        }
    }

    private fun Host.withLocalAudio(track: MediaTrack): MediaTrack =
        downloadedAudioUrl(track)?.let { track.copy(streamUrl = it) } ?: track

    private fun startAnalysis(
        host: Host,
        key: String,
        current: MediaTrack?,
        next: MediaTrack
    ): Deferred<Pair<AutoMixTrackFeatures?, AutoMixTrackFeatures?>> {
        analysis?.cancel()
        analysisKey = key
        analysisAttempts++
        analysisStartedAt = SystemClock.elapsedRealtime()
        val generation = ++analysisGeneration
        return analysisScope.async {
            try {
                val out = current?.let { AutoMixPcmExtractor.getOrAnalyze(context, host.withLocalAudio(it), isOutro = true) }
                out to AutoMixPcmExtractor.getOrAnalyze(context, host.withLocalAudio(next), isOutro = false)
            } finally {
                if (generation == analysisGeneration) withContext(NonCancellable) { NeuralAutoMixEngine.release() }
            }
        }.also { analysis = it }
    }

    @Synchronized
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun analysisFor(
        host: Host,
        current: MediaTrack?,
        next: MediaTrack
    ): Deferred<Pair<AutoMixTrackFeatures?, AutoMixTrackFeatures?>> {
        val key = "${current?.id}->${next.id}"
        val running = analysis?.takeIf { key == analysisKey && !it.isCancelled }
        if (running != null) {
            if (!running.isCompleted) return running
            val (out, into) = running.getCompletionExceptionOrNull()?.let { null to null } ?: running.getCompleted()
            if (out != null && into != null) return running
        }
        return startAnalysis(host, key, current, next)
    }

    private fun resetDjFilters() {
        TSukiPlaybackService.instance?.singleClockMixProcessor?.cancelAndClear()
        TSukiPlaybackService.instance?.primaryDjFilter?.resetBypass()
        secondaryDjFilter?.resetBypass()
    }

    private fun applyDjFilters(plan: AutoMixPlan, progress: Float) {
        val state = AutoMixPlanner.computeDjFilterState(plan.style, progress, plan.bassSwapPoint)
        TSukiPlaybackService.instance?.primaryDjFilter
            ?.setTransitionState(state.outLowShelfDb, state.outHighPassHz, 1f)
        secondaryDjFilter?.setTransitionState(state.inLowShelfDb, state.inHighPassHz, AutoMixPlanner.computeIncomingTrim(plan.incomingGainTrim, progress))
    }

    fun maybeStart(host: Host, scope: CoroutineScope, position: Long, duration: Long, isVideo: Boolean) {
        if (isActive || !enabled || isVideo || duration <= 0L) return
        if (TSukiPlaybackService.instance?.isCasting == true) return
        val primary = host.mediaController ?: return
        if (!primary.isPlaying) return

        val remaining = duration - position
        if (autoMixEnabled && remaining in MIN_TRACK_TAIL_MS..PRE_ANALYZE_MS) {
            val current = host.crossfadeCurrentTrack()
            val upcoming = host.crossfadeNextTrack()
            if (current != null && upcoming != null) preAnalyzeTracks(host, current, upcoming)
        }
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
        resetDjFilters()
        Log.d(TAG, "abortHard: $reason")
    }

    fun clearSuppression() {
        suppressedMediaId = null
    }

    fun onPrimaryPaused() {
        if (isActive && !handingOff) cancel("primary paused", suppressCurrent = fadeLoopStarted)
    }

    fun cancel(reason: String, suppressCurrent: Boolean = true) {
        job?.cancel()
        job = null
        val wasActive = isActive
        isActive = false
        fadeLoopStarted = false
        handingOff = false
        _visualState.value = CrossfadeVisualState.Idle
        resetDjFilters()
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
            outputType = TSukiPlaybackService.instance?.currentPreferredAudioDevice?.type ?: withContext(Dispatchers.Default) {
                context.getSystemService(android.media.AudioManager::class.java)
                    ?.let { resolveSystemRoutedDeviceInfo(context, it)?.type }
            }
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

            val plan = if (autoMixEnabled) buildAutoMixPlan(host, primary, next) else null
            val mixMs = plan?.mixDurationMs ?: durationMs
            if (plan != null) Log.d(TAG, "AutoMix plan: $plan")
            val mixer = TSukiPlaybackService.instance?.singleClockMixProcessor
            val mixRate = mixer?.currentSampleRate() ?: 0
            val stretched = if (plan?.useSingleClock == true && mixRate > 0) {
                renderMixDeck(host, primary, next, plan, mixRate)
            } else {
                null
            }
            var singleMixer = mixer?.takeIf { stretched != null }
            if (singleMixer != null) {
                Log.d(TAG, "Mixer: single-clock latency=${singleMixer.sinkLatencyMs}")
            } else {
                Log.d(TAG, "Mixer: dual-player useSingleClock=${plan?.useSingleClock} mixer=${mixer != null} rate=$mixRate")
            }
            val baseParameters = withContext(Dispatchers.Main) {
                val parameters = secondaryPlayer.playbackParameters
                if (plan != null) prepareSecondary(secondaryPlayer, plan, stretched, parameters)
                parameters
            }

            val armedLookaheadMs = lookaheadMs
            var mixStartMs = plan?.mixStartOutMs
            val barMs = plan?.takeIf { it.usedNeuralGrid }?.effectiveBpmOut?.let { 240_000.0 / it }
            if (mixStartMs != null && barMs != null) {
                val lateMs = primary.currentPosition + (singleMixer?.sinkLatencyMs ?: 0L) - mixStartMs
                if (lateMs > MAX_PHASE_DRIFT_MS) mixStartMs += (kotlin.math.ceil(lateMs / barMs) * barMs).toLong()
            }
            val phaseLocked = plan?.usedNeuralGrid == true && mixStartMs != null
            var startLeadMs = singleMixer?.sinkLatencyMs ?: if (phaseLocked) startLatencyMs.toLong() else 0L
            var triggerMs = mixStartMs?.let { it - startLeadMs }
            val knownDurationMs = primary.duration
            val startFraction = if (knownDurationMs > 0L) {
                ((mixStartMs ?: (knownDurationMs - mixMs)).toFloat() / knownDurationMs).coerceIn(0.5f, 0.99f)
            } else {
                null
            }
            (_visualState.value as? CrossfadeVisualState.Armed)?.let {
                _visualState.value = it.copy(mixStartFraction = startFraction)
            }
            var startFrame: Long? = null
            var probeStartedAt = 0L
            var probeFrames = 0L
            while (true) {
                val primaryPos = if (phaseLocked) primaryPositionMs(primary) else primary.currentPosition
                val primaryDur = primary.duration
                if (primaryDur <= 0L) break
                val remainingMs = primaryDur - primaryPos - END_GUARD_MS
                if (remainingMs > armedLookaheadMs + 8_000L) {
                    cleanupSecondary()
                    isActive = false
                    fadeLoopStarted = false
                    _visualState.value = CrossfadeVisualState.Idle
                    Log.d(TAG, "Crossfade deferred: user sought back before lookahead window")
                    return
                }
                val armMixer = singleMixer
                if (armMixer != null && mixStartMs != null && triggerMs != null &&
                    primaryPos >= triggerMs - ARM_AHEAD_MS && remainingMs > MIN_TRACK_TAIL_MS
                ) {
                    val now = SystemClock.elapsedRealtime()
                    if (probeStartedAt == 0L) {
                        probeStartedAt = now
                        probeFrames = armMixer.inputFrames
                    } else if (armMixer.inputFrames != probeFrames) {
                        startFrame = armMixer.startFrameFor(mixStartMs, primaryPos)
                        if (startFrame != null || primaryPos >= triggerMs) break
                    } else if (now - probeStartedAt >= MIXER_PROBE_MS + armMixer.sinkLatencyMs) {
                        Log.d(TAG, "Mixer: no PCM reaching the processor, using dual-player")
                        singleMixer = null
                        startLeadMs = startLatencyMs.toLong()
                        triggerMs = mixStartMs - startLeadMs
                        if (plan != null) {
                            withContext(Dispatchers.Main) { prepareSecondary(secondaryPlayer, plan, null, baseParameters) }
                        }
                    }
                } else if (triggerMs != null) {
                    if (primaryPos >= triggerMs || remainingMs <= MIN_TRACK_TAIL_MS) break
                } else if (remainingMs <= mixMs) {
                    break
                }
                if (primary.playbackState == Player.STATE_ENDED) break
                if (!primary.isPlaying) {
                    if (!primary.playWhenReady) throw Exception("Primary paused while waiting for fade window")
                }
                delay(if (triggerMs != null && triggerMs - primaryPos < 60L) 5 else 30)
            }

            val phaseStartMs = mixStartMs ?: 0L
            val readyMixer = singleMixer
            if (readyMixer != null && stretched != null && plan != null) {
                runSingleClockMix(
                    host, primary, secondaryPlayer, next, plan, stretched, readyMixer, startFraction, startFrame, phaseStartMs
                )
            } else {
            fadeLoopStarted = true
            withContext(Dispatchers.Main) {
                if (plan != null) {
                    applyDjFilters(plan, 0f)
                    if (phaseLocked) {
                        val driftMs = (primaryPositionMs(primary) - phaseStartMs + startLeadMs)
                            .coerceIn(-MAX_PHASE_DRIFT_MS, MAX_PHASE_DRIFT_MS)
                        if (driftMs > MAX_START_DRIFT_MS) secondaryPlayer.seekTo(plan.entrySeekMs + driftMs)
                    }
                }
                secondaryPlayer.play()
            }

            val outgoingTrack = host.crossfadeCurrentTrack()
            val fadeStartTime = SystemClock.elapsedRealtime() + startLeadMs
            val primaryDuration = primary.duration
            val initialPos = primary.currentPosition
            var lastPrimaryPos = initialPos
            val actualFadeMs = min(mixMs, (primaryDuration - initialPos - END_GUARD_MS).coerceAtLeast(MIN_TRACK_TAIL_MS))
            val generation = ++mixGeneration
            _visualState.value = CrossfadeVisualState.Mixing(
                outgoingTrack = outgoingTrack,
                incomingTrack = next,
                audioProgress = 0f,
                durationMs = actualFadeMs,
                mixStartedElapsedMs = fadeStartTime,
                generation = generation,
                mixLabel = plan?.let { it.label.orEmpty() },
                effectiveBpm = plan?.effectiveBpmOut ?: plan?.effectiveBpmIn,
                mixStartFraction = startFraction
            )

            var lastSpeedStepAt = fadeStartTime
            var lastPhaseCheckAt = fadeStartTime
            var phaseTrim = 1f
            var latencyMeasured = false
            while (true) {
                val elapsed = SystemClock.elapsedRealtime() - fadeStartTime
                val progress = (elapsed.toFloat() / actualFadeMs).coerceIn(0f, 1f)
                val (gainOut, gainIn) = if (plan != null) {
                    AutoMixPlanner.computeEqualPowerGains(progress)
                } else {
                    equalPowerGains(progress).let { it.outgoing to it.incoming }
                }
                val now = SystemClock.elapsedRealtime()
                var trimChanged = false
                if (plan != null && phaseLocked) {
                    val trim = if (progress >= AutoMixPlanner.TEMPO_RAMP_START) {
                        1f
                    } else if (now - lastPhaseCheckAt >= PHASE_LOCK_STEP_MS) {
                        lastPhaseCheckAt = now
                        val expectedMs = (primaryPositionMs(primary) - phaseStartMs) * plan.startSpeed
                        val errorMs = expectedMs - (secondaryPlayer.currentPosition - plan.entrySeekMs)
                        Log.d(TAG, "Phase error at $elapsed ms: ${errorMs.toInt()} ms (lead $startLeadMs)")
                        if (!latencyMeasured) {
                            latencyMeasured = true
                            learnStartLatency(errorMs)
                        }
                        AutoMixPlanner.computePhaseTrim(errorMs)
                    } else {
                        phaseTrim
                    }
                    trimChanged = trim != phaseTrim
                    phaseTrim = trim
                }
                val speed = if (plan?.mode == AutoMixMode.BEAT_MATCH &&
                    (trimChanged || now - lastSpeedStepAt >= SPEED_STEP_MS)
                ) {
                    lastSpeedStepAt = now
                    baseParameters.speed * AutoMixPlanner.computeSpeedRamp(plan.startSpeed, progress) * phaseTrim
                } else {
                    null
                }
                withContext(Dispatchers.Main) {
                    setOutgoingVolume(primary, gainOut.coerceIn(0f, 1f))
                    secondaryPlayer.volume = gainIn.coerceIn(0f, 1f)
                    if (plan != null) applyDjFilters(plan, progress)
                    if (speed != null) {
                        secondaryPlayer.playbackParameters = PlaybackParameters(speed, baseParameters.pitch)
                    }
                }

                if (progress >= 1f) break

                if (!primary.isPlaying) {
                    if (primary.playbackState == Player.STATE_ENDED || (primaryDuration > 0L && lastPrimaryPos >= primaryDuration - 1500L)) {
                        withContext(Dispatchers.Main) {
                            setOutgoingVolume(primary, 0f)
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
            }

            withContext(Dispatchers.Main) {
                setOutgoingVolume(primary, 0f)
                secondaryPlayer.volume = 1f
                if (secondaryPlayer.playbackParameters != baseParameters) {
                    secondaryPlayer.playbackParameters = baseParameters
                }
                resetDjFilters()
                handingOff = true
            }

            var swapped = false
            try {
                swapped = withContext(Dispatchers.Main) {
                    secondaryListener?.let { secondaryPlayer.removeListener(it) }
                    val didSwap = host.onCrossfadeHandoff(secondaryPlayer, next)
                    if (didSwap) {
                        TSukiPlaybackService.instance?.primaryDjFilter = secondaryDjFilter
                        secondaryDjFilter = null
                        TSukiPlaybackService.instance?.singleClockMixProcessor = secondaryMixProcessor
                        secondaryMixProcessor = null
                        secondaryListener = null
                    } else {
                        secondaryListener?.let { secondaryPlayer.addListener(it) }
                    }
                    didSwap
                }
                if (swapped) {
                    secondary = null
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
        } finally {
            resetDjFilters()
        }
    }

    private suspend fun runSingleClockMix(
        host: Host,
        primary: Player,
        secondaryPlayer: ExoPlayer,
        next: MediaTrack,
        plan: AutoMixPlan,
        stretched: OfflineTempoStretcher.StretchedMixDeck,
        mixer: SingleClockMixAudioProcessor,
        startFraction: Float?,
        startFrame: Long?,
        mixStartMs: Long
    ) {
        val rate = stretched.sampleRate
        val completed = CompletableDeferred<Unit>()
        var mixProgress = 0f
        var fadeMs = 0L
        var lastPrimaryPos = 0L
        withContext(Dispatchers.Main) {
            val fromMs = if (startFrame != null) mixStartMs else primary.currentPosition
            fadeMs = min(
                plan.mixDurationMs,
                (primary.duration - fromMs - END_GUARD_MS - SINGLE_CLOCK_HANDOFF_MS)
                    .coerceAtLeast(MIN_TRACK_TAIL_MS)
            )
            val skippedMs = plan.mixDurationMs - fadeMs
            if (skippedMs > MAX_START_DRIFT_MS) {
                secondaryPlayer.seekTo(plan.entrySeekMs + stretched.sourceDurationMs - skippedMs + startLatencyMs.toLong())
            }
            mixer.armAndStart(
                SingleClockMixAudioProcessor.ArmedMix(
                    incomingPcm = stretched.interleavedPcm,
                    incomingChannels = stretched.channels,
                    mixDurationFrames = fadeMs * rate / 1_000L,
                    style = plan.style,
                    bassSwapPoint = plan.bassSwapPoint,
                    incomingGainTrim = plan.incomingGainTrim,
                    loopBarFrames = ((plan.loopBarMs ?: 0L) * rate / 1_000L).toInt(),
                    startFrame = startFrame,
                    onProgress = { mixProgress = it },
                    onCompleted = { completed.complete(Unit) }
                )
            )
        }
        val playbackSpeed = primary.playbackParameters.speed.coerceAtLeast(0.1f)
        val armedAt = SystemClock.elapsedRealtime()
        while (!mixer.hasStarted()) {
            if (!mixer.isMixing()) throw Exception("Single clock mixer rejected the mix")
            if (SystemClock.elapsedRealtime() - armedAt > ARM_TIMEOUT_MS / playbackSpeed) throw Exception("Single clock mix never started")
            if (!primary.playWhenReady) throw Exception("Primary paused while waiting for the mix")
            delay(HANDOFF_FRAME_MS)
        }
        lastPrimaryPos = primary.currentPosition
        fadeLoopStarted = true
        Log.d(TAG, "Single clock mix started at ${mixer.streamPositionMs()} ms (target $mixStartMs, exact=${startFrame != null})")
        val startedAt = SystemClock.elapsedRealtime()
        _visualState.value = CrossfadeVisualState.Mixing(
            outgoingTrack = host.crossfadeCurrentTrack(),
            incomingTrack = next,
            audioProgress = 0f,
            durationMs = (fadeMs / playbackSpeed).toLong(),
            mixStartedElapsedMs = startedAt + mixer.sinkLatencyMs,
            generation = ++mixGeneration,
            mixLabel = plan.label,
            effectiveBpm = plan.effectiveBpmOut ?: plan.effectiveBpmIn,
            mixStartFraction = startFraction
        )

        var primaryEnded = false
        while (withTimeoutOrNull(FRAME_MS) { completed.await() } == null) {
            if (SystemClock.elapsedRealtime() - startedAt > fadeMs / playbackSpeed + 2_000L) break
            primaryEnded = withContext(Dispatchers.Main) {
                val position = primary.currentPosition
                val ended = primary.playbackState == Player.STATE_ENDED || position < lastPrimaryPos - 1_500L &&
                    primary.currentMediaItem?.mediaId == next.id
                if (!ended) {
                    if (!primary.playWhenReady) throw Exception("Primary stopped playing during fade")
                    if (position < lastPrimaryPos - 1_500L || position > lastPrimaryPos + 4_000L) {
                        throw Exception("Seek detected during fade")
                    }
                    lastPrimaryPos = position
                }
                ended
            }
            if (primaryEnded) break
        }

        Log.d(TAG, "Single clock mix done: completed=${completed.isCompleted} ended=$primaryEnded fadeMs=$fadeMs")
        if (completed.isCompleted) delay(mixer.sinkLatencyMs)
        val playAt = SystemClock.elapsedRealtime()
        val startPosition = withContext(Dispatchers.Main) {
            if (!completed.isCompleted) {
                secondaryPlayer.seekTo(plan.entrySeekMs + (stretched.sourceDurationMs * mixProgress).toLong())
            }
            secondaryPlayer.play()
            secondaryPlayer.currentPosition
        }
        val deadline = SystemClock.elapsedRealtime() + 600L
        while (SystemClock.elapsedRealtime() < deadline &&
            !withContext(Dispatchers.Main) { hasPlaybackPositionAdvanced(startPosition, secondaryPlayer.currentPosition) }
        ) {
            delay(HANDOFF_FRAME_MS)
        }
        if (completed.isCompleted) {
            val advancedMs = withContext(Dispatchers.Main) { secondaryPlayer.currentPosition } - startPosition
            val measuredMs = (SystemClock.elapsedRealtime() - playAt - advancedMs / playbackSpeed)
            Log.d(TAG, "Handoff start latency: ${measuredMs.toInt()} ms (lead ${startLatencyMs.toInt()})")
            learnStartLatency(measuredMs - startLatencyMs)
        }
        val fadeStart = SystemClock.elapsedRealtime()
        while (true) {
            val p = ((SystemClock.elapsedRealtime() - fadeStart).toFloat() / HANDOFF_DURATION_MS).coerceIn(0f, 1f)
            withContext(Dispatchers.Main) {
                setOutgoingVolume(primary, if (primaryEnded) 0f else 1f - p)
                secondaryPlayer.volume = p
            }
            if (p >= 1f) break
            delay(HANDOFF_FRAME_MS)
        }
    }

    private fun prepareSecondary(
        player: ExoPlayer,
        plan: AutoMixPlan,
        stretched: OfflineTempoStretcher.StretchedMixDeck?,
        base: PlaybackParameters
    ) {
        if (stretched == null) {
            val entry = AutoMixPlanner.computeDjFilterState(plan.style, 0f, plan.bassSwapPoint)
            secondaryDjFilter?.setTransitionState(entry.inLowShelfDb, entry.inHighPassHz, plan.incomingGainTrim)
        }
        val seekMs = plan.entrySeekMs + (stretched?.let { it.sourceDurationMs + startLatencyMs.toLong() } ?: 0L)
        if (seekMs > 0L) player.seekTo(seekMs)
        if (stretched == null && plan.mode == AutoMixMode.BEAT_MATCH && plan.startSpeed != 1f) {
            player.playbackParameters = PlaybackParameters(base.speed * plan.startSpeed, base.pitch)
        }
    }

    private suspend fun renderMixDeck(
        host: Host,
        primary: Player,
        next: MediaTrack,
        plan: AutoMixPlan,
        sampleRate: Int
    ): OfflineTempoStretcher.StretchedMixDeck? {
        val source = withContext(Dispatchers.Default) { host.withLocalAudio(next) }
        repeat(MIX_DECODE_ATTEMPTS) { attempt ->
            val region = AutoMixPcmExtractor.decodeMixRegionStereo(
                context, source, plan.entrySeekMs, plan.mixDurationMs + 2_000L
            )
            val deck = region?.let { (pcm, rate) ->
                withContext(Dispatchers.Default) {
                    OfflineTempoStretcher.renderTempoRamp(
                        pcm, rate, sampleRate, plan.startSpeed, plan.mixDurationMs
                    )
                }
            }
            if (deck != null) return deck
            val decodedMs = region?.let { (pcm, rate) -> pcm.size / 2 * 1_000L / rate }
            Log.d(TAG, "Mix deck attempt ${attempt + 1}: decodedMs=$decodedMs mixMs=${plan.mixDurationMs} stretched=false")
            val slackMs = (plan.mixStartOutMs ?: 0L) - primary.currentPosition
            if (slackMs < MIX_DECODE_SLACK_MS) return null
            delay(MIX_DECODE_RETRY_MS)
        }
        return null
    }

    private fun learnStartLatency(errorMs: Float) {
        startLatencyMs = (startLatencyMs + errorMs * START_LATENCY_WEIGHT)
            .coerceIn(MIN_START_LATENCY_MS, MAX_START_LATENCY_MS)
    }

    private fun setOutgoingVolume(primary: Player, volume: Float) {
        (TSukiPlaybackService.instance?.player ?: primary).volume = volume
    }

    private fun primaryPositionMs(primary: Player): Long =
        TSukiPlaybackService.instance?.player?.currentPosition ?: primary.currentPosition

    private suspend fun buildAutoMixPlan(host: Host, primary: Player, next: MediaTrack): AutoMixPlan {
        val (outgoing, budgetMs, outgoingDurationMs) = withContext(Dispatchers.Main) {
            val slack = primary.duration - primary.currentPosition - END_GUARD_MS - durationMs
            Triple(host.crossfadeCurrentTrack(), max(slack - PLAN_RESERVE_MS, AUTOMIX_TIMEOUT_MS).coerceAtMost(slack).coerceAtLeast(0L), primary.duration)
        }
        val pending = analysisFor(host, outgoing, next)
        val features = withTimeoutOrNull(budgetMs) { pending.await() } ?: withContext(Dispatchers.Default) {
            outgoing?.let { AutoMixCacheStore.get(context, it.id, isOutro = true) } to
                AutoMixCacheStore.get(context, next.id, isOutro = false)
        }
        val plan = AutoMixPlanner.plan(features.first, features.second, durationMs, outgoingDurationMs.coerceAtLeast(0L))
        return AutoMixPlanner.reschedule(plan, primary.currentPosition + LATE_START_MARGIN_MS)
    }

    fun releaseSecondaryNow() {
        job?.cancel()
        job = null
        isActive = false
        handingOff = false
        _visualState.value = CrossfadeVisualState.Idle
        resetDjFilters()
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
        val loadControl = AudioBurstLoadControl(15_000, 45_000, 500, 1_500, androidx.media3.common.C.LENGTH_UNSET, 0)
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
            .setCacheWriteDataSinkFactory(
                androidx.media3.datasource.cache.CacheDataSink.Factory()
                    .setCache(cache)
                    .setFragmentSize(SECONDARY_CACHE_FRAGMENT_BYTES)
            )
            .setFlags(androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val mediaSourceFactory = TSukiPlaybackService.createMergedMediaSourceFactory(cacheDataSourceFactory)
        val djFilter = DjTransitionFilterAudioProcessor()
        secondaryDjFilter = djFilter
        val mixProcessor = SingleClockMixAudioProcessor()
        secondaryMixProcessor = mixProcessor
        val renderersFactory = object : androidx.media3.exoplayer.DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): androidx.media3.exoplayer.audio.AudioSink {
                return androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioOutputProvider(com.example.tsuki.playback.audio.BitPerfectMode.outputProvider(context))
                    .setAudioProcessorChain(
                        com.example.tsuki.playback.audio.SafeAudioProcessorChain(
                            arrayOf(
                                djFilter,
                                mixProcessor,
                                com.example.tsuki.playback.audio.SpatialDspAudioProcessor(),
                                com.example.tsuki.playback.audio.SleepFadeAudioProcessor(),
                                com.example.tsuki.playback.audio.NormalizationAudioProcessor()
                            )
                        )
                    )
                    .build()
            }
        }
        val player = ExoPlayer.Builder(context, renderersFactory)
            .experimentalSetDynamicSchedulingEnabled(true)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(androidx.media3.common.C.WAKE_MODE_NETWORK)
            .setLoadControl(loadControl)
            .setSeekBackIncrementMs(5000)
            .setSeekForwardIncrementMs(5000)
            .build()
        player.trackSinkLatency(mixProcessor)
        player.addAnalyticsListener(AudioDiagnosticsListener(player))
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
