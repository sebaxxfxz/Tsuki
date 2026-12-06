package com.example.tsuki.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class TSukiWidgetLogicTest {

    @Test
    fun nextRepeatModeCyclesOffAllOne() {
        assertEquals(2, TSukiWidgetArtRenderer.nextRepeatMode(0))
        assertEquals(1, TSukiWidgetArtRenderer.nextRepeatMode(2))
        assertEquals(0, TSukiWidgetArtRenderer.nextRepeatMode(1))
    }

    @Test
    fun pickReadableOnAccentChoosesHighContrastForeground() {
        assertEquals(0xFF09090B.toInt(), TSukiWidgetArtRenderer.pickReadableOnAccent(0xFFFFFFFF.toInt()))
        assertEquals(0xFFFFFFFF.toInt(), TSukiWidgetArtRenderer.pickReadableOnAccent(0xFF1A1030.toInt()))
    }
}
