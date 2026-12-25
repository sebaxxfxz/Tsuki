package com.example.tsuki.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerStageTransitionTest {
    @Test
    fun `resolves every stage change to its transition kind`() {
        assertEquals(PlayerStageTransitionKind.OPEN_QUEUE, resolvePlayerStageTransitionKind(0, 2))
        assertEquals(PlayerStageTransitionKind.CLOSE_QUEUE, resolvePlayerStageTransitionKind(2, 0))
        assertEquals(PlayerStageTransitionKind.OPEN_LYRICS, resolvePlayerStageTransitionKind(0, 1))
        assertEquals(PlayerStageTransitionKind.CLOSE_LYRICS, resolvePlayerStageTransitionKind(1, 0))
        assertEquals(PlayerStageTransitionKind.LYRICS_TO_QUEUE, resolvePlayerStageTransitionKind(1, 2))
        assertEquals(PlayerStageTransitionKind.QUEUE_TO_LYRICS, resolvePlayerStageTransitionKind(2, 1))
    }

    @Test
    fun `same tab resolves to none`() {
        for (tab in 0..2) {
            assertEquals(PlayerStageTransitionKind.NONE, resolvePlayerStageTransitionKind(tab, tab))
        }
    }
}
