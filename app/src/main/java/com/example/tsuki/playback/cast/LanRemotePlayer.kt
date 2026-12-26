@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.tsuki.playback.cast

import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "LanRemotePlayer"
private const val MAX_VOLUME = 100
private const val INITIAL_VOLUME = 25
private const val VOLUME_STEP = 4
private const val POLL_INTERVAL_MS = 1_000L
private const val LOAD_DEBOUNCE_MS = 80L
private const val COMMAND_SETTLE_MS = 2_000L
private const val POSITION_DRIFT_MS = 1_500L
private const val END_TOLERANCE_MS = 5_000L
private const val LOAD_TIMEOUT_MS = 20_000L
private const val MAX_POLL_FAILURES = 4
private const val RELEASE_TIMEOUT_MS = 3_000L

internal data class LanMedia(
    val url: String,
    val mimeType: String,
    val title: String,
    val artist: String? = null,
    val artworkUrl: String? = null
)

internal enum class LanPlaybackState { STOPPED, BUFFERING, PLAYING, PAUSED }

internal data class LanStatus(
    val state: LanPlaybackState,
    val positionMs: Long? = null,
    val durationMs: Long? = null,
    val volumePercent: Int? = null,
    val failed: Boolean = false
)

internal interface LanController {
    suspend fun connect()
    suspend fun load(media: LanMedia, positionMs: Long)
    suspend fun play()
    suspend fun pause()
    suspend fun stop()
    suspend fun seek(positionMs: Long)
    suspend fun setVolume(percent: Int)
    suspend fun poll(): LanStatus
    fun close()
}

internal fun isNaturalEnd(positionMs: Long, durationMs: Long?): Boolean =
    durationMs == null || positionMs >= durationMs - END_TOLERANCE_MS

