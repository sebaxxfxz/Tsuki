package com.example.tsuki.ui

import com.example.tsuki.ui.player.chapterFractions
import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterFractionsTest {
    @Test
    fun skipsStartAndOutOfRange() {
        assertEquals(listOf(0.25f, 0.5f), chapterFractions(listOf(0, 25, 50, 100, 140), 100_000L))
    }

    @Test
    fun unknownDurationHasNoMarks() {
        assertEquals(emptyList<Float>(), chapterFractions(listOf(10), 0L))
    }
}
