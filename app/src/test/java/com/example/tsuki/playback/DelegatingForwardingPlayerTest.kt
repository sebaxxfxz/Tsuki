package com.example.tsuki.playback

import com.example.tsuki.playback.audio.DelegatingTargetHolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DelegatingForwardingPlayerTest {

    @Test
    fun initialTargetIsPreserved() {
        val initial = "playerA"
        val holder = DelegatingTargetHolder(initial)
        assertSame(initial, holder.current)
    }

    @Test
    fun shouldSwapReturnsFalseForSameInstance() {
        val player = "playerA"
        val holder = DelegatingTargetHolder(player)
        assertFalse(holder.shouldSwap(player))
    }

    @Test
    fun shouldSwapReturnsFalseForNull() {
        val holder = DelegatingTargetHolder("playerA")
        assertFalse(holder.shouldSwap(null))
    }

    @Test
    fun shouldSwapReturnsTrueForDifferentInstance() {
        val holder = DelegatingTargetHolder("playerA")
        assertTrue(holder.shouldSwap("playerB"))
    }

    @Test
    fun swapExecutesHooksInOrderAndUpdatesTarget() {
        val holder = DelegatingTargetHolder("playerA")
        val order = mutableListOf<String>()

        val swapped = holder.swap(
            newTarget = "playerB",
            onBeforeSwap = { old ->
                order.add("before:$old")
            },
            onAfterSwap = { newTarget ->
                order.add("after:$newTarget")
            }
        )

        assertTrue(swapped)
        assertEquals("playerB", holder.current)
        assertEquals(listOf("before:playerA", "after:playerB"), order)
    }

    @Test
    fun swapReturnsFalseAndSkipsHooksForSameInstance() {
        val player = "playerA"
        val holder = DelegatingTargetHolder(player)
        var hookCalled = false

        val swapped = holder.swap(
            newTarget = player,
            onBeforeSwap = { hookCalled = true },
            onAfterSwap = { hookCalled = true }
        )

        assertFalse(swapped)
        assertFalse(hookCalled)
        assertSame(player, holder.current)
    }

    @Test
    fun consecutiveSwapsUpdateCurrentSequentially() {
        val holder = DelegatingTargetHolder("first")
        holder.swap("second")
        assertEquals("second", holder.current)
        holder.swap("third")
        assertEquals("third", holder.current)
    }
}
