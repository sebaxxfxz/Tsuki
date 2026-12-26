package com.example.tsuki.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class MixProgressBorderTest {

    @Test
    fun clockwiseContourWrapsAroundPathStart() {
        assertEquals(listOf(80f to 100f, 0f to 30f), contourSegments(80f, 100f, 0.5f, clockwise = true))
        assertEquals(listOf(20f to 70f), contourSegments(20f, 100f, 0.5f, clockwise = true))
    }

    @Test
    fun counterClockwiseContourRunsBackwards() {
        assertEquals(listOf(70f to 100f, 0f to 20f), contourSegments(20f, 100f, 0.5f, clockwise = false))
        assertEquals(listOf(30f to 80f), contourSegments(80f, 100f, 0.5f, clockwise = false))
    }

    @Test
    fun fullProgressClosesTheLoop() {
        assertEquals(listOf(0f to 100f), contourSegments(80f, 100f, 1f, clockwise = true))
    }
}
