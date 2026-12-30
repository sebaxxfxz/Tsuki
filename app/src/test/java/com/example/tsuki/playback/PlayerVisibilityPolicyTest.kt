package com.example.tsuki.playback

import com.example.tsuki.VideoDisplayMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerVisibilityPolicyTest {

    private fun resolve(
        current: VideoDisplayMode = VideoDisplayMode.HIDDEN,
        hasTrack: Boolean = true,
        isVideoMode: Boolean = true,
        isPlaying: Boolean = true,
        isOverlayOpen: Boolean = false
    ) = resolveVideoDisplayOnPlayback(current, hasTrack, isVideoMode, isPlaying, isOverlayOpen)

    @Test
    fun expand_picksVideoOrAudioSurface() {
        assertEquals(VideoDisplayMode.EXPANDED, expandedVideoDisplayMode(isVideoMode = true))
        assertEquals(VideoDisplayMode.HIDDEN, expandedVideoDisplayMode(isVideoMode = false))
    }

    @Test
    fun playingVideo_isNeverHidden() {
        assertEquals(VideoDisplayMode.EXPANDED, resolve())
        assertEquals(VideoDisplayMode.CORNER_PIP, resolve(isOverlayOpen = true))
        assertEquals(VideoDisplayMode.CORNER_PIP, resolve(current = VideoDisplayMode.CORNER_PIP))
    }

    @Test
    fun hiddenStaysHidden_whenPausedAudioOrEmpty() {
        assertEquals(VideoDisplayMode.HIDDEN, resolve(isPlaying = false))
        assertEquals(VideoDisplayMode.HIDDEN, resolve(isVideoMode = false))
        assertEquals(VideoDisplayMode.HIDDEN, resolve(hasTrack = false))
    }

    @Test
    fun audioPlayback_restoresDismissedMiniPlayer() {
        assertTrue(shouldRestoreMiniPlayer(isMusicPlaying = true, hasTrack = true, isSheetDismissed = true))
        assertFalse(shouldRestoreMiniPlayer(isMusicPlaying = true, hasTrack = true, isSheetDismissed = false))
        assertFalse(shouldRestoreMiniPlayer(isMusicPlaying = false, hasTrack = true, isSheetDismissed = true))
    }
}
