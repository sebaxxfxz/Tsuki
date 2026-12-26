package com.example.tsuki.playback.cast

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@Suppress("UNUSED_PARAMETER")
class GoogleCastBackendImpl(context: Context) : GoogleCastBackend {
    override val isSupported = false
    override val discoveredDevices: StateFlow<List<CastDevice>> = MutableStateFlow(emptyList())
    override val activeDevice: CastDevice? = null
    override val receiverHost: String? = null

    override fun startDiscovery() = Unit
    override fun stopDiscovery() = Unit
    override suspend fun connect(device: CastDevice) = false
    override fun createRemotePlayer(resolveItem: (MediaItem) -> MediaItem, onLost: () -> Unit): Player? = null
    override fun disconnect() = Unit
}
