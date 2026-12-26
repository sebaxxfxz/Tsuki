package com.example.tsuki.playback

import kotlin.math.abs

object AudioOffloadPolicy {

    fun shouldEnableOffload(
        eqEnabled: Boolean,
        normalizerLevel: Int,
        skipSilenceEnabled: Boolean,
        crossfadeEnabled: Boolean,
        sleepFadeActive: Boolean,
        playbackSpeed: Float,
        playbackPitchSemitones: Int,
        isVideoMode: Boolean,
        customDspActive: Boolean = false
    ): Boolean {
        return !eqEnabled &&
            normalizerLevel <= 0 &&
            !skipSilenceEnabled &&
            !crossfadeEnabled &&
            !sleepFadeActive &&
            abs(playbackSpeed - 1f) < 0.01f &&
            playbackPitchSemitones == 0 &&
            !isVideoMode &&
            !customDspActive
    }

    fun computeProgressPollDelayMs(
        isForeground: Boolean,
        isPlaying: Boolean,
        remainingMs: Long,
        hasSponsorSegments: Boolean,
        crossfadeActive: Boolean,
        nextSponsorSegmentInMs: Long = -1L
    ): Long {
        if (!isPlaying && !crossfadeActive) return 0L
        if (isForeground || crossfadeActive) return 500L
        if (remainingMs in 1L..32_000L) return 500L
        if (hasSponsorSegments) {
            if (nextSponsorSegmentInMs < 0L) return 1_000L
            if (nextSponsorSegmentInMs in 1L..4_000L) return 500L
            if (nextSponsorSegmentInMs < Long.MAX_VALUE) {
                return minOf(3_000L, (nextSponsorSegmentInMs - 1_000L).coerceAtLeast(500L))
            }
        }
        return 3_000L
    }
}
