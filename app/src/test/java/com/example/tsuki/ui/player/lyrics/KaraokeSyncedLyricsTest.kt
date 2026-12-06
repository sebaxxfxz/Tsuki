package com.example.tsuki.ui.player.lyrics

import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.WordTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KaraokeSyncedLyricsTest {

    @Test
    fun toSyncedLyrics_mixedLyricsKeepsPlainLines() {
        val entries = listOf(
            LyricsEntry(
                time = 10_000L,
                text = "Hold me",
                words = listOf(
                    WordTimestamp(text = "Hold ", startTime = 10.0, endTime = 11.0),
                    WordTimestamp(text = "me", startTime = 11.0, endTime = 12.0)
                )
            ),
            LyricsEntry(time = -1L, text = "Plain one"),
            LyricsEntry(time = -1L, text = "Plain two")
        )

        val synced = entries.toSyncedLyrics()
        assertEquals(3, synced.lines.size)
        val starts = synced.lines.map { it.start }
        assertTrue("Expected strictly increasing starts, got $starts", starts[0] < starts[1] && starts[1] < starts[2])
    }

    @Test
    fun toSyncedLyrics_mixedLyricsWithPrefixPlainLinesKeepsAllLinesMonotonic() {
        val entries = listOf(
            LyricsEntry(time = -1L, text = "Intro one"),
            LyricsEntry(time = -1L, text = "Intro two"),
            LyricsEntry(
                time = 10_000L,
                text = "Verse",
                words = listOf(WordTimestamp(text = "Verse", startTime = 10.0, endTime = 12.0))
            )
        )

        val synced = entries.toSyncedLyrics()
        assertEquals(3, synced.lines.size)
        val starts = synced.lines.map { it.start }
        assertTrue("Expected strictly increasing starts, got $starts", starts[0] < starts[1] && starts[1] < starts[2])
    }

    @Test
    fun toSyncedLyrics_plainLyricsProducesEmptySyncedLyrics() {
        val entries = listOf(
            LyricsEntry(time = -1L, text = "Plain A"),
            LyricsEntry(time = -1L, text = "Plain B")
        )
        val synced = entries.toSyncedLyrics()
        assertTrue(synced.lines.isEmpty())
    }

    @Test
    fun hasTimedLyrics_handlesNegativeAllZeroAndSingleZero() {
        assertFalse(
            listOf(
                LyricsEntry(time = -1L, text = "A"),
                LyricsEntry(time = -1L, text = "B")
            ).hasTimedLyrics()
        )
        assertFalse(
            listOf(
                LyricsEntry(time = 0L, text = "A"),
                LyricsEntry(time = 0L, text = "B"),
                LyricsEntry(time = 0L, text = "C")
            ).hasTimedLyrics()
        )
        assertTrue(listOf(LyricsEntry(time = 0L, text = "Only")).hasTimedLyrics())
        assertTrue(
            listOf(
                LyricsEntry(time = 0L, text = "A"),
                LyricsEntry(time = 3000L, text = "B")
            ).hasTimedLyrics()
        )
    }
}
