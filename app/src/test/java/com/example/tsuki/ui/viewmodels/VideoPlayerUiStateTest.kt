package com.example.tsuki.ui.viewmodels

import com.example.tsuki.domain.model.MediaTrack
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoPlayerUiStateTest {

    private fun track(id: String) = MediaTrack(id = id, title = "Video $id", artist = "Ch", artworkUrl = null, videoId = id)

    @Test
    fun mergeUniqueRelated_excludesCurrentVideoAndDeduplicates() {
        val existing = listOf(track("v1"), track("v2"))
        val incoming = listOf(track("cur"), track("v2"), track("v3"), track("v3"))
        val merged = VideoPlayerFormatters.mergeUniqueRelated(existing, incoming, currentVideoId = "cur")
        assertEquals(listOf("v1", "v2", "v3"), merged.map { it.id })
    }

    @Test
    fun formatCount_formatsThousandsAndMillions() {
        assertEquals("950", VideoPlayerFormatters.formatCount(950))
        assertEquals("1.5K", VideoPlayerFormatters.formatCount(1_500))
        assertEquals("2.3M", VideoPlayerFormatters.formatCount(2_300_000))
    }

    @Test
    fun formatTime_formatsMinutesAndHours() {
        assertEquals("0:00", VideoPlayerFormatters.formatTime(-500L))
        assertEquals("3:05", VideoPlayerFormatters.formatTime(185_000L))
        assertEquals("1:02:09", VideoPlayerFormatters.formatTime(3_729_000L))
    }
}
