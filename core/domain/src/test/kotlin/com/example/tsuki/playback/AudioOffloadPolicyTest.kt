package com.example.tsuki.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioOffloadPolicyTest {

    @Test
    fun shouldEnableOffload_allowsOnlyUnprocessedAudioPlayback() {
        assertTrue(
            AudioOffloadPolicy.shouldEnableOffload(
                eqEnabled = false,
                normalizerLevel = 0,
                skipSilenceEnabled = false,
                crossfadeEnabled = false,
                sleepFadeActive = false,
                playbackSpeed = 1.005f,
                playbackPitchSemitones = 0,
                isVideoMode = false
            )
        )
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(true, 0, false, false, false, 1f, 0, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 1, false, false, false, 1f, 0, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, true, false, false, 1f, 0, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, false, true, false, 1f, 0, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, false, false, true, 1f, 0, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, false, false, false, 1.05f, 0, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, false, false, false, 1f, 1, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, false, false, false, 1f, 0, true))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, false, false, false, 1f, 0, false, customDspActive = true))
    }

    @Test
    fun computeProgressPollDelayMs_adaptsToPlaybackAndSponsorState() {
        assertEquals(0L, AudioOffloadPolicy.computeProgressPollDelayMs(false, false, 60_000L, false, false))
        assertEquals(500L, AudioOffloadPolicy.computeProgressPollDelayMs(true, true, 60_000L, false, false))
        assertEquals(500L, AudioOffloadPolicy.computeProgressPollDelayMs(false, false, 60_000L, false, true))
        assertEquals(500L, AudioOffloadPolicy.computeProgressPollDelayMs(false, true, 32_000L, false, false))
        assertEquals(1_000L, AudioOffloadPolicy.computeProgressPollDelayMs(false, true, 60_000L, true, false, nextSponsorSegmentInMs = -1L))
        assertEquals(500L, AudioOffloadPolicy.computeProgressPollDelayMs(false, true, 60_000L, true, false, nextSponsorSegmentInMs = 3_000L))
        assertEquals(3_000L, AudioOffloadPolicy.computeProgressPollDelayMs(false, true, 60_000L, true, false, nextSponsorSegmentInMs = 10_000L))
        assertEquals(3_000L, AudioOffloadPolicy.computeProgressPollDelayMs(false, true, 60_000L, false, false))
    }
}
