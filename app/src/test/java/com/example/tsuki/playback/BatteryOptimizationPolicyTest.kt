package com.example.tsuki.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryOptimizationPolicyTest {

    @Test
    fun `offload enabled only when all DSP and video flags are off`() {
        assertTrue(
            AudioOffloadPolicy.shouldEnableOffload(
                eqEnabled = false,
                normalizerLevel = 0,
                skipSilenceEnabled = false,
                crossfadeEnabled = false,
                sleepFadeActive = false,
                playbackSpeed = 1f,
                playbackPitchSemitones = 0,
                isVideoMode = false
            )
        )

        assertFalse(AudioOffloadPolicy.shouldEnableOffload(true, 0, false, false, false, 1f, 0, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 1, false, false, false, 1f, 0, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, true, false, false, 1f, 0, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, false, true, false, 1f, 0, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, false, false, true, 1f, 0, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, false, false, false, 1.25f, 0, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, false, false, false, 1f, 2, false))
        assertFalse(AudioOffloadPolicy.shouldEnableOffload(false, 0, false, false, false, 1f, 0, true))
    }

    @Test
    fun `progress poll delay adapts to foreground background and track tail`() {
        assertEquals(0L, AudioOffloadPolicy.computeProgressPollDelayMs(true, false, 60_000L, false, false))
        assertEquals(500L, AudioOffloadPolicy.computeProgressPollDelayMs(true, true, 60_000L, false, false))
        assertEquals(3_000L, AudioOffloadPolicy.computeProgressPollDelayMs(false, true, 60_000L, false, false))
        assertEquals(1_000L, AudioOffloadPolicy.computeProgressPollDelayMs(false, true, 60_000L, true, false))
        assertEquals(3_000L, AudioOffloadPolicy.computeProgressPollDelayMs(false, true, 60_000L, true, false, 15_000L))
        assertEquals(500L, AudioOffloadPolicy.computeProgressPollDelayMs(false, true, 60_000L, true, false, 2_000L))
        assertEquals(3_000L, AudioOffloadPolicy.computeProgressPollDelayMs(false, true, 60_000L, true, false, Long.MAX_VALUE))
        assertEquals(500L, AudioOffloadPolicy.computeProgressPollDelayMs(false, true, 20_000L, false, false))
        assertEquals(500L, AudioOffloadPolicy.computeProgressPollDelayMs(false, false, 5_000L, false, true))
    }
}
