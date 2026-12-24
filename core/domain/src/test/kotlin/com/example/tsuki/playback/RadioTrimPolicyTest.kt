package com.example.tsuki.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioTrimPolicyTest {

    @Test
    fun countToDropFromFront_respectsBoundaries() {
        assertEquals(0, RadioTrimPolicy.countToDropFromFront(currentIndex = 0, queueSize = 0))
        assertEquals(0, RadioTrimPolicy.countToDropFromFront(currentIndex = 0, queueSize = 100))
        assertEquals(0, RadioTrimPolicy.countToDropFromFront(currentIndex = 99, queueSize = 100))
        assertEquals(0, RadioTrimPolicy.countToDropFromFront(currentIndex = 100, queueSize = 120))
        assertEquals(0, RadioTrimPolicy.countToDropFromFront(currentIndex = 119, queueSize = 120))
        assertEquals(0, RadioTrimPolicy.countToDropFromFront(currentIndex = 100, queueSize = 121))
        assertEquals(1, RadioTrimPolicy.countToDropFromFront(currentIndex = 101, queueSize = 121))
        assertEquals(20, RadioTrimPolicy.countToDropFromFront(currentIndex = 120, queueSize = 121))
        assertEquals(47, RadioTrimPolicy.countToDropFromFront(currentIndex = 147, queueSize = 200))
        assertEquals(99, RadioTrimPolicy.countToDropFromFront(currentIndex = 199, queueSize = 200))
        assertEquals(0, RadioTrimPolicy.countToDropFromFront(currentIndex = 200, queueSize = 200))
        assertEquals(0, RadioTrimPolicy.countToDropFromFront(currentIndex = -1, queueSize = 200))
    }

    @Test
    fun afterFrontRemoved_matchesPositionalIds() {
        val queue = listOf("a", "b", "c", "d")
        assertEquals(queue, RadioTrimPolicy.afterFrontRemoved(queue, emptyList()) { it })
        assertEquals(listOf("c", "d"), RadioTrimPolicy.afterFrontRemoved(queue, listOf("a", "b")) { it })
        assertNull(RadioTrimPolicy.afterFrontRemoved(queue, listOf("b", "a")) { it })
        assertNull(RadioTrimPolicy.afterFrontRemoved(queue, listOf("a", "b", "c", "d", "e")) { it })
    }

    @Test
    fun pruneIfNeeded_onlyPrunesRadioQueuesAboveLimit() {
        val queue = (0 until 150).map { "t$it" }
        val nonRadio = RadioTrimPolicy.pruneIfNeeded(queue, currentIndex = 130, isRadioQueue = false)
        assertEquals(0, nonRadio.droppedCount)
        assertEquals(150, nonRadio.queue.size)
        assertEquals(130, nonRadio.queueIndex)

        val radio = RadioTrimPolicy.pruneIfNeeded(queue, currentIndex = 130, isRadioQueue = true)
        assertEquals(30, radio.droppedCount)
        assertEquals(120, radio.queue.size)
        assertEquals(100, radio.queueIndex)
        assertEquals("t130", radio.queue[radio.queueIndex])
    }
}
