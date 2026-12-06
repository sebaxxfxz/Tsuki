package com.example.tsuki.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerSheetLayoutHelperTest {

    @Test
    fun resolveSegmentedCornerRadii_singleFirstMiddleLast() {
        assertEquals(SegmentedCornerRadii(22f, 22f, 22f, 22f), resolveSegmentedCornerRadii(0, 1))
        assertEquals(SegmentedCornerRadii(22f, 22f, 6f, 6f), resolveSegmentedCornerRadii(0, 3))
        assertEquals(SegmentedCornerRadii(6f, 6f, 6f, 6f), resolveSegmentedCornerRadii(1, 3))
        assertEquals(SegmentedCornerRadii(6f, 6f, 22f, 22f), resolveSegmentedCornerRadii(2, 3))
    }

    @Test
    fun resolveHorizontalSegmentRadii_selectedMorphsToFullPill() {
        assertEquals(SegmentedCornerRadii(20f, 20f, 20f, 20f), resolveHorizontalSegmentRadii(1, 4, selected = true))
        assertEquals(SegmentedCornerRadii(20f, 6f, 6f, 20f), resolveHorizontalSegmentRadii(0, 4, selected = false))
        assertEquals(SegmentedCornerRadii(6f, 6f, 6f, 6f), resolveHorizontalSegmentRadii(1, 4, selected = false))
        assertEquals(SegmentedCornerRadii(6f, 20f, 20f, 6f), resolveHorizontalSegmentRadii(3, 4, selected = false))
    }
}
