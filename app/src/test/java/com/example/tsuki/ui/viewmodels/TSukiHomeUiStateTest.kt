package com.example.tsuki.ui.viewmodels

import com.example.tsuki.data.local.HomeLayoutMode
import org.junit.Assert.assertEquals
import org.junit.Test

class TSukiHomeUiStateTest {

    @Test
    fun nextHomeLayoutMode_cyclesThroughImmersiveGridCompact() {
        assertEquals(HomeLayoutMode.GRID, nextHomeLayoutMode(HomeLayoutMode.IMMERSIVE))
        assertEquals(HomeLayoutMode.COMPACT, nextHomeLayoutMode(HomeLayoutMode.GRID))
        assertEquals(HomeLayoutMode.IMMERSIVE, nextHomeLayoutMode(HomeLayoutMode.COMPACT))
    }

    @Test
    fun defaultUiState_startsLoadingWithAllCategory() {
        val state = TSukiHomeUiState()
        assertEquals(true, state.isLoading)
        assertEquals("Todos", state.selectedCategory)
        assertEquals(false, state.isOfflineMode)
    }
}
