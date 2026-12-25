package com.example.tsuki.discord

import android.content.Context
import android.util.Log
import com.example.tsuki.BuildConfig
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.playback.PlayerController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

object DiscordPresenceManager {

    private const val TAG = "DiscordPresenceManager"
    private const val IMAGE_TIMEOUT_MS = 6_000L
    private const val DEBOUNCE_MS = 350L
    private const val MAX_CONSECUTIVE_FAILURES = 3

    private data class PendingRequest(
        val appContext: Context,
        val track: MediaTrack?,
        val positionMs: Long,
        val durationMs: Long,
        val isPlaying: Boolean,
        val isBuffering: Boolean,
        val force: Boolean
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val requestLock = Any()

    private val _runtimeState = MutableStateFlow(DiscordRuntimeState())
    val runtimeState: StateFlow<DiscordRuntimeState> = _runtimeState.asStateFlow()

    @Volatile
    private var lastSnapshotTrack: MediaTrack? = null

    @Volatile
    private var lastSnapshotPosMs: Long = 0L

    @Volatile
    private var lastSnapshotDurMs: Long = 0L

    @Volatile
    private var lastSnapshotPlaying: Boolean = false

    @Volatile
    private var lastSnapshotBuffering: Boolean = false

    @Volatile
    private var latestRequest: PendingRequest? = null

    private var debounceJob: Job? = null
    private var workerJob: Job? = null
    private var idleDisconnectJob: Job? = null

    private var gateway: DiscordGatewayClient? = null
    private var activeToken: String? = null
    private var invalidTokenBlocked: Boolean = false
    private var consecutiveFailures: Int = 0

    private var lastSentTrackId: String? = null
    private var lastSentPlaying: Boolean? = null
    private var lastSentSettingsSig: String? = null
    private var lastAnchorEpochMs: Long = 0L
    private var lastAnchorPosMs: Long = 0L

    fun onTokenUpdated() {
        invalidTokenBlocked = false
        consecutiveFailures = 0
    }

    fun onPlaybackChanged(
        context: Context,
        track: MediaTrack?,
        positionMs: Long,
        durationMs: Long,
        isPlaying: Boolean,
        isBuffering: Boolean = false,
        force: Boolean = false
    ) {
        val appContext = context.applicationContext
        val safePos = positionMs.coerceAtLeast(0L)
        val safeDur = durationMs.coerceAtLeast(0L)
        lastSnapshotTrack = track
        lastSnapshotPosMs = safePos
        lastSnapshotDurMs = safeDur
        lastSnapshotPlaying = isPlaying
        lastSnapshotBuffering = isBuffering

        val mergedForce: Boolean
        synchronized(requestLock) {
            mergedForce = force || (latestRequest?.force == true)
            latestRequest = PendingRequest(
                appContext = appContext,
                track = track,
                positionMs = safePos,
                durationMs = safeDur,
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                force = mergedForce
            )
            debounceJob?.cancel()
            debounceJob = scope.launch {
                if (!mergedForce) {
                    delay(DEBOUNCE_MS)
                }
                ensureWorkerRunning()
            }
        }
    }

    fun refreshFromPlayer(context: Context, force: Boolean = true) {
        val appContext = context.applicationContext
        val controller = PlayerController.peekInstance()
        val ui = controller?.uiState?.value
        val track = ui?.currentTrack ?: lastSnapshotTrack
        val isPlaying = ui?.isPlaying ?: lastSnapshotPlaying
        val isBuffering = ui?.isBuffering ?: lastSnapshotBuffering
        val tick = controller?.playbackTick?.value
        val posMs = tick?.positionMs ?: lastSnapshotPosMs
        val durMs = tick?.durationMs?.takeIf { it > 0L } ?: track?.durationMs ?: lastSnapshotDurMs

        onPlaybackChanged(
            context = appContext,
            track = track,
            positionMs = posMs,
            durationMs = durMs,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            force = force
        )
    }

    fun clearAndStop() {
        synchronized(requestLock) {
            debounceJob?.cancel()
            debounceJob = null
            latestRequest = null
        }
        resetDedupCache()
        scope.launch {
            mutex.withLock {
                val gw = gateway
                if (gw != null && gw.isReady) {
                    runCatching {
                        gw.sendPresenceUpdate(DiscordPresencePayloadBuilder.serializeClearPresence())
                    }
                    Log.d(TAG, "Cleared Discord presence")
                }
                gw?.disconnect()
                gateway = null
                activeToken = null
                _runtimeState.value = DiscordRuntimeState(status = DiscordConnectionStatus.DISCONNECTED)
            }
        }
    }

    private fun ensureWorkerRunning() {
        synchronized(requestLock) {
            if (workerJob?.isActive == true) return
            workerJob = scope.launch {
                while (true) {
                    val req = synchronized(requestLock) {
                        val next = latestRequest
                        latestRequest = null
                        next
                    } ?: break
                    processPlaybackChange(req)
                }
            }
        }
    }

    private suspend fun processPlaybackChange(req: PendingRequest) {
        mutex.withLock {
            try {
                val settings = com.example.tsuki.di.koinGet<DiscordAuthStore>().currentSettings()
                if (!settings.isConnected || !settings.enabled || com.example.tsuki.network.AudioQualityPolicy.isActive()) {
                    disconnectLocked()
                    _runtimeState.value = DiscordRuntimeState(status = DiscordConnectionStatus.DISCONNECTED)
                    return
                }

                val track = req.track
                val trackKey = track?.let { (it.videoId ?: it.id).ifBlank { it.title } }
                if (trackKey != null && trackKey != lastSentTrackId) {
                    consecutiveFailures = 0
                }

                if (invalidTokenBlocked && !req.force) {
                    return
                }
                if (req.force) {
                    invalidTokenBlocked = false
                    consecutiveFailures = 0
                }
                if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES && !req.force) {
                    return
                }

                if (track != null && !req.isPlaying && req.isBuffering && !settings.showWhenPaused) {
                    Log.d(TAG, "Track buffering (${track.title}); keeping gateway warm")
                    return
                }

                if (req.isPlaying) {
                    idleDisconnectJob?.cancel()
                    idleDisconnectJob = null
                } else {
                    scheduleIdleDisconnect()
                }

                if (track == null || (!req.isPlaying && !settings.showWhenPaused)) {
                    resetDedupCache()
                    val gw = gateway
                    if (gw != null && gw.isReady) {
                        gw.sendPresenceUpdate(
                            DiscordPresencePayloadBuilder.serializeClearPresence(settings.onlineStatus)
                        )
                        Log.d(TAG, "Cleared presence (paused/empty)")
                        _runtimeState.value = DiscordRuntimeState(
                            status = DiscordConnectionStatus.CONNECTED,
                            lastError = null,
                            lastTrackTitle = null
                        )
                    } else {
                        _runtimeState.value = DiscordRuntimeState(
                            status = DiscordConnectionStatus.DISCONNECTED,
                            lastError = null,
                            lastTrackTitle = null
                        )
                    }
                    return
                }

                val safeTrackKey = trackKey.orEmpty()
                val sig = DiscordPresencePayloadBuilder.settingsSignature(settings)
                val nowBeforeResolve = System.currentTimeMillis()
                val gwReady = gateway?.isReady == true && activeToken == settings.token

                if (
                    DiscordPresencePayloadBuilder.shouldSkipUpdate(
                        force = req.force,
                        gatewayReady = gwReady,
                        trackId = safeTrackKey,
                        isPlaying = req.isPlaying,
                        settingsSignature = sig,
                        lastTrackId = lastSentTrackId,
                        lastPlaying = lastSentPlaying,
                        lastSettingsSignature = lastSentSettingsSig,
                        lastAnchorEpochMs = lastAnchorEpochMs,
                        lastAnchorPositionMs = lastAnchorPosMs,
                        nowEpochMs = nowBeforeResolve,
                        currentPositionMs = req.positionMs
                    )
                ) {
                    Log.d(TAG, "Skipped duplicate update for ${track.title}")
                    return
                }

                val appId = BuildConfig.DISCORD_APPLICATION_ID

                val resolvedLarge = if (com.example.tsuki.network.AudioQualityPolicy.isActive()) {
                    null
                } else {
                    withTimeoutOrNull(IMAGE_TIMEOUT_MS) {
                        DiscordAssetResolver.resolveImage(
                            accessToken = settings.token,
                            applicationId = appId,
                            imageUrl = track.artworkUrl
                        )
                    }
                }

                val nowMs = System.currentTimeMillis()
                val controller = PlayerController.peekInstance()
                val liveTrack = controller?.uiState?.value?.currentTrack
                val liveKey = liveTrack?.let { (it.videoId ?: it.id).ifBlank { it.title } }
                val liveTick = if (liveKey == safeTrackKey) controller.playbackTick.value else null

                val adjustedPosMs = when {
                    liveTick != null && liveTick.positionMs > 0L -> liveTick.positionMs
                    req.isPlaying -> req.positionMs + (nowMs - nowBeforeResolve).coerceAtLeast(0L)
                    else -> req.positionMs
                }
                val adjustedDurMs = when {
                    liveTick != null && liveTick.durationMs > 0L -> liveTick.durationMs
                    req.durationMs > 0L -> req.durationMs
                    else -> track.durationMs
                }

                val activity = DiscordPresencePayloadBuilder.buildActivity(
                    track = track,
                    positionMs = adjustedPosMs,
                    durationMs = adjustedDurMs,
                    isPlaying = req.isPlaying,
                    settings = settings,
                    defaultApplicationId = BuildConfig.DISCORD_APPLICATION_ID,
                    nowEpochMs = nowMs,
                    resolvedLargeImage = resolvedLarge
                ) ?: return

                val payloadJson = DiscordPresencePayloadBuilder.serializePresenceUpdate(activity)

                var sent = false
                var lastError: Throwable? = null

                for (attempt in 0 until 2) {
                    val ensureResult = ensureConnectedLocked(settings.token, forceReconnect = attempt > 0)
                    if (ensureResult.isFailure) {
                        lastError = ensureResult.exceptionOrNull()
                        continue
                    }
                    val gw = gateway
                    if (gw != null && gw.isReady && gw.sendPresenceUpdate(payloadJson)) {
                        sent = true
                        break
                    }
                    lastError = Exception("No se pudo enviar la presencia")
                    disconnectLocked()
                }

                if (sent) {
                    consecutiveFailures = 0
                    lastSentTrackId = safeTrackKey
                    lastSentPlaying = req.isPlaying
                    lastSentSettingsSig = sig
                    lastAnchorEpochMs = nowMs
                    lastAnchorPosMs = adjustedPosMs
                    Log.d(TAG, "Sent Discord presence for ${track.title} (playing=${req.isPlaying})")
                    _runtimeState.value = DiscordRuntimeState(
                        status = DiscordConnectionStatus.CONNECTED,
                        lastError = null,
                        lastTrackTitle = track.title
                    )
                } else {
                    consecutiveFailures++
                    val errMsg = lastError?.message ?: "Error al conectar con Discord"
                    Log.w(TAG, "Presence update failed ($consecutiveFailures): $errMsg")
                    _runtimeState.value = DiscordRuntimeState(
                        status = DiscordConnectionStatus.ERROR,
                        lastError = errMsg,
                        lastTrackTitle = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                consecutiveFailures++
                Log.w(TAG, "processPlaybackChange error: ${e.message}")
                _runtimeState.value = DiscordRuntimeState(
                    status = DiscordConnectionStatus.ERROR,
                    lastError = e.message,
                    lastTrackTitle = null
                )
            }
        }
    }

    private suspend fun ensureConnectedLocked(token: String, forceReconnect: Boolean): Result<Unit> {
        val current = gateway
        if (!forceReconnect && activeToken == token && current != null && current.isReady) {
            return Result.success(Unit)
        }
        disconnectLocked()
        _runtimeState.value = _runtimeState.value.copy(
            status = DiscordConnectionStatus.CONNECTING,
            lastError = null
        )
        val client = DiscordGatewayClient().apply {
            onInvalidAuth = {
                invalidTokenBlocked = true
                _runtimeState.value = DiscordRuntimeState(
                    status = DiscordConnectionStatus.ERROR,
                    lastError = "Token de Discord inválido o expirado",
                    lastTrackTitle = null
                )
            }
        }
        return try {
            client.connect(token)
            gateway = client
            activeToken = token
            Log.d(TAG, "Discord Gateway connected and READY")
            Result.success(Unit)
        } catch (e: CancellationException) {
            client.disconnect()
            throw e
        } catch (e: Exception) {
            client.disconnect()
            Result.failure(e)
        }
    }

    private fun scheduleIdleDisconnect() {
        if (idleDisconnectJob?.isActive == true) return
        idleDisconnectJob = scope.launch {
            delay(300_000L)
            mutex.withLock {
                if (!lastSnapshotPlaying && gateway != null) {
                    disconnectLocked()
                    _runtimeState.value = DiscordRuntimeState(
                        status = DiscordConnectionStatus.DISCONNECTED,
                        lastError = null,
                        lastTrackTitle = null
                    )
                }
            }
        }
    }

    private fun disconnectLocked() {
        idleDisconnectJob?.cancel()
        idleDisconnectJob = null
        gateway?.disconnect()
        gateway = null
        activeToken = null
        resetDedupCache()
    }

    private fun resetDedupCache() {
        lastSentTrackId = null
        lastSentPlaying = null
        lastSentSettingsSig = null
        lastAnchorEpochMs = 0L
        lastAnchorPosMs = 0L
    }
}
