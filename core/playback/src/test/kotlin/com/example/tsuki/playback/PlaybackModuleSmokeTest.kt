package com.example.tsuki.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackModuleSmokeTest {

    @Test
    fun crossfadeAndRetryPolicies_workInPlaybackModule() {
        val policy = YouTubeLoadErrorHandlingPolicy()
        assertTrue(policy.getMinimumLoadableRetryCount(0) >= 0)
        assertFalse(shouldPreAppendNextTrack(crossfadeEnabled = true, crossfadeActive = true, gaplessSameAlbum = true))
        assertTrue(shouldPreAppendNextTrack(crossfadeEnabled = false, crossfadeActive = false, gaplessSameAlbum = false))
        assertEquals(0L, clampSeekTargetMs(-50L, 10_000L))
        val gains = equalPowerGains(0.5f)
        assertTrue(gains.outgoing in 0f..1f && gains.incoming in 0f..1f)
    }
}
