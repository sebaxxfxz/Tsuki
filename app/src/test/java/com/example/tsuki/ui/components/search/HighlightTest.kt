package com.example.tsuki.ui.components.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HighlightTest {

    @Test
    fun ignoresQueriesShorterThanTwoChars() {
        assertTrue(findHighlightRanges("Canción animal", "").isEmpty())
        assertTrue(findHighlightRanges("Canción animal", "c").isEmpty())
        assertTrue(findHighlightRanges("Canción animal", "   a ").isEmpty())
    }

    @Test
    fun matchesCaseInsensitively() {
        val ranges = findHighlightRanges("Daft Punk - Get Lucky", "DAFT")
        assertEquals(listOf(0..3), ranges)
    }

    @Test
    fun matchesIgnoringDiacriticsBothWays() {
        val r1 = findHighlightRanges("Canción Animal", "cancion")
        assertEquals(listOf(0..6), r1)

        val r2 = findHighlightRanges("Cancion Animal", "canción")
        assertEquals(listOf(0..6), r2)
    }

    @Test
    fun findsMultipleNonOverlappingOccurrences() {
        val ranges = findHighlightRanges("La canción de otra cancion", "cancion")
        assertEquals(listOf(3..9, 19..25), ranges)
    }
}
