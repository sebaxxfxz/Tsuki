package com.example.tsuki.playback

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class YouTubeLoadErrorHandlingPolicyTest {

    @Test
    fun loadErrorPolicy_failsFastOn403And410AndCapsTransientRetryDelay() {
        assertTrue(YouTubeLoadErrorHandlingPolicy.isFailFastHttpStatus(403))
        assertTrue(YouTubeLoadErrorHandlingPolicy.isFailFastHttpStatus(410))
        assertFalse(YouTubeLoadErrorHandlingPolicy.isFailFastHttpStatus(503))
        assertFalse(YouTubeLoadErrorHandlingPolicy.isFailFastHttpStatus(429))
        assertFalse(YouTubeLoadErrorHandlingPolicy.shouldFailFast(IOException("timeout")))
        assertEquals(C.TIME_UNSET, YouTubeLoadErrorHandlingPolicy.capRetryDelayMs(C.TIME_UNSET))
        assertEquals(1_000L, YouTubeLoadErrorHandlingPolicy.capRetryDelayMs(1_000L))
        assertEquals(2_000L, YouTubeLoadErrorHandlingPolicy.capRetryDelayMs(5_000L))
    }
}
