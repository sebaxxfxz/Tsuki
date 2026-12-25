package com.example.tsuki.ui.viewmodels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsUiStateTest {

    @Test
    fun searchMatcher_matchesTitleAndSubtitleCaseInsensitively() {
        assertTrue(SettingsSearchMatcher.matches("audio", "Audio Quality", "Choose bitrate"))
        assertTrue(SettingsSearchMatcher.matches("BITRATE", "Audio Quality", "Choose bitrate"))
        assertTrue(SettingsSearchMatcher.matches("  quality  ", "Audio Quality", null))
        assertFalse(SettingsSearchMatcher.matches("   ", "Audio Quality", "Choose bitrate"))
        assertFalse(SettingsSearchMatcher.matches("video", "Audio Quality", "Choose bitrate"))
        assertTrue(SettingsSearchMatcher.matches("carátula", "caratula inmersiva"))
        assertTrue(SettingsSearchMatcher.matches("musica", "Solo Música"))
    }

    @Test
    fun cacheFormatting_formatsUnlimitedMegabytesAndGigabytes() {
        assertNull(SettingsSearchMatcher.formatCacheLimitMb(-1))
        assertNull(SettingsSearchMatcher.formatCacheLimitMb(0))
        assertEquals("512 MB", SettingsSearchMatcher.formatCacheLimitMb(512))
        assertEquals("1 GB", SettingsSearchMatcher.formatCacheLimitMb(1024))
        assertEquals("2 GB", SettingsSearchMatcher.formatCacheLimitMb(2048))
        assertEquals("1500 MB", SettingsSearchMatcher.formatCacheLimitMb(1500))
    }

    @Test
    fun usedCacheFormatting_switchesToGigabytesAt1024Mb() {
        assertEquals("0 MB", SettingsSearchMatcher.formatUsedCacheMb(0))
        assertEquals("512 MB", SettingsSearchMatcher.formatUsedCacheMb(512))
        assertEquals("1.0 GB", SettingsSearchMatcher.formatUsedCacheMb(1024))
        assertEquals("1.5 GB", SettingsSearchMatcher.formatUsedCacheMb(1536))
    }
}
