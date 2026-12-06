package com.example.tsuki.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmoothSliderPositionTest {

    @Test
    fun bluetoothJitterBehindDisplayed_neverJumpsBackwards() {
        var displayed = 10_520L
        val jitteredSample = 10_380L
        for (i in 0 until 10) {
            val next = advanceSmoothSliderPosition(
                currentDisplayedMs = displayed,
                targetSampleMs = jitteredSample,
                deltaFrameMs = 16L,
                playbackSpeed = 1f,
                durationMs = 180_000L,
                isPlaying = true,
                isBuffering = false
            )
            assertTrue("Expected monotonic >= $displayed, got $next", next >= displayed)
            displayed = next
        }
    }

    @Test
    fun bufferingStall_doesNotDriftForward() {
        val next = advanceSmoothSliderPosition(
            currentDisplayedMs = 20_000L,
            targetSampleMs = 20_000L,
            deltaFrameMs = 33L,
            playbackSpeed = 1f,
            durationMs = 180_000L,
            isPlaying = true,
            isBuffering = true
        )
        assertEquals(20_000L, next)
    }

    @Test
    fun explicitSeekBackwardAndForward_snapsImmediately() {
        val back = advanceSmoothSliderPosition(
            currentDisplayedMs = 60_000L,
            targetSampleMs = 45_000L,
            deltaFrameMs = 16L,
            playbackSpeed = 1f,
            durationMs = 180_000L,
            isPlaying = true,
            isBuffering = false
        )
        assertEquals(45_000L, back)

        val forward = advanceSmoothSliderPosition(
            currentDisplayedMs = 45_000L,
            targetSampleMs = 80_000L,
            deltaFrameMs = 16L,
            playbackSpeed = 1f,
            durationMs = 180_000L,
            isPlaying = true,
            isBuffering = false
        )
        assertEquals(80_000L, forward)
    }

    @Test
    fun sampleAheadWithinTolerance_catchesUpSmoothly() {
        val next = advanceSmoothSliderPosition(
            currentDisplayedMs = 10_000L,
            targetSampleMs = 10_200L,
            deltaFrameMs = 16L,
            playbackSpeed = 1f,
            durationMs = 180_000L,
            isPlaying = true,
            isBuffering = false
        )
        assertTrue(next in 10_017L..10_200L)
    }
}
