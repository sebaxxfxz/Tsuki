package com.example.tsuki.playback.cast

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.flow.StateFlow

interface GoogleCastBackend {
    val isSupported: Boolean
    val discoveredDevices: StateFlow<List<CastDevice>>
    val activeDevice: CastDevice?
    val receiverHost: String?

    fun startDiscovery()
    fun stopDiscovery()
    suspend fun connect(device: CastDevice): Boolean
    fun createRemotePlayer(resolveItem: (MediaItem) -> MediaItem, onLost: () -> Unit): Player?
    fun disconnect()
}
