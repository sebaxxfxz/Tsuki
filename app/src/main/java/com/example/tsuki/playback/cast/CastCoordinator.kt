@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.tsuki.playback.cast

import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.example.tsuki.playback.PlayerController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "CastCoordinator"
private const val DEFAULT_MIME = "audio/mp4"

class CastCoordinator(
    private val context: Context,
    private val google: GoogleCastBackend,
    private val discovery: LanCastDiscovery,
    private val proxy: LanStreamProxyServer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sessionMutex = Mutex()
    private val _state = MutableStateFlow(CastSessionState())
    val state: StateFlow<CastSessionState> = _state.asStateFlow()

    private var remotePlayer: Player? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    var lastItem: MediaItem? = null
        private set

    private val volumeListener = object : Player.Listener {
        override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) = publishVolume()
    }

    init {
        scope.launch {
            combine(google.discoveredDevices, discovery.devices) { cast, lan -> (cast + lan).sortedBy { it.name.lowercase() } }
                .collect { devices -> _state.update { it.copy(discoveredDevices = devices) } }
        }
    }

    fun startDiscovery() {
        google.startDiscovery()
        discovery.start()
    }

    fun stopDiscovery() {
        google.stopDiscovery()
        discovery.stop()
    }

    suspend fun connect(deviceId: String, onLost: () -> Unit): Player? = sessionMutex.withLock {
        val device = _state.value.discoveredDevices.firstOrNull { it.id == deviceId } ?: return null
        _state.update { it.copy(connectingDeviceId = deviceId) }
        var connected: Player? = null
        try {
            connected = open(device, onLost)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "connect failed: ${e.message}")
        } finally {
            if (connected == null) {
                if (device.protocol == CastProtocol.GOOGLE_CAST) google.disconnect()
                proxy.stop()
            }
            _state.update { it.copy(connectingDeviceId = null) }
        }
        connected?.let {
            remotePlayer = it
            it.addListener(volumeListener)
            acquireLocks()
            _state.update { current -> current.copy(activeDevice = device) }
            publishVolume()
        }
        connected
    }

    fun disconnect() {
        val player = remotePlayer ?: return
        remotePlayer = null
        lastItem = null
        player.removeListener(volumeListener)
        if (_state.value.activeDevice?.protocol == CastProtocol.GOOGLE_CAST) google.disconnect() else player.release()
        releaseLocks()
        _state.update { it.copy(activeDevice = null) }
        scope.launch { sessionMutex.withLock { if (remotePlayer == null) proxy.stop() } }
    }

    fun setVolume(fraction: Float) {
        val player = remotePlayer ?: return
        val max = player.deviceInfo.maxVolume
        player.setDeviceVolume((fraction.coerceIn(0f, 1f) * max).toInt(), 0)
    }

    private suspend fun open(device: CastDevice, onLost: () -> Unit): Player? = when (device.protocol) {
        CastProtocol.GOOGLE_CAST -> {
            val host = if (google.connect(device)) google.receiverHost else null
            if (host == null) {
                null
            } else {
                proxy.start(host)
                google.createRemotePlayer({ resolve(it, device.protocol) }, onLost)
            }
        }
        CastProtocol.DLNA -> openLan(device, DlnaController(device), onLost)
        CastProtocol.FCAST -> openLan(device, FcastController(device), onLost)
    }

    private suspend fun openLan(device: CastDevice, controller: LanController, onLost: () -> Unit): Player {
        var ready = false
        try {
            controller.connect()
            proxy.start(device.host)
            ready = true
        } finally {
            if (!ready) controller.close()
        }
        return LanRemotePlayer(
            controller = controller,
            resolveMedia = { item ->
                val resolved = resolve(item, device.protocol)
                val configuration = requireNotNull(resolved.localConfiguration)
                LanMedia(
                    url = configuration.uri.toString(),
                    mimeType = configuration.mimeType ?: DEFAULT_MIME,
                    title = item.mediaMetadata.title?.toString().orEmpty(),
                    artist = item.mediaMetadata.artist?.toString(),
                    artworkUrl = item.mediaMetadata.artworkUri?.toString()?.takeIf { it.startsWith("http") }
                )
            },
            onLost = onLost
        )
    }

    private fun resolve(item: MediaItem, protocol: CastProtocol): MediaItem {
        lastItem = item
        val audioUrl = item.mediaMetadata.extras?.getString("audio_stream_url")?.takeIf { it.isNotBlank() }
        var uri = audioUrl?.let(Uri::parse) ?: item.localConfiguration?.uri ?: return item
        var mimeType = mimeTypeOf(uri)
        if (protocol == CastProtocol.DLNA && mimeType == "audio/webm") {
            val aacUrl = PlayerController.peekInstance()?.getFreshCachedStream(item.mediaId)?.aacAudioUrl
            if (!aacUrl.isNullOrBlank()) {
                uri = Uri.parse(aacUrl)
                mimeType = DEFAULT_MIME
            }
        }
        return item.buildUpon()
            .setUri(proxy.register(uri, mimeType))
            .setMimeType(mimeType)
            .setCustomCacheKey(null)
            .build()
    }

    private fun mimeTypeOf(uri: Uri): String {
        val declared = when {
            uri.scheme == "content" -> runCatching { context.contentResolver.getType(uri) }.getOrNull()
            uri.isHierarchical -> uri.getQueryParameter("mime")
            else -> null
        }
        val extension = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return (declared ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension))
            ?.takeIf { it.startsWith("audio/") || it.startsWith("video/") }
            ?: DEFAULT_MIME
    }

    private fun publishVolume() {
        val player = remotePlayer ?: return
        val max = player.deviceInfo.maxVolume.coerceAtLeast(1)
        _state.update { it.copy(volume = player.deviceVolume.toFloat() / max) }
    }

    @Suppress("DEPRECATION", "WakelockTimeout")
    private fun acquireLocks() {
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wakeLock = power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tsuki:cast_session")?.apply {
            setReferenceCounted(false)
            acquire()
        }
        wifiLock = wifi?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "tsuki:cast_session")?.apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseLocks() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wifiLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        wifiLock = null
    }
}
