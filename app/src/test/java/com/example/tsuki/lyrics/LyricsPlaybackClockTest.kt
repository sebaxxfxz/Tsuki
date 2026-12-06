package com.example.tsuki.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LyricsPlaybackClockTest {

    private val msToNs = 1_000_000L

    @Test
    fun normalAdvanceTracksSourceWithinTolerance() {
        val clock = LyricsPlaybackClock()
        var nowNs = 1_000L * msToNs
        var pos = clock.update(sourcePositionMs = 0L, sampleTimeNanos = nowNs, speed = 1f, isAdvancing = true)
        for (step in 1..10) {
            nowNs += 100L * msToNs
            pos = clock.update(sourcePositionMs = step * 100L, sampleTimeNanos = nowNs, speed = 1f, isAdvancing = true)
        }
        assertTrue("Expected ~1000ms, got $pos", abs(pos - 1000L) <= 5L)
    }

    @Test
    fun backwardDriftConvergesWithoutStayingAhead() {
        val clock = LyricsPlaybackClock()
        var nowNs = 1_000L * msToNs
        clock.update(sourcePositionMs = 5000L, sampleTimeNanos = nowNs, speed = 1f, isAdvancing = true)
        nowNs += 16L * msToNs
        val ahead = clock.update(sourcePositionMs = 5005L, sampleTimeNanos = nowNs, speed = 1f, isAdvancing = true)
        assertTrue(ahead < 5016L)

        var pos = ahead
        var source = 5005L
        for (i in 1..12) {
            nowNs += 16L * msToNs
            source += 14L
            pos = clock.update(sourcePositionMs = source, sampleTimeNanos = nowNs, speed = 1f, isAdvancing = true)
            assertTrue("Drift exceeded 35ms: pos=$pos source=$source", abs(pos - source) <= 35L)
        }
        assertTrue("Expected convergence near $source, got $pos", abs(pos - source) <= 10L)
    }

    @Test
    fun largeBackwardJumpSnapsImmediatelyToSource() {
        val clock = LyricsPlaybackClock()
        var nowNs = 1_000L * msToNs
        clock.update(sourcePositionMs = 10_000L, sampleTimeNanos = nowNs, speed = 1f, isAdvancing = true)
        nowNs += 50L * msToNs
        val pos = clock.update(sourcePositionMs = 9950L, sampleTimeNanos = nowNs, speed = 1f, isAdvancing = true)
        assertEquals(9950L, pos)

        nowNs += 16L * msToNs
        val snapBackwardWithinMonotonicSource = clock.update(
            sourcePositionMs = 9951L,
            sampleTimeNanos = nowNs + 80L * msToNs,
            speed = 1f,
            isAdvancing = true
        )
        assertEquals(9951L, snapBackwardWithinMonotonicSource)
    }

    @Test
    fun pausedReturnsExactSourcePosition() {
        val clock = LyricsPlaybackClock()
        val nowNs = 1_000L * msToNs
        clock.update(sourcePositionMs = 4000L, sampleTimeNanos = nowNs, speed = 1f, isAdvancing = true)
        val paused = clock.update(
            sourcePositionMs = 4123L,
            sampleTimeNanos = nowNs + 500L * msToNs,
            speed = 1f,
            isAdvancing = false
        )
        assertEquals(4123L, paused)
    }

    @Test
    fun playbackSpeedMultipliesProjectionAndConverges() {
        val clock = LyricsPlaybackClock()
        var nowNs = 1_000L * msToNs
        clock.update(sourcePositionMs = 1000L, sampleTimeNanos = nowNs, speed = 1.5f, isAdvancing = true)
        var pos = 1000L
        for (step in 1..10) {
            nowNs += 100L * msToNs
            pos = clock.update(
                sourcePositionMs = 1000L + (step * 150L),
                sampleTimeNanos = nowNs,
                speed = 1.5f,
                isAdvancing = true
            )
        }
        assertTrue("Expected ~2500ms, got $pos", abs(pos - 2500L) <= 5L)
    }

    @Test
    fun clampsToDurationMsWhenProvided() {
        val clock = LyricsPlaybackClock()
        var nowNs = 1_000L * msToNs
        clock.update(sourcePositionMs = 9900L, sampleTimeNanos = nowNs, speed = 1f, isAdvancing = true, durationMs = 10_000L)
        nowNs += 300L * msToNs
        val pos = clock.update(
            sourcePositionMs = 9900L,
            sampleTimeNanos = nowNs,
            speed = 1f,
            isAdvancing = true,
            durationMs = 10_000L
        )
        assertEquals(10_000L, pos)
    }
}
