package com.example.tsuki.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainModelsTest {

    @Test
    fun mediaTrack_computesDurationTextAndDefaultMediaType() {
        val streamTrack = MediaTrack(id = "1", title = "Song", artist = "Artist", durationMs = 185_000L)
        assertEquals(MediaType.STREAM_AUDIO, streamTrack.mediaType)
        assertEquals(185, streamTrack.effectiveDurationSeconds)
        assertEquals("3:05", streamTrack.durationText)

        val localLong = MediaTrack(id = "2", title = "Mix", artist = "DJ", isLocal = true, durationSeconds = 3_661)
        assertEquals(MediaType.LOCAL_AUDIO, localLong.mediaType)
        assertEquals(3_661, localLong.effectiveDurationSeconds)
        assertEquals("1:01:01", localLong.durationText)

        val zero = MediaTrack(id = "3", title = "Unknown", artist = "Artist")
        assertEquals(0, zero.effectiveDurationSeconds)
        assertNull(zero.durationText)
    }

    @Test
    fun lyricsEntry_comparesByTimeAndReportsWordSync() {
        val early = LyricsEntry(time = 1_000L, text = "First")
        val late = LyricsEntry(
            time = 2_000L,
            text = "Second",
            words = listOf(WordTimestamp(text = "Second", startTime = 2.0, endTime = 2.5))
        )
        assertTrue(early < late)
        assertFalse(early.hasWordSync)
        assertTrue(late.hasWordSync)
        assertEquals(0L, LyricsEntry.HEAD_LYRICS_ENTRY.time)
        assertEquals("", LyricsEntry.HEAD_LYRICS_ENTRY.text)
    }
}
