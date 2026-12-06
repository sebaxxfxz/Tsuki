package com.example.tsuki.ui.player.lyrics

import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.lyrics.LyricsUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsAlignmentHelperTest {

    @Test
    fun findActiveLyricEntryIndex_handlesEmptyBeforeFirstMidAndAfterLast() {
        assertEquals(-1, findActiveLyricEntryIndex(emptyList(), 5000L))

        val entries = listOf(
            LyricsEntry(time = 1000L, text = "Uno"),
            LyricsEntry(time = 4000L, text = "Dos"),
            LyricsEntry(time = 8000L, text = "Tres")
        )
        assertEquals(-1, findActiveLyricEntryIndex(entries, 500L))
        assertEquals(0, findActiveLyricEntryIndex(entries, 1000L))
        assertEquals(0, findActiveLyricEntryIndex(entries, 3999L))
        assertEquals(1, findActiveLyricEntryIndex(entries, 5200L))
        assertEquals(2, findActiveLyricEntryIndex(entries, 15000L))
    }

    @Test
    fun findActiveLyricEntryIndex_plainLyricsHasNoActiveLine() {
        val entries = LyricsUtils.parseLyrics("Line one\nLine two\nLine three")
        assertEquals(listOf(-1L, -1L, -1L), entries.map { it.time })
        assertEquals(-1, findActiveLyricEntryIndex(entries, 0L))
        assertEquals(-1, findActiveLyricEntryIndex(entries, 30_000L))
    }

    @Test
    fun findActiveLyricEntryIndex_allZeroMultiLinePlainLyricsHasNoActiveLine() {
        val entries = listOf(
            LyricsEntry(time = 0L, text = "Line one"),
            LyricsEntry(time = 0L, text = "Line two"),
            LyricsEntry(time = 0L, text = "Line three")
        )
        assertEquals(-1, findActiveLyricEntryIndex(entries, 0L))
        assertEquals(-1, findActiveLyricEntryIndex(entries, 30_000L))
    }

    @Test
    fun findActiveLyricEntryIndex_mixedPlainPrefixSkipsUntimedEntries() {
        val entries = listOf(
            LyricsEntry(time = -1L, text = "Intro A"),
            LyricsEntry(time = -1L, text = "Intro B"),
            LyricsEntry(time = 5000L, text = "Verse 1"),
            LyricsEntry(time = 9000L, text = "Verse 2")
        )
        assertEquals(-1, findActiveLyricEntryIndex(entries, 0L))
        assertEquals(2, findActiveLyricEntryIndex(entries, 6000L))
        assertEquals(3, findActiveLyricEntryIndex(entries, 10_000L))
    }

    @Test
    fun findActiveLyricEntryIndex_singleTimedLineStaysAtZero() {
        val entries = listOf(LyricsEntry(time = 3000L, text = "Only"))
        assertEquals(-1, findActiveLyricEntryIndex(entries, 0L))
        assertEquals(0, findActiveLyricEntryIndex(entries, 3000L))
        assertEquals(0, findActiveLyricEntryIndex(entries, 99_000L))
    }

    @Test
    fun findActiveLyricEntryIndex_allNegativeTimesNeverReturnsLastIndex() {
        val entries = listOf(
            LyricsEntry(time = -5L, text = "A"),
            LyricsEntry(time = -1L, text = "B"),
            LyricsEntry(time = -1L, text = "C")
        )
        assertEquals(-1, findActiveLyricEntryIndex(entries, 0L))
        assertEquals(-1, findActiveLyricEntryIndex(entries, 50_000L))
    }

    @Test
    fun findActiveSyncedLineIndex_handlesEmptyBeforeFirstMidBetweenAndLast() {
        assertEquals(-1, findActiveSyncedLineIndex(emptyList(), emptyList(), 1000))

        val starts = listOf(1000, 5000, 12000)
        val ends = listOf(4000, 9000, 16000)

        assertEquals(0, findActiveSyncedLineIndex(starts, ends, 200))
        assertEquals(0, findActiveSyncedLineIndex(starts, ends, 2500))
        assertEquals(1, findActiveSyncedLineIndex(starts, ends, 7000))
        assertEquals(1, findActiveSyncedLineIndex(starts, ends, 10500))
        assertEquals(2, findActiveSyncedLineIndex(starts, ends, 20000))
    }

    @Test
    fun computeKaraokeScrollOffsetPx_negatesFocusPlusKeepAlive() {
        assertEquals(-272, computeKaraokeScrollOffsetPx(focusOffsetPx = 200f, keepAliveZonePx = 72f))
    }
}
