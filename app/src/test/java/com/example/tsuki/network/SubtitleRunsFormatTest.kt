package com.example.tsuki.network

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleRunsFormatTest {

    @Test
    fun dropsDuplicateBulletAndBlankRuns() {
        val result = formatSubtitleRuns(listOf("sebaxx", " • ", "26 pistas"))
        assertEquals("sebaxx • 26 pistas", result)
    }

    @Test
    fun handlesLeadingTrailingAndRepeatedSeparators() {
        val result = formatSubtitleRuns(listOf("  •  ", "", "sebaxx", "·", "   ", "200 pistas", "•"))
        assertEquals("sebaxx • 200 pistas", result)
    }

    @Test
    fun handlesAllBlankOrNullRuns() {
        assertEquals("", formatSubtitleRuns(listOf(null, "", "   ", "•", " • ")))
    }

    @Test
    fun cleansCachedPlaylistSubtitles() {
        assertEquals("sebaxx • 26 pistas", cleanCachedSubtitle("sebaxx •  •  • 26 pistas"))
        assertEquals("YouTube Music • 15 canciones", cleanCachedSubtitle("YouTube Music • 15 canciones"))
    }
}
