package com.example.tsuki.data.scrobble

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ScrobbleCoordinator private constructor(context: Context) {

    companion object {
        @Volatile
        private var instance: ScrobbleCoordinator? = null

        fun getInstance(context: Context): ScrobbleCoordinator =
            instance ?: synchronized(this) {
                instance ?: ScrobbleCoordinator(context.applicationContext).also { instance = it }
            }
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val credentialsStore = ScrobbleCredentialsStore.getInstance(context)
    private val dbHelper = ScrobbleDatabaseHelper(context)
    private val lastFmClient = LastFmScrobbleClient()
    private val listenBrainzClient = ListenBrainzScrobbleClient()

    private val recentScrobbles = mutableListOf<ScrobbleTrack>()
    private val historyLock = Mutex()

    fun onTrackStarted(title: String, artist: String, album: String? = null, durationMs: Long = 0L) {
        val creds = credentialsStore.credentials.value
        val track = ScrobbleTrack(
            title = title,
            artist = artist,
            album = album,
            durationSeconds = durationMs / 1000L,
            timestampSeconds = System.currentTimeMillis() / 1000L
        )

        scope.launch {
            if (creds.lastFmEnabled && creds.lastFmUserConsent && !creds.lastFmSessionKey.isNullOrBlank()) {
                val apiKey = creds.lastFmApiKeyOverride ?: LastFmScrobbleClient.DEFAULT_API_KEY
                val secret = creds.lastFmSecretOverride ?: LastFmScrobbleClient.DEFAULT_API_SECRET
                lastFmClient.updateNowPlaying(track, creds.lastFmSessionKey, apiKey, secret)
            }
            if (creds.listenBrainzEnabled && creds.listenBrainzUserConsent && !creds.listenBrainzToken.isNullOrBlank()) {
                listenBrainzClient.updateNowPlaying(track, creds.listenBrainzToken, creds.listenBrainzApiUrl)
            }
        }
    }

    fun onPlaybackProgress(
        title: String,
        artist: String,
        album: String? = null,
        listenedMs: Long,
        durationMs: Long,
        timestampSeconds: Long = System.currentTimeMillis() / 1000L
    ) {
        if (!ScrobbleRuleEvaluator.shouldScrobble(listenedMs, durationMs)) return

        val track = ScrobbleTrack(
            title = title,
            artist = artist,
            album = album,
            durationSeconds = durationMs / 1000L,
            timestampSeconds = timestampSeconds
        )

        scope.launch {
            val isDup = historyLock.withLock {
                if (ScrobbleRuleEvaluator.isDuplicate(track, recentScrobbles)) {
                    true
                } else {
                    recentScrobbles.add(track)
                    if (recentScrobbles.size > 50) {
                        recentScrobbles.removeAt(0)
                    }
                    false
                }
            }
            if (isDup) return@launch

            val creds = credentialsStore.credentials.value

            if (creds.lastFmEnabled && creds.lastFmUserConsent && !creds.lastFmSessionKey.isNullOrBlank()) {
                val apiKey = creds.lastFmApiKeyOverride ?: LastFmScrobbleClient.DEFAULT_API_KEY
                val secret = creds.lastFmSecretOverride ?: LastFmScrobbleClient.DEFAULT_API_SECRET
                val result = lastFmClient.scrobble(track, creds.lastFmSessionKey, apiKey, secret)
                if (!result.isSuccess && result.canRetry) {
                    dbHelper.enqueue(ScrobbleService.LASTFM, track)
                }
            }

            if (creds.listenBrainzEnabled && creds.listenBrainzUserConsent && !creds.listenBrainzToken.isNullOrBlank()) {
                val result = listenBrainzClient.scrobble(track, creds.listenBrainzToken, creds.listenBrainzApiUrl)
                if (!result.isSuccess && result.canRetry) {
                    dbHelper.enqueue(ScrobbleService.LISTENBRAINZ, track)
                }
            }

            flushPendingQueue()
        }
    }

    suspend fun flushPendingQueue(): Int = withContext(Dispatchers.IO) {
        val creds = credentialsStore.credentials.value
        val pending = dbHelper.fetchPending(limit = 30)
        var processedCount = 0

        for (item in pending) {
            val track = ScrobbleTrack(
                title = item.title,
                artist = item.artist,
                album = item.album,
                durationSeconds = item.durationSeconds,
                timestampSeconds = item.timestampSeconds
            )

            val result = when (item.service) {
                ScrobbleService.LASTFM -> {
                    if (creds.lastFmEnabled && creds.lastFmUserConsent && !creds.lastFmSessionKey.isNullOrBlank()) {
                        val apiKey = creds.lastFmApiKeyOverride ?: LastFmScrobbleClient.DEFAULT_API_KEY
                        val secret = creds.lastFmSecretOverride ?: LastFmScrobbleClient.DEFAULT_API_SECRET
                        lastFmClient.scrobble(track, creds.lastFmSessionKey, apiKey, secret)
                    } else {
                        null
                    }
                }
                ScrobbleService.LISTENBRAINZ -> {
                    if (creds.listenBrainzEnabled && creds.listenBrainzUserConsent && !creds.listenBrainzToken.isNullOrBlank()) {
                        listenBrainzClient.scrobble(track, creds.listenBrainzToken, creds.listenBrainzApiUrl)
                    } else {
                        null
                    }
                }
            }

            if (result == null) {
                continue
            }

            if (result.isSuccess) {
                dbHelper.delete(item.id)
                processedCount++
            } else if (!result.canRetry || item.retryCount >= 10) {
                dbHelper.delete(item.id)
            } else {
                dbHelper.incrementRetry(item.id)
            }
        }
        processedCount
    }
}
