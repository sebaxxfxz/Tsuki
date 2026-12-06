package com.example.tsuki.data.scrobble

import kotlin.math.abs

object ScrobbleRuleEvaluator {

    const val MIN_TRACK_DURATION_MS = 30_000L
    const val MAX_REQUIRED_LISTEN_MS = 180_000L

    fun shouldScrobble(listenedMs: Long, durationMs: Long): Boolean {
        if (durationMs < MIN_TRACK_DURATION_MS) return false
        val halfDuration = durationMs / 2L
        val threshold = if (halfDuration < MAX_REQUIRED_LISTEN_MS) halfDuration else MAX_REQUIRED_LISTEN_MS
        return listenedMs >= threshold
    }

    fun isDuplicate(
        track: ScrobbleTrack,
        recentHistory: List<ScrobbleTrack>,
        windowSeconds: Long = 60L
    ): Boolean {
        val normalizedTitle = track.title.trim().lowercase()
        val normalizedArtist = track.artist.trim().lowercase()

        return recentHistory.any { past ->
            past.title.trim().lowercase() == normalizedTitle &&
                past.artist.trim().lowercase() == normalizedArtist &&
                abs(track.timestampSeconds - past.timestampSeconds) < windowSeconds
        }
    }
}
