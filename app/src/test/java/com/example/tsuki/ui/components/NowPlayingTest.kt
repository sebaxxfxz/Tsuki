package com.example.tsuki.ui.components

import com.example.tsuki.domain.model.MediaTrack
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingTest {
    private fun track(id: String, videoId: String?) = MediaTrack(id = id, title = "t", artist = "a", videoId = videoId)

    @Test
    fun matchesByIdOrVideoId() {
        val now = NowPlaying("a", "v1", true)
        assertTrue(now.matches(track("a", null)))
        assertTrue(now.matches(track("b", "v1")))
        assertFalse(now.matches(track("b", "v2")))
        assertFalse(NowPlaying("a", null, true).matches(track("b", null)))
    }
}