internal class LanRemotePlayer(
    private val controller: LanController,
    private val resolveMedia: (MediaItem) -> LanMedia,
    private val onLost: () -> Unit
) : SimpleBasePlayer(Looper.getMainLooper()) {

    private data class Entry(val uid: Long, val item: MediaItem)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val commandMutex = Mutex()
    private var entries = emptyList<Entry>()
    private var nextUid = 0L
    private var index = 0
    private var wantsPlay = false
    private var currentState = Player.STATE_IDLE
    private var basePositionMs = 0L
    private var basePositionAtMs = 0L
    private var knownDurationMs: Long? = null
    private var volumePercent = INITIAL_VOLUME
    private var loopMode = Player.REPEAT_MODE_OFF
    private var shuffle = false
    private var loaded = false
    private var startedPlaying = false
    private var loadStartedAtMs = 0L
    private var lastCommandAtMs = 0L
    private var lastVolumeAtMs = 0L
    private var loadJob: Job? = null
    private var lost = false

    init {
        scope.launch { pollLoop() }
    }

    override fun getState(): State {
        val duration = knownDurationMs
        val playlist = entries.mapIndexed { i, entry ->
            MediaItemData.Builder(entry.uid)
                .setMediaItem(entry.item)
                .setMediaMetadata(entry.item.mediaMetadata)
                .setIsSeekable(true)
                .setDurationUs(if (i == index && duration != null) duration * 1000L else C.TIME_UNSET)
                .build()
        }
        val position = estimatedPositionMs()
        val supplier = if (isAdvancing()) {
            PositionSupplier.getExtrapolating(position, 1f)
        } else {
            PositionSupplier.getConstant(position)
        }
        return State.Builder()
            .setAvailableCommands(COMMANDS)
            .setPlaylist(playlist)
            .setCurrentMediaItemIndex(if (entries.isEmpty()) C.INDEX_UNSET else index)
            .setPlayWhenReady(wantsPlay, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(if (entries.isEmpty()) Player.STATE_IDLE else currentState)
            .setContentPositionMs(supplier)
            .setRepeatMode(loopMode)
            .setShuffleModeEnabled(shuffle)
            .setDeviceInfo(DEVICE_INFO)
            .setDeviceVolume(volumePercent)
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        setPosition(estimatedPositionMs())
        wantsPlay = playWhenReady
        if (currentState == Player.STATE_READY || currentState == Player.STATE_BUFFERING) {
            when {
                loaded -> sendCommand { if (playWhenReady) controller.play() else controller.pause() }
                playWhenReady && loadJob?.isActive != true -> scheduleLoad()
            }
        }
        return done()
    }

    override fun handlePrepare(): ListenableFuture<*> {
        if (currentState == Player.STATE_IDLE && entries.isNotEmpty()) scheduleLoad()
        return done()
    }

    override fun handleStop(): ListenableFuture<*> {
        setPosition(estimatedPositionMs())
        halt()
        return done()
    }

    override fun handleRelease(): ListenableFuture<*> {
        scope.cancel()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(RELEASE_TIMEOUT_MS) { controller.stop() }
            } catch (e: IOException) {
                Log.w(TAG, "stop failed: ${e.message}")
            } finally {
                controller.close()
            }
        }
        return done()
    }

    override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
        loopMode = repeatMode
        return done()
    }

    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> {
        shuffle = shuffleModeEnabled
        return done()
    }

    override fun handleSetMediaItems(
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ): ListenableFuture<*> {
        entries = mediaItems.map { Entry(nextUid++, it) }
        index = startIndex.coerceIn(0, entries.lastIndex.coerceAtLeast(0))
        knownDurationMs = null
        setPosition(startPositionMs)
        reloadOrHalt()
        return done()
    }

    override fun handleAddMediaItems(index: Int, mediaItems: MutableList<MediaItem>): ListenableFuture<*> {
        val wasEmpty = entries.isEmpty()
        entries = entries.toMutableList().apply { addAll(index, mediaItems.map { Entry(nextUid++, it) }) }
        if (!wasEmpty && index <= this.index) this.index += mediaItems.size
        return done()
    }

    override fun handleRemoveMediaItems(fromIndex: Int, toIndex: Int): ListenableFuture<*> {
        val currentUid = entries.getOrNull(index)?.uid
        entries = entries.filterIndexed { i, _ -> i !in fromIndex until toIndex }
        val kept = entries.indexOfFirst { it.uid == currentUid }
        if (kept >= 0) {
            index = kept
        } else {
            index = fromIndex.coerceIn(0, entries.lastIndex.coerceAtLeast(0))
            knownDurationMs = null
            setPosition(0L)
            reloadOrHalt()
        }
        return done()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        if (entries.isEmpty()) return done()
        val changedItem = mediaItemIndex in entries.indices && mediaItemIndex != index
        if (changedItem) {
            index = mediaItemIndex
            knownDurationMs = null
        }
        setPosition(positionMs)
        if (currentState != Player.STATE_IDLE) {
            if (changedItem || !loaded) {
                scheduleLoad()
            } else {
                val target = basePositionMs
                sendCommand { controller.seek(target) }
            }
        }
        return done()
    }

    override fun handleSetDeviceVolume(deviceVolume: Int, flags: Int): ListenableFuture<*> {
        val target = deviceVolume.coerceIn(0, MAX_VOLUME)
        volumePercent = target
        lastVolumeAtMs = SystemClock.elapsedRealtime()
        scope.launch {
            try {
                commandMutex.withLock { if (volumePercent == target) controller.setVolume(target) }
            } catch (e: IOException) {
                Log.w(TAG, "volume failed: ${e.message}")
            }
        }
        return done()
    }

    override fun handleIncreaseDeviceVolume(flags: Int): ListenableFuture<*> =
        handleSetDeviceVolume(volumePercent + VOLUME_STEP, flags)

    override fun handleDecreaseDeviceVolume(flags: Int): ListenableFuture<*> =
        handleSetDeviceVolume(volumePercent - VOLUME_STEP, flags)

    private fun done(): ListenableFuture<*> = Futures.immediateVoidFuture()

    private fun isAdvancing() = wantsPlay && currentState == Player.STATE_READY && startedPlaying

    private fun estimatedPositionMs(): Long {
        val elapsed = if (isAdvancing()) SystemClock.elapsedRealtime() - basePositionAtMs else 0L
        val position = basePositionMs + elapsed
        return knownDurationMs?.let { position.coerceAtMost(it) } ?: position
    }

    private fun setPosition(positionMs: Long) {
        basePositionMs = if (positionMs == C.TIME_UNSET) 0L else positionMs.coerceAtLeast(0L)
        basePositionAtMs = SystemClock.elapsedRealtime()
    }

    private fun reloadOrHalt() {
        if (entries.isEmpty()) halt() else if (currentState != Player.STATE_IDLE) scheduleLoad()
    }

    private fun halt() {
        loadJob?.cancel()
        currentState = Player.STATE_IDLE
        loaded = false
        startedPlaying = false
        sendCommand { controller.stop() }
    }

    private fun scheduleLoad() {
        loadJob?.cancel()
        loaded = false
        startedPlaying = false
        if (!wantsPlay) {
            currentState = Player.STATE_READY
            return
        }
        currentState = Player.STATE_BUFFERING
        loadJob = scope.launch {
            delay(LOAD_DEBOUNCE_MS)
            val item = entries.getOrNull(index)?.item ?: return@launch
            try {
                commandMutex.withLock { controller.load(resolveMedia(item), basePositionMs) }
            } catch (e: IOException) {
                Log.w(TAG, "load failed: ${e.message}")
                fail()
                return@launch
            }
            loaded = true
            loadStartedAtMs = SystemClock.elapsedRealtime()
            lastCommandAtMs = loadStartedAtMs
            if (!wantsPlay) sendCommand { controller.pause() }
        }
    }

    private fun sendCommand(command: suspend () -> Unit) {
        lastCommandAtMs = SystemClock.elapsedRealtime()
        scope.launch {
            try {
                commandMutex.withLock { command() }
            } catch (e: IOException) {
                Log.w(TAG, "command failed: ${e.message}")
            }
            lastCommandAtMs = SystemClock.elapsedRealtime()
        }
    }

    private suspend fun pollLoop() {
        var failures = 0
        while (scope.isActive) {
            delay(POLL_INTERVAL_MS)
            val status = try {
                commandMutex.withLock { controller.poll() }
            } catch (e: IOException) {
                if (++failures >= MAX_POLL_FAILURES) {
                    Log.w(TAG, "receiver unreachable: ${e.message}")
                    fail()
                    return
                }
                continue
            }
            failures = 0
            apply(status)
        }
    }

    private fun apply(status: LanStatus) {
        val now = SystemClock.elapsedRealtime()
        if (status.volumePercent != null && now - lastVolumeAtMs > COMMAND_SETTLE_MS) {
            volumePercent = status.volumePercent.coerceIn(0, MAX_VOLUME)
        }
        if (loaded) applyPlayback(status, now)
        if (!lost) invalidateState()
    }

    private fun applyPlayback(status: LanStatus, now: Long) {
        if (status.failed) {
            fail()
            return
        }
        val settled = now - lastCommandAtMs > COMMAND_SETTLE_MS
        when (status.state) {
            LanPlaybackState.PLAYING, LanPlaybackState.PAUSED -> {
                val playing = status.state == LanPlaybackState.PLAYING
                val estimate = estimatedPositionMs()
                if (!startedPlaying || currentState != Player.STATE_READY) setPosition(estimate)
                if (playing) startedPlaying = true
                currentState = Player.STATE_READY
                if (settled && wantsPlay != playing) {
                    setPosition(estimate)
                    wantsPlay = playing
                }
                if (status.durationMs != null) knownDurationMs = status.durationMs
                val reported = status.positionMs
                if (settled && reported != null && abs(reported - estimate) > POSITION_DRIFT_MS) setPosition(reported)
            }
            LanPlaybackState.BUFFERING -> {
                setPosition(estimatedPositionMs())
                currentState = Player.STATE_BUFFERING
            }
            LanPlaybackState.STOPPED -> when {
                startedPlaying && settled -> onReceiverStopped()
                !startedPlaying && wantsPlay && now - loadStartedAtMs > LOAD_TIMEOUT_MS -> fail()
            }
        }
    }

    private fun onReceiverStopped() {
        val position = estimatedPositionMs()
        setPosition(position)
        loaded = false
        startedPlaying = false
        if (isNaturalEnd(position, knownDurationMs)) {
            currentState = Player.STATE_ENDED
        } else {
            currentState = Player.STATE_READY
            wantsPlay = false
        }
    }

    private fun fail() {
        if (lost) return
        lost = true
        onLost()
    }

    private companion object {
        val DEVICE_INFO: DeviceInfo = DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE)
            .setMinVolume(0)
            .setMaxVolume(MAX_VOLUME)
            .build()

        @Suppress("DEPRECATION")
        val COMMANDS: Player.Commands = Player.Commands.Builder()
            .addAll(
                Player.COMMAND_PLAY_PAUSE,
                Player.COMMAND_PREPARE,
                Player.COMMAND_STOP,
                Player.COMMAND_RELEASE,
                Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                Player.COMMAND_SEEK_BACK,
                Player.COMMAND_SEEK_FORWARD,
                Player.COMMAND_SET_REPEAT_MODE,
                Player.COMMAND_SET_SHUFFLE_MODE,
                Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                Player.COMMAND_GET_TIMELINE,
                Player.COMMAND_GET_METADATA,
                Player.COMMAND_SET_MEDIA_ITEM,
                Player.COMMAND_CHANGE_MEDIA_ITEMS,
                Player.COMMAND_GET_DEVICE_VOLUME,
                Player.COMMAND_SET_DEVICE_VOLUME,
                Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS,
                Player.COMMAND_ADJUST_DEVICE_VOLUME,
                Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS
            )
            .build()
    }
}
