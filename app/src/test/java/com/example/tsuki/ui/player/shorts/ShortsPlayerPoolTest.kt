package com.example.tsuki.ui.player.shorts

import com.example.tsuki.data.local.VideoWatchProgressStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsPlayerPoolTest {

    @Test
    fun slotForMapsWithinPoolBounds() {
        assertEquals(0, ShortsPlayerPool.slotFor(0))
        assertEquals(1, ShortsPlayerPool.slotFor(1))
        assertEquals(2, ShortsPlayerPool.slotFor(2))
        assertEquals(0, ShortsPlayerPool.slotFor(3))
        assertEquals(1, ShortsPlayerPool.slotFor(4))
        assertEquals(2, ShortsPlayerPool.slotFor(5))
    }

    @Test
    fun consecutiveTripletsHaveDistinctSlots() {
        for (page in 1..100) {
            val prevSlot = ShortsPlayerPool.slotFor(page - 1)
            val currentSlot = ShortsPlayerPool.slotFor(page)
            val nextSlot = ShortsPlayerPool.slotFor(page + 1)
            val slots = setOf(prevSlot, currentSlot, nextSlot)
            assertEquals(3, slots.size)
            assertTrue(slots.containsAll(listOf(0, 1, 2)))
        }
    }

    @Test
    fun pipAspectRatioClampingBounds() {
        val minRatio = 1f / 2.39f
        val maxRatio = 2.39f

        val portrait = (9f / 16f).coerceIn(minRatio, maxRatio)
        assertTrue(portrait >= minRatio && portrait <= maxRatio)

        val landscape = (16f / 9f).coerceIn(minRatio, maxRatio)
        assertTrue(landscape >= minRatio && landscape <= maxRatio)

        val extremeTall = (1f / 10f).coerceIn(minRatio, maxRatio)
        assertEquals(minRatio, extremeTall, 0.001f)

        val extremeWide = (10f / 1f).coerceIn(minRatio, maxRatio)
        assertEquals(maxRatio, extremeWide, 0.001f)
    }

    @Test
    fun shortsProgressResumeDecisions() {
        val duration = 60_000L

        assertFalse(VideoWatchProgressStore.shouldResume(300L, duration))
        assertFalse(VideoWatchProgressStore.shouldResume(500L, duration))
        assertTrue(VideoWatchProgressStore.shouldResume(10_000L, duration))
        assertTrue(VideoWatchProgressStore.shouldResume(30_000L, duration))
        assertFalse(VideoWatchProgressStore.shouldResume(59_000L, duration))
        assertFalse(VideoWatchProgressStore.shouldResume(59_500L, duration))
    }

    @Test
    fun shortsWatchedThresholdAtNinetyPercent() {
        val duration = 60_000L

        val halfFraction = VideoWatchProgressStore.calculateProgressFraction(30_000L, duration)
        assertFalse(VideoWatchProgressStore.isWatched(halfFraction))

        val eightyNineFraction = VideoWatchProgressStore.calculateProgressFraction(53_000L, duration)
        assertFalse(VideoWatchProgressStore.isWatched(eightyNineFraction))

        val ninetyFraction = VideoWatchProgressStore.calculateProgressFraction(54_000L, duration)
        assertTrue(VideoWatchProgressStore.isWatched(ninetyFraction))

        val fullFraction = VideoWatchProgressStore.calculateProgressFraction(59_000L, duration)
        assertTrue(VideoWatchProgressStore.isWatched(fullFraction))
    }
}
