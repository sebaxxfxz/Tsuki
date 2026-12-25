package com.example.tsuki.ui.player.lyrics

import com.example.tsuki.domain.model.LyricsEntry
import com.example.tsuki.domain.model.WordTimestamp
import androidx.compose.ui.Alignment
import org.junit.Assert.assertEquals
import org.junit.Test

class KaraokeRowsTest {
    @Test
    fun groupsSyllablesAndInsertsInterlude() {
        val rows = buildKaraokeRows(
            listOf(
                LyricsEntry(
                    time = 6000L,
                    text = "hello you",
                    words = listOf(
                        WordTimestamp("hel", 6.0, 6.5),
                        WordTimestamp("lo ", 6.5, 7.0),
                        WordTimestamp("you", 7.0, 8.0)
                    )
                ),
                LyricsEntry(time = 9000L, text = "plain line")
            )
        )

        assertEquals(listOf(true, false, false), rows.map { it.isInterlude })
        assertEquals("hello you", rows[1].text)
        assertEquals(listOf(2, 1), rows[1].words.map { it.size })
        assertEquals(13000L, rows[2].endMs)
        assertEquals(0.5f, karaokeProgress(6250L, 6000L, 6500L))
    }

    @Test
    fun alignsEachSingerAndCentersTheGroup() {
        val rows = buildKaraokeRows(
            listOf("v1", "v2", "v1000", null).mapIndexed { index, agent ->
                LyricsEntry(time = index * 1000L, text = "line", agent = agent)
            }
        )

        assertEquals(
            listOf(Alignment.Start, Alignment.End, Alignment.CenterHorizontally, Alignment.Start),
            rows.map { it.align }
        )
    }

    @Test
    fun mapsRowsBackToSourceEntries() {
        val rows = buildKaraokeRows(
            listOf(
                LyricsEntry(time = 0L, text = "one"),
                LyricsEntry(time = 2000L, text = ""),
                LyricsEntry(time = 4000L, text = "two")
            )
        )

        assertEquals(listOf(0, 2), rows.map { it.sourceIndex })
    }

    @Test
    fun findsInstrumentalGapsOnlyWhenLongEnough() {
        val lyrics = listOf(
            LyricsEntry(time = 4500L, text = "one"),
            LyricsEntry(time = 12_999L, text = "two"),
            LyricsEntry(time = 21_499L, text = "three"),
            LyricsEntry(time = 30_000L, text = ""),
            LyricsEntry(time = 34_500L, text = "four")
        )

        assertEquals(
            listOf(0L..4500L, null, 16_999L..21_499L, null, 30_000L..34_500L, null),
            (-1..4).map { instrumentalGapAfter(lyrics, it) }
        )
    }
}
