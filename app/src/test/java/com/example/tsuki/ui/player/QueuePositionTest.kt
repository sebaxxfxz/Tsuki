package com.example.tsuki.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueuePositionTest {
    @Test
    fun mapsVisibleUpcomingItemsToQueueIndices() {
        val queue = listOf("a", "b", "CURRENT", "c", "d")
        val listItems = listOf("toggle", "b", "a", "header", "c", "d")

        assertEquals("c", queue[upcomingItemToQueueIndex(listItems.indexOf("c"), 4, 2)!!])
        assertEquals("d", queue[upcomingItemToQueueIndex(listItems.indexOf("d"), 4, 2)!!])
        assertNull(upcomingItemToQueueIndex(listItems.indexOf("header"), 4, 2))
        assertNull(upcomingItemToQueueIndex(listItems.indexOf("a"), 4, 2))
    }
}
