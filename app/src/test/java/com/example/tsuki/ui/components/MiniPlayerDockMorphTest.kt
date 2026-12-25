package com.example.tsuki.ui.components

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class MiniPlayerDockMorphTest {
    private fun progress(offset: Float) = computeMinimizeDragProgress(offset, 10f, 80f, 140f)

    @Test
    fun dragProgressOpensAndClosesBeforeDismiss() {
        assertEquals(0f, progress(-20f), 0.001f)
        assertEquals(0f, progress(10f), 0.001f)
        assertEquals(0.5f, progress(45f), 0.001f)
        assertEquals(1f, progress(80f), 0.001f)
        assertEquals(1f, progress(119f), 0.001f)
        assertEquals(0.5f, progress(129.5f), 0.001f)
        assertEquals(0f, progress(140f), 0.001f)
        assertEquals(0f, progress(300f), 0.001f)
    }

    @Test
    fun morphSpec() {
        assertEquals(DockMorphSpec(1f, 1f, 1f, 0f), computeMiniPlayerMorphSpec(0f))
        val half = computeMiniPlayerMorphSpec(0.5f)
        assertEquals(0.89f, half.scaleX, 0.001f)
        assertEquals(0.94f, half.scaleY, 0.001f)
        assertEquals(0.325f, half.contentAlpha, 0.001f)
        assertEquals(0.5f, half.navGapFraction, 0.001f)
        val full = computeMiniPlayerMorphSpec(1f)
        assertEquals(0.78f, full.scaleX, 0.001f)
        assertEquals(0.88f, full.scaleY, 0.001f)
        assertEquals(0f, full.contentAlpha, 0.001f)
        assertEquals(1f, full.navGapFraction, 0.001f)
    }

    @Test
    fun dockRectInterpolation() {
        val from = Rect(0f, 100f, 40f, 140f)
        val to = Rect(100f, 200f, 160f, 260f)
        assertRect(from, interpolateDockRect(from, to, 0f))
        assertRect(to, interpolateDockRect(from, to, 1f))
        assertRect(Rect(50f, 140f, 100f, 190f), interpolateDockRect(from, to, 0.5f))
    }

    private fun assertRect(expected: Rect, actual: Rect) {
        assertEquals(expected.left, actual.left, 0.001f)
        assertEquals(expected.top, actual.top, 0.001f)
        assertEquals(expected.right, actual.right, 0.001f)
        assertEquals(expected.bottom, actual.bottom, 0.001f)
    }
}
