package com.example.tsuki.playback

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundTransitionPolicyTest {

    @Test
    fun endedTransitionGuard_blocksDuplicateForSameGenerationAndMediaId() {
        val guard = EndedTransitionGuard()
        assertTrue(guard.tryClaim(1L, "trackA"))
        assertFalse(guard.tryClaim(1L, "trackA"))
        assertTrue(guard.tryClaim(1L, "trackB"))
        assertFalse(guard.tryClaim(1L, "trackB"))
        assertTrue(guard.tryClaim(2L, "trackB"))
        guard.reset()
        assertTrue(guard.tryClaim(2L, "trackB"))
    }

    @Test
    fun shouldKeepForegroundOnNotificationUpdate_staysTrueDuringTransition() {
        assertTrue(BackgroundTransitionPolicy.shouldKeepForegroundOnNotificationUpdate(true, false))
        assertTrue(BackgroundTransitionPolicy.shouldKeepForegroundOnNotificationUpdate(false, true))
        assertTrue(BackgroundTransitionPolicy.shouldKeepForegroundOnNotificationUpdate(true, true))
        assertFalse(BackgroundTransitionPolicy.shouldKeepForegroundOnNotificationUpdate(false, false))
    }

    @Test
    fun resolvePreLoadPlayerAction_pausesOnlyWhenPlayingNonSilentWithPlayWhenReady() {
        assertEquals(
            PreLoadPlayerAction.PAUSE,
            BackgroundTransitionPolicy.resolvePreLoadPlayerAction(
                isPlaying = true,
                silentSwap = false,
                playWhenReady = true
            )
        )
        assertEquals(
            PreLoadPlayerAction.NONE,
            BackgroundTransitionPolicy.resolvePreLoadPlayerAction(
                isPlaying = false,
                silentSwap = false,
                playWhenReady = true
            )
        )
        assertEquals(
            PreLoadPlayerAction.NONE,
            BackgroundTransitionPolicy.resolvePreLoadPlayerAction(
                isPlaying = true,
                silentSwap = true,
                playWhenReady = true
            )
        )
        assertEquals(
            PreLoadPlayerAction.NONE,
            BackgroundTransitionPolicy.resolvePreLoadPlayerAction(
                isPlaying = true,
                silentSwap = false,
                playWhenReady = false
            )
        )
    }

    @Test
    fun shouldResetPositionAfterAutoTransition_skipsSeekAtStartAndResetsWhenPastThreshold() {
        assertFalse(
            BackgroundTransitionPolicy.shouldResetPositionAfterAutoTransition(
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                isRecentCrossfadeHandoff = false,
                currentPositionMs = 0L
            )
        )
        assertFalse(
            BackgroundTransitionPolicy.shouldResetPositionAfterAutoTransition(
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                isRecentCrossfadeHandoff = false,
                currentPositionMs = 1_000L
            )
        )
        assertTrue(
            BackgroundTransitionPolicy.shouldResetPositionAfterAutoTransition(
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                isRecentCrossfadeHandoff = false,
                currentPositionMs = 1_001L
            )
        )
        assertTrue(
            BackgroundTransitionPolicy.shouldResetPositionAfterAutoTransition(
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT,
                isRecentCrossfadeHandoff = false,
                currentPositionMs = 5_000L
            )
        )
        assertFalse(
            BackgroundTransitionPolicy.shouldResetPositionAfterAutoTransition(
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                isRecentCrossfadeHandoff = true,
                currentPositionMs = 5_000L
            )
        )
        assertFalse(
            BackgroundTransitionPolicy.shouldResetPositionAfterAutoTransition(
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED,
                isRecentCrossfadeHandoff = false,
                currentPositionMs = 5_000L
            )
        )
    }

    @Test
    fun shouldRetryStreamExtraction_respectsBoundsOnlineAndGeneration() {
        assertTrue(
            BackgroundTransitionPolicy.shouldRetryStreamExtraction(
                attempt = 0,
                maxRetries = 2,
                isOnline = true,
                sameGeneration = true
            )
        )
        assertTrue(
            BackgroundTransitionPolicy.shouldRetryStreamExtraction(
                attempt = 1,
                maxRetries = 2,
                isOnline = true,
                sameGeneration = true
            )
        )
        assertFalse(
            BackgroundTransitionPolicy.shouldRetryStreamExtraction(
                attempt = 2,
                maxRetries = 2,
                isOnline = true,
                sameGeneration = true
            )
        )
        assertFalse(
            BackgroundTransitionPolicy.shouldRetryStreamExtraction(
                attempt = 0,
                maxRetries = 2,
                isOnline = false,
                sameGeneration = true
            )
        )
        assertFalse(
            BackgroundTransitionPolicy.shouldRetryStreamExtraction(
                attempt = 0,
                maxRetries = 2,
                isOnline = true,
                sameGeneration = false
            )
        )
    }

    @Test
    fun shouldAbortCrossfadeNotifyEnded_isInverseOfCallerHandlesAdvance() {
        assertFalse(BackgroundTransitionPolicy.shouldAbortCrossfadeNotifyEnded(callerHandlesAdvance = true))
        assertTrue(BackgroundTransitionPolicy.shouldAbortCrossfadeNotifyEnded(callerHandlesAdvance = false))
    }

    @Test
    fun shouldStopServiceOnTaskRemoved_keepsAliveWhenPlayingBufferingOrTransitioning() {
        assertFalse(
            BackgroundTransitionPolicy.shouldStopServiceOnTaskRemoved(
                isPlaying = true,
                playWhenReady = true,
                playbackState = Player.STATE_READY,
                isTransitioningTrack = false
            )
        )
        assertFalse(
            BackgroundTransitionPolicy.shouldStopServiceOnTaskRemoved(
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_BUFFERING,
                isTransitioningTrack = false
            )
        )
        assertFalse(
            BackgroundTransitionPolicy.shouldStopServiceOnTaskRemoved(
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_ENDED,
                isTransitioningTrack = true
            )
        )
        assertTrue(
            BackgroundTransitionPolicy.shouldStopServiceOnTaskRemoved(
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_READY,
                isTransitioningTrack = false
            )
        )
        assertTrue(
            BackgroundTransitionPolicy.shouldStopServiceOnTaskRemoved(
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_IDLE,
                isTransitioningTrack = false
            )
        )
        assertTrue(
            BackgroundTransitionPolicy.shouldStopServiceOnTaskRemoved(
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_ENDED,
                isTransitioningTrack = false
            )
        )
    }

    @Test
    fun shouldAutoSkipAfterFinalFailure_skipsInBackgroundButNotOnNetworkOrVideo() {
        assertTrue(
            BackgroundTransitionPolicy.shouldAutoSkipAfterFinalFailure(
                isVideoMode = false,
                isInForeground = true,
                isNetworkError = false,
                isOnline = true
            )
        )
        assertTrue(
            BackgroundTransitionPolicy.shouldAutoSkipAfterFinalFailure(
                isVideoMode = false,
                isInForeground = false,
                isNetworkError = false,
                isOnline = true
            )
        )
        assertFalse(
            BackgroundTransitionPolicy.shouldAutoSkipAfterFinalFailure(
                isVideoMode = false,
                isInForeground = false,
                isNetworkError = true,
                isOnline = true
            )
        )
        assertFalse(
            BackgroundTransitionPolicy.shouldAutoSkipAfterFinalFailure(
                isVideoMode = false,
                isInForeground = false,
                isNetworkError = false,
                isOnline = false
            )
        )
        assertFalse(
            BackgroundTransitionPolicy.shouldAutoSkipAfterFinalFailure(
                isVideoMode = true,
                isInForeground = true,
                isNetworkError = false,
                isOnline = true
            )
        )
    }
}
