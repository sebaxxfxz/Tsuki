package com.example.tsuki.ui.components

import com.example.tsuki.ui.player.MiniPlayerStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class MiniPlayerDragTest {

    private fun resolve(
        isHorizontal: Boolean?,
        totalX: Float = 0f,
        totalY: Float = 0f,
        canMinimize: Boolean = true
    ): MiniPlayerDragOutcome = resolveMiniPlayerDrag(
        isHorizontal = isHorizontal,
        totalX = totalX,
        totalY = totalY,
        canMinimize = canMinimize,
        horizontalThresholdPx = 70f,
        expandThresholdPx = 60f,
        minimizeThresholdPx = 48f,
        dismissWithMinimizeThresholdPx = 135f,
        dismissWithoutMinimizeThresholdPx = 80f
    )

    @Test
    fun horizontalSwipeLeftTriggersNext() {
        assertEquals(MiniPlayerDragOutcome.NEXT, resolve(isHorizontal = true, totalX = -71f))
    }

    @Test
    fun horizontalSwipeRightTriggersPrevious() {
        assertEquals(MiniPlayerDragOutcome.PREVIOUS, resolve(isHorizontal = true, totalX = 71f))
    }

    @Test
    fun horizontalSwipeWithinThresholdReturnsNone() {
        assertEquals(MiniPlayerDragOutcome.NONE, resolve(isHorizontal = true, totalX = 70f))
        assertEquals(MiniPlayerDragOutcome.NONE, resolve(isHorizontal = true, totalX = -70f))
    }

    @Test
    fun verticalSwipeUpTriggersExpand() {
        assertEquals(MiniPlayerDragOutcome.EXPAND, resolve(isHorizontal = false, totalY = -61f))
    }

    @Test
    fun verticalSwipeDownWithMinimizeSelectsMinimizeThenDismiss() {
        assertEquals(MiniPlayerDragOutcome.NONE, resolve(isHorizontal = false, totalY = 48f, canMinimize = true))
        assertEquals(MiniPlayerDragOutcome.MINIMIZE, resolve(isHorizontal = false, totalY = 49f, canMinimize = true))
        assertEquals(MiniPlayerDragOutcome.MINIMIZE, resolve(isHorizontal = false, totalY = 135f, canMinimize = true))
        assertEquals(MiniPlayerDragOutcome.DISMISS, resolve(isHorizontal = false, totalY = 136f, canMinimize = true))
    }

    @Test
    fun verticalSwipeDownWithoutMinimizeUsesDismissThreshold() {
        assertEquals(MiniPlayerDragOutcome.NONE, resolve(isHorizontal = false, totalY = 80f, canMinimize = false))
        assertEquals(MiniPlayerDragOutcome.DISMISS, resolve(isHorizontal = false, totalY = 81f, canMinimize = false))
    }

    @Test
    fun undeterminedAxisReturnsNone() {
        assertEquals(MiniPlayerDragOutcome.NONE, resolve(isHorizontal = null, totalX = -200f, totalY = 200f))
    }

    @Test
    fun styleWidthFractionsMatchLayoutContract() {
        assertEquals(0.94f, MiniPlayerStyle.COMPACT_DOCK.widthFraction(), 0.0001f)
        assertEquals(0.78f, MiniPlayerStyle.FLOATING_PILL.widthFraction(), 0.0001f)
        assertEquals(0.78f, MiniPlayerStyle.ARTWORK_TINT.widthFraction(), 0.0001f)
    }
}
