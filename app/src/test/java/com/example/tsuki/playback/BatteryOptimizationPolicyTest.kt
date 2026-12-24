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
}
