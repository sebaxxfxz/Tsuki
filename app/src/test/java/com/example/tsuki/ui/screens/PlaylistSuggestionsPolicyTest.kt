package com.example.tsuki.ui.screens

import com.example.tsuki.domain.model.MediaTrack
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistSuggestionsPolicyTest {

    private fun track(id: String, local: Boolean = false) =
        MediaTrack(id = id, title = id, artist = "a", artworkUrl = null, isLocal = local, videoId = id)

    @Test
    fun excludesExistingAndDuplicates() {
        val result = filterPlaylistSuggestions(listOf(track("a"), track("b"), track("b"), track("c")), setOf("a"))
        assertEquals(listOf("b", "c"), result.map { it.id })
    }

    @Test
    fun capsAtMaxCount() {
        assertEquals(8, filterPlaylistSuggestions((1..20).map { track("t$it") }, emptySet()).size)
    }
}
