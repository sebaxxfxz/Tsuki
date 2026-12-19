package com.example.tsuki.ui.components

import com.example.tsuki.ui.player.resolveSheetOffsetYPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CornerPipBoundsTest {

    @Test
    fun portraitDefaultBottomRight_staysInsideSafeBounds() {
        val bounds = computeCornerPipBounds(
            containerWidthPx = 1220f,
            containerHeightPx = 2712f,
            pipWidthPx = 756f,
            pipHeightPx = 617f,
            leftInsetPx = 0f,
            topInsetPx = 108f,
            rightInsetPx = 0f,
            bottomInsetPx = 72f,
            edgeMarginPx = 36f,
            bottomClearancePx = 240f
        )

        val (x, y) = resolvePipPosition(bounds, fractionX = 1f, fractionY = 1f)
        assertEquals(bounds.maxX, x, 0.01f)
        assertEquals(bounds.maxY, y, 0.01f)
        assertTrue(x >= 36f)
        assertTrue(x + 756f <= 1220f - 36f)
        assertTrue(y >= 144f)
        assertTrue(y + 617f <= 2712f - 72f - 240f)
    }

    @Test
    fun portraitToLandscapeRotation_keepsPipFullyVisible() {
        val landscapeBounds = computeCornerPipBounds(
            containerWidthPx = 2712f,
            containerHeightPx = 1220f,
            pipWidthPx = 624f,
            pipHeightPx = 543f,
            leftInsetPx = 108f,
            topInsetPx = 0f,
            rightInsetPx = 0f,
            bottomInsetPx = 72f,
            edgeMarginPx = 36f,
            bottomClearancePx = 222f
        )

        for (fx in listOf(0f, 0.5f, 1f)) {
            for (fy in listOf(0f, 0.5f, 1f)) {
                val (x, y) = resolvePipPosition(landscapeBounds, fx, fy)
                assertTrue(x >= landscapeBounds.minX)
                assertTrue(x <= landscapeBounds.maxX)
                assertTrue(y >= landscapeBounds.minY)
                assertTrue(y <= landscapeBounds.maxY)
                assertTrue(y >= 0f)
                assertTrue(x + 624f <= 2712f)
                assertTrue(y + 543f <= 1220f)
            }
        }
    }

    @Test
    fun tinyContainer_clampsMaxToMinWithoutNegativeOverflow() {
        val bounds = computeCornerPipBounds(
            containerWidthPx = 500f,
            containerHeightPx = 400f,
            pipWidthPx = 600f,
            pipHeightPx = 500f,
            leftInsetPx = 24f,
            topInsetPx = 24f,
            rightInsetPx = 24f,
            bottomInsetPx = 24f,
            edgeMarginPx = 16f,
            bottomClearancePx = 60f
        )

        assertEquals(bounds.minX, bounds.maxX, 0.01f)
        assertEquals(bounds.minY, bounds.maxY, 0.01f)
        val (x, y) = resolvePipPosition(bounds, fractionX = 1f, fractionY = 1f)
        assertEquals(40f, x, 0.01f)
        assertEquals(40f, y, 0.01f)
    }

    @Test
    fun resolveSheetOffsetYPx_staysWithinContainerAcrossOrientations() {
        assertEquals(0, resolveSheetOffsetYPx(containerHeightPx = 2712, sheetValuePx = 2712))
        assertEquals(2208, resolveSheetOffsetYPx(containerHeightPx = 2712, sheetValuePx = 504))
        assertEquals(2712, resolveSheetOffsetYPx(containerHeightPx = 2712, sheetValuePx = 0))

        assertEquals(0, resolveSheetOffsetYPx(containerHeightPx = 1220, sheetValuePx = 2712))
        assertEquals(716, resolveSheetOffsetYPx(containerHeightPx = 1220, sheetValuePx = 504))
        assertEquals(1220, resolveSheetOffsetYPx(containerHeightPx = 1220, sheetValuePx = 0))
    }
}
