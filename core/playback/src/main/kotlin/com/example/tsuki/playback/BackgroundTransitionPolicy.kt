package com.example.tsuki.playback

import androidx.media3.common.Player

enum class PreLoadPlayerAction {
    NONE,
    PAUSE
}

class EndedTransitionGuard {
    @Volatile private var lastClaimedGeneration: Long = Long.MIN_VALUE
    @Volatile private var lastClaimedMediaId: String? = null

    @Synchronized
    fun tryClaim(generation: Long, mediaId: String?): Boolean {
        if (generation == lastClaimedGeneration && mediaId == lastClaimedMediaId) {
            return false
        }
        lastClaimedGeneration = generation
        lastClaimedMediaId = mediaId
        return true
    }

    @Synchronized
    fun reset() {
        lastClaimedGeneration = Long.MIN_VALUE
        lastClaimedMediaId = null
    }
}

object BackgroundTransitionPolicy {
    const val TRANSITION_WAKELOCK_TIMEOUT_MS = 15_000L
    const val AUTO_TRANSITION_SEEK_RESET_THRESHOLD_MS = 1_000L
    const val MAX_EXTRACTION_RETRIES = 2

    fun shouldKeepForegroundOnNotificationUpdate(
        startInForegroundRequired: Boolean,
        isTransitioningTrack: Boolean
    ): Boolean = startInForegroundRequired || isTransitioningTrack

    fun shouldStopServiceOnTaskRemoved(
        isPlaying: Boolean,
        playWhenReady: Boolean,
        playbackState: Int,
        isTransitioningTrack: Boolean
    ): Boolean = !isPlaying && !isTransitioningTrack && !(playWhenReady && playbackState == Player.STATE_BUFFERING)

    fun shouldAutoSkipAfterFinalFailure(
        isVideoMode: Boolean,
        isInForeground: Boolean,
        isNetworkError: Boolean,
        isOnline: Boolean
    ): Boolean = !isVideoMode && isInForeground && !isNetworkError && isOnline

    fun resolvePreLoadPlayerAction(
        isPlaying: Boolean,
        silentSwap: Boolean,
        playWhenReady: Boolean
    ): PreLoadPlayerAction {
        return if (isPlaying && !silentSwap && playWhenReady) {
            PreLoadPlayerAction.PAUSE
        } else {
            PreLoadPlayerAction.NONE
        }
    }

    fun shouldResetPositionAfterAutoTransition(
        reason: Int,
        isRecentCrossfadeHandoff: Boolean,
        currentPositionMs: Long
    ): Boolean {
        return shouldResetPositionOnTransition(reason, isRecentCrossfadeHandoff) &&
            currentPositionMs > AUTO_TRANSITION_SEEK_RESET_THRESHOLD_MS
    }

    fun shouldRetryStreamExtraction(
        attempt: Int,
        maxRetries: Int,
        isOnline: Boolean,
        sameGeneration: Boolean
    ): Boolean = sameGeneration && isOnline && attempt < maxRetries

    fun shouldAbortCrossfadeNotifyEnded(
        callerHandlesAdvance: Boolean
    ): Boolean = !callerHandlesAdvance
}
