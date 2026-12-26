package com.example.tsuki.playback.cast

import androidx.compose.runtime.Immutable

enum class CastProtocol(val label: String) {
    GOOGLE_CAST("Google Cast"),
    DLNA("DLNA"),
    FCAST("FCast")
}

@Immutable
data class CastDevice(
    val id: String,
    val name: String,
    val protocol: CastProtocol,
    val host: String = "",
    val port: Int = 0,
    val controlUrl: String? = null,
    val renderingControlUrl: String? = null
)

@Immutable
data class CastSessionState(
    val discoveredDevices: List<CastDevice> = emptyList(),
    val activeDevice: CastDevice? = null,
    val connectingDeviceId: String? = null,
    val volume: Float = 0f
)
