package com.example.tsuki.network

data class QualityOption(
    val label: String,
    val url: String,
    val bitrate: Int,
    val height: Int,
    val isVideoOnly: Boolean = false,
    val fps: Int = 0,
    val isHdr: Boolean = false,
    val codec: String? = null
)

data class AudioTrackOption(
    val label: String,
    val url: String,
    val bitrate: Int = 0,
    val isOriginal: Boolean = false,
    val languageCode: String = "",
    val trackKey: String = "",
    val isAutoDubbed: Boolean = false
)
