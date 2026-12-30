package com.example.tsuki.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistSavePolicyTest {

    @Test
    fun normalizedPlaylistId_stripsOnlyLeadingVl() {
        assertEquals("PLabc", normalizedPlaylistId("VLPLabc"))
        assertEquals("PLabVL", normalizedPlaylistId("PLabVL"))
    }

    @Test
    fun canSavePlaylist_onlyAcceptsRemotePlaylistsWithTracks() {
        assertTrue(canSavePlaylist("VLPLabc", isLocalPlaylist = false, hasTracks = true))
        assertFalse(canSavePlaylist("PLabc", isLocalPlaylist = false, hasTracks = false))
        assertFalse(canSavePlaylist("12", isLocalPlaylist = true, hasTracks = true))
        assertFalse(canSavePlaylist("LM", isLocalPlaylist = false, hasTracks = true))
        assertFalse(canSavePlaylist("VLLM", isLocalPlaylist = false, hasTracks = true))
        assertFalse(canSavePlaylist("mood:chill", isLocalPlaylist = false, hasTracks = true))
    }

    @Test
    fun resolveSavedLocalId_matchesWithAndWithoutPrefix() {
        val saved = mapOf("PLabc" to 7L, "PLbad" to "x")
        assertEquals(7L, resolveSavedLocalId(saved, "PLabc"))
        assertEquals(7L, resolveSavedLocalId(saved, "VLPLabc"))
        assertNull(resolveSavedLocalId(saved, "PLother"))
        assertNull(resolveSavedLocalId(saved, "PLbad"))
    }

    @Test
    fun channelPlaylists_shareSavedStateWithDetailScreen() {
        listOf("PLchannel", "OLAK5uy_album").forEach { id ->
            assertTrue(canSavePlaylist(id, isLocalPlaylist = false, hasTracks = true))
            val savedFromChannel = mapOf(normalizedPlaylistId(id) to 3L)
            assertEquals(3L, resolveSavedLocalId(savedFromChannel, "VL$id"))
            val savedFromDetail = mapOf(normalizedPlaylistId("VL$id") to 4L)
            assertEquals(4L, resolveSavedLocalId(savedFromDetail, id))
        }
    }
}
