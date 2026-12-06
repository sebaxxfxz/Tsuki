package com.example.tsuki.spotify

import kotlinx.coroutines.flow.MutableStateFlow

object SpotifyDeepLinkBus {
    val pendingSpotifyUrl = MutableStateFlow<String?>(null)
}
