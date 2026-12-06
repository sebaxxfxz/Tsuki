package com.example.tsuki.data.scrobble

import kotlinx.serialization.Serializable

enum class ScrobbleService {
    LASTFM,
    LISTENBRAINZ
}

@Serializable
data class ScrobbleTrack(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationSeconds: Long = 0L,
    val timestampSeconds: Long = System.currentTimeMillis() / 1000L
)

@Serializable
data class PendingScrobble(
    val id: Long = 0L,
    val service: ScrobbleService,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationSeconds: Long = 0L,
    val timestampSeconds: Long = 0L,
    val retryCount: Int = 0,
    val createdAtMs: Long = 0L
)

data class ScrobbleResult(
    val isSuccess: Boolean,
    val canRetry: Boolean,
    val errorMessage: String? = null
)

@Serializable
data class ScrobbleCredentials(
    val lastFmEnabled: Boolean = false,
    val lastFmUserConsent: Boolean = false,
    val lastFmSessionKey: String? = null,
    val lastFmUsername: String? = null,
    val lastFmApiKeyOverride: String? = null,
    val lastFmSecretOverride: String? = null,

    val listenBrainzEnabled: Boolean = false,
    val listenBrainzUserConsent: Boolean = false,
    val listenBrainzToken: String? = null,
    val listenBrainzUsername: String? = null,
    val listenBrainzApiUrl: String = "https://api.listenbrainz.org/1/"
)
