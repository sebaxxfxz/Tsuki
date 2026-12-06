package com.example.tsuki.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoWatchProgressStoreTest {

    @Test
    fun shouldResumeReturnsFalseWhenPositionAtOrBelow500ms() {
        assertFalse(VideoWatchProgressStore.shouldResume(0L, 120_000L))
        assertFalse(VideoWatchProgressStore.shouldResume(300L, 120_000L))
        assertFalse(VideoWatchProgressStore.shouldResume(500L, 120_000L))
    }

    @Test
    fun shouldResumeReturnsTrueForNormalMidVideoPosition() {
        assertTrue(VideoWatchProgressStore.shouldResume(501L, 120_000L))
        assertTrue(VideoWatchProgressStore.shouldResume(60_000L, 120_000L))
        assertTrue(VideoWatchProgressStore.shouldResume(100_000L, 120_000L))
    }

    @Test
    fun shouldResumeReturnsFalseWhenRemainingAtOrBelow1500ms() {
        assertFalse(VideoWatchProgressStore.shouldResume(119_000L, 120_000L))
        assertFalse(VideoWatchProgressStore.shouldResume(118_500L, 120_000L))
    }

    @Test
    fun shouldResumeReturnsFalseWhenPositionAtOrAbove98Percent() {
        assertFalse(VideoWatchProgressStore.shouldResume(117_600L, 120_000L))
        assertFalse(VideoWatchProgressStore.shouldResume(118_000L, 120_000L))
    }

    @Test
    fun shouldResumeReturnsFalseForOverFourHoursStreams() {
        val fourHoursAndOneSec = (4 * 3600 + 1) * 1000L
        assertFalse(VideoWatchProgressStore.shouldResume(fourHoursAndOneSec, 5 * 3600 * 1000L))
        assertFalse(VideoWatchProgressStore.shouldResume(10_000L, fourHoursAndOneSec))
    }

    @Test
    fun resolveStartPositionRespectsAllowedFlagAndPolicy() {
        assertEquals(0L, VideoWatchProgressStore.resolveStartPosition(60_000L, 120_000L, resumeAllowed = false))
        assertEquals(0L, VideoWatchProgressStore.resolveStartPosition(300L, 120_000L, resumeAllowed = true))
        assertEquals(0L, VideoWatchProgressStore.resolveStartPosition(119_000L, 120_000L, resumeAllowed = true))
        assertEquals(60_000L, VideoWatchProgressStore.resolveStartPosition(60_000L, 120_000L, resumeAllowed = true))
    }

    @Test
    fun calculateProgressFractionBehavesCorrectly() {
        assertNull(VideoWatchProgressStore.calculateProgressFraction(500L, 120_000L))
        assertNull(VideoWatchProgressStore.calculateProgressFraction(60_000L, 0L))

        val quarter = VideoWatchProgressStore.calculateProgressFraction(30_000L, 120_000L)
        assertEquals(0.25f, quarter ?: 0f, 0.001f)

        val completed = VideoWatchProgressStore.calculateProgressFraction(119_000L, 120_000L)
        assertEquals(1.0f, completed ?: 0f, 0.001f)
    }

    @Test
    fun isWatchedReturnsTrueOnlyAtOrAboveNinetyPercent() {
        assertFalse(VideoWatchProgressStore.isWatched(null))
        assertFalse(VideoWatchProgressStore.isWatched(0.50f))
        assertFalse(VideoWatchProgressStore.isWatched(0.89f))
        assertTrue(VideoWatchProgressStore.isWatched(0.90f))
        assertTrue(VideoWatchProgressStore.isWatched(0.95f))
        assertTrue(VideoWatchProgressStore.isWatched(1.0f))
    }
}
