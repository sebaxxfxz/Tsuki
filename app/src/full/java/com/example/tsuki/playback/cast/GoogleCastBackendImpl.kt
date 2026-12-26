@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.tsuki.playback.cast

import android.content.Context
import android.util.Log
import androidx.media3.cast.RemoteCastPlayer
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "GoogleCastBackend"
private const val ROUTE_PREFIX = "gcast:"
private const val CONNECT_TIMEOUT_MS = 20_000L

class GoogleCastBackendImpl(private val context: Context) : GoogleCastBackend {
    override val isSupported: Boolean by lazy {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }

    private val _discoveredDevices = MutableStateFlow<List<CastDevice>>(emptyList())
    override val discoveredDevices: StateFlow<List<CastDevice>> = _discoveredDevices.asStateFlow()

    override var activeDevice: CastDevice? = null
        private set

    override val receiverHost: String?
        get() = castContext?.sessionManager?.currentCastSession?.castDevice?.inetAddress?.hostAddress

    private val router by lazy { MediaRouter.getInstance(context) }
    private val selector = MediaRouteSelector.Builder()
        .addControlCategory(
            CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
        )
        .build()

    private var castContext: CastContext? = null
    private var remotePlayer: GoogleCastRemotePlayer? = null
    private var initializing = false
    private var discovering = false
    private var pendingConnect: CompletableDeferred<Boolean>? = null
    private var onLost: (() -> Unit)? = null

    private val routeCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes()
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes()
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes()
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) {
            pendingConnect?.complete(true)
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            pendingConnect?.complete(false)
        }

        override fun onSessionEnded(session: CastSession, error: Int) = notifyLost()
        override fun onSessionSuspended(session: CastSession, reason: Int) = notifyLost()
        override fun onSessionStarting(session: CastSession) = Unit
        override fun onSessionEnding(session: CastSession) = Unit
        override fun onSessionResuming(session: CastSession, sessionId: String) = Unit
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = Unit
        override fun onSessionResumeFailed(session: CastSession, error: Int) = Unit
    }

    override fun startDiscovery() {
        if (!isSupported) return
        discovering = true
        val ready = castContext
        if (ready != null) {
            router.addCallback(selector, routeCallback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
            publishRoutes()
            return
        }
        if (initializing) return
        initializing = true
        val executor = Executors.newSingleThreadExecutor()
        CastContext.getSharedInstance(context, executor).addOnCompleteListener { task ->
            initializing = false
            executor.shutdown()
            if (!task.isSuccessful) {
                Log.w(TAG, "CastContext unavailable", task.exception)
                return@addOnCompleteListener
            }
            val initialized = task.result
            initialized.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
            castContext = initialized
            remotePlayer = GoogleCastRemotePlayer(RemoteCastPlayer.Builder(context).build()) {
                castContext?.sessionManager?.currentCastSession?.remoteMediaClient?.idleReason
                    ?: MediaStatus.IDLE_REASON_NONE
            }
            if (discovering) startDiscovery()
        }
    }

    override fun stopDiscovery() {
        discovering = false
        if (castContext != null) router.removeCallback(routeCallback)
    }

    override suspend fun connect(device: CastDevice): Boolean {
        if (castContext == null) return false
        val route = router.routes.firstOrNull { ROUTE_PREFIX + it.id == device.id } ?: return false
        val result = CompletableDeferred<Boolean>()
        pendingConnect = result
        var connected = false
        try {
            router.selectRoute(route)
            connected = withTimeoutOrNull(CONNECT_TIMEOUT_MS) { result.await() } == true
        } finally {
            pendingConnect = null
            if (!connected) endSession()
        }
        if (connected) activeDevice = device
        return connected
    }

    override fun createRemotePlayer(resolveItem: (MediaItem) -> MediaItem, onLost: () -> Unit): Player? {
        if (activeDevice == null) return null
        this.onLost = onLost
        return remotePlayer?.also {
            it.resolveItem = resolveItem
            it.onFailed = ::notifyLost
        }
    }

    override fun disconnect() {
        onLost = null
        activeDevice = null
        remotePlayer?.reset()
        endSession()
    }

    private fun endSession() {
        castContext?.sessionManager?.endCurrentSession(true)
        if (castContext != null) router.unselect(MediaRouter.UNSELECT_REASON_STOPPED)
    }

    private fun notifyLost() {
        val callback = onLost
        onLost = null
        callback?.invoke()
    }

    private fun publishRoutes() {
        _discoveredDevices.value = router.routes
            .filter { !it.isDefault && it.isEnabled && it.matchesSelector(selector) }
            .map { CastDevice(id = ROUTE_PREFIX + it.id, name = it.name, protocol = CastProtocol.GOOGLE_CAST) }
    }
}

private class GoogleCastRemotePlayer(
    private val castPlayer: RemoteCastPlayer,
    private val idleReason: () -> Int
) : ForwardingSimpleBasePlayer(castPlayer) {
    var resolveItem: (MediaItem) -> MediaItem = { it }
    var onFailed: () -> Unit = {}

    private var loadedItem: MediaItem? = null
    private var localRepeatMode = Player.REPEAT_MODE_OFF
    private var localShuffle = false

    init {
        castPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_IDLE && loadedItem != null &&
                    idleReason() == MediaStatus.IDLE_REASON_ERROR
                ) {
                    onFailed()
                }
            }
        })
    }

    fun reset() {
        loadedItem = null
        onFailed = {}
    }

    private fun isFinished(): Boolean = loadedItem != null &&
        castPlayer.playbackState == Player.STATE_IDLE &&
        idleReason() == MediaStatus.IDLE_REASON_FINISHED

    override fun getState(): State {
        val builder = super.getState().buildUpon()
            .setRepeatMode(localRepeatMode)
            .setShuffleModeEnabled(localShuffle)
        if (isFinished()) builder.setPlaybackState(Player.STATE_ENDED)
        return builder.build()
    }

    override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
        localRepeatMode = repeatMode
        return Futures.immediateVoidFuture()
    }

    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> {
        localShuffle = shuffleModeEnabled
        return Futures.immediateVoidFuture()
    }

    override fun handleSetMediaItems(
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ): ListenableFuture<*> {
        val resolved = mediaItems.map(resolveItem)
        loadedItem = resolved.getOrNull(startIndex.coerceAtLeast(0))
        if (startIndex == C.INDEX_UNSET) {
            castPlayer.setMediaItems(resolved)
        } else {
            castPlayer.setMediaItems(resolved, startIndex, startPositionMs)
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleAddMediaItems(index: Int, mediaItems: MutableList<MediaItem>): ListenableFuture<*> {
        castPlayer.addMediaItems(index, mediaItems.map(resolveItem))
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        val item = loadedItem
        if (item != null && isFinished()) {
            castPlayer.setMediaItem(item, positionMs.coerceAtLeast(0L))
            return Futures.immediateVoidFuture()
        }
        return super.handleSeek(mediaItemIndex, positionMs, seekCommand)
    }
}
