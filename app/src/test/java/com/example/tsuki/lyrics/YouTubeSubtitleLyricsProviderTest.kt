package com.example.tsuki.lyrics

import com.example.tsuki.lyrics.providers.YouTubeSubtitleLyricsProvider
import org.junit.Assert.assertEquals
import org.junit.Test

class YouTubeSubtitleLyricsProviderTest {

    @Test
    fun convertVttOrSrtToLrc_preservesHoursAndNumericLyricLines() {
        val srt = """
            1
            00:02:15,250 --> 00:02:18,000
            1999

            2
            01:05:10.500 --> 01:05:14.000
            Late line
        """.trimIndent()

        val expected = """
            [02:15.25] 1999
            [65:10.50] Late line
        """.trimIndent()

        assertEquals(expected, YouTubeSubtitleLyricsProvider.convertVttOrSrtToLrc(srt))
    }
}
