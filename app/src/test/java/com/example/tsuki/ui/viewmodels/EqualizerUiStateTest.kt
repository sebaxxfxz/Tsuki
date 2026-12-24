package com.example.tsuki.ui.viewmodels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerUiStateTest {

    @Test
    fun normalizePresetKey_mapsLegacySpanishNamesAndPreservesModernKeys() {
        assertEquals("flat", EqualizerPresets.normalizePresetKey("Plano"))
        assertEquals("classical", EqualizerPresets.normalizePresetKey("Clásica"))
        assertEquals("electronic", EqualizerPresets.normalizePresetKey("Electrónica"))
        assertEquals("hiphop", EqualizerPresets.normalizePresetKey("hiphop"))
        assertEquals("custom", EqualizerPresets.normalizePresetKey("custom"))
    }

    @Test
    fun visiblePresetKeys_includesCustomOnlyWhenSelected() {
        val customList = EqualizerPresets.visiblePresetKeys("custom")
        assertEquals("custom", customList.first())
        assertTrue(customList.contains("flat"))

        val presetList = EqualizerPresets.visiblePresetKeys("rock")
        assertFalse(presetList.contains("custom"))
        assertEquals("flat", presetList.first())
    }

    @Test
    fun musicPlayerTrackUiState_defaultsToIdleUnfavoritedNotDownloaded() {
        val state = MusicPlayerTrackUiState()
        assertFalse(state.isFavorite)
        assertFalse(state.isDownloaded)
        assertFalse(state.isDownloading)
        assertEquals(null, state.downloadProgress)
    }
}
