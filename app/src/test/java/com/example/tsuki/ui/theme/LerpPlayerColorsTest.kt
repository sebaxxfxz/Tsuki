package com.example.tsuki.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LerpPlayerColorsTest {

    private val from = PlayerColors(Color.Red, Color.Blue)
    private val to = PlayerColors(Color.Green, Color.White)

    @Test
    fun startsAndEndsOnExactPalettes() {
        assertEquals(from, lerpPlayerColors(from, to, -1f))
        assertEquals(to, lerpPlayerColors(from, to, 2f))
    }

    @Test
    fun midpointDiffersFromBothEnds() {
        val middle = lerpPlayerColors(from, to, 0.5f)

        assertNotEquals(from.accent, middle.accent)
        assertNotEquals(to.backdrop.primary, middle.backdrop.primary)
    }
}
