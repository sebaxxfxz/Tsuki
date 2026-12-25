package com.example.tsuki.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class BackgroundTrackerScheduleTest {

    private fun sleep(
        position: Long = 0L,
        duration: Long = 200_000L,
        sponsor: Long? = null,
        crossfadeLead: Long = 0L,
        prebufferLead: Long = 30_000L,
        speed: Float = 1f
    ) = computeBackgroundSleepMs(position, duration, sponsor, crossfadeLead, prebufferLead, speed)

    @Test
    fun `sleeps until next sponsor segment`() {
        assertEquals(10_000L, sleep(position = 20_000L, sponsor = 30_000L))
        assertEquals(500L, sleep(position = 30_000L, sponsor = 30_000L))
    }

    @Test
    fun `sleeps until crossfade window`() {
        assertEquals(12_000L, sleep(position = 175_000L, crossfadeLead = 13_000L, prebufferLead = 30_000L))
        assertEquals(10_000L, sleep(position = 175_000L, crossfadeLead = 0L, prebufferLead = 15_000L))
    }

    @Test
    fun `caps long waits while milestones remain`() {
        assertEquals(30_000L, sleep(position = 0L))
    }

    @Test
    fun `sleeps to track end when no milestones remain`() {
        assertEquals(14_000L, sleep(position = 186_000L, prebufferLead = 15_000L))
    }

    @Test
    fun `scales by playback speed`() {
        assertEquals(20_000L, sleep(position = 0L, sponsor = 30_000L, speed = 1.5f))
        assertEquals(15_000L, sleep(position = 0L, sponsor = 30_000L, speed = 2f))
        assertEquals(10_000L, sleep(position = 20_000L, sponsor = 30_000L, speed = 0.75f))
    }

    @Test
    fun `handles unknown duration`() {
        assertEquals(1_000L, sleep(duration = 0L))
        assertEquals(5_000L, sleep(duration = -1L, sponsor = 5_000L))
    }
}
