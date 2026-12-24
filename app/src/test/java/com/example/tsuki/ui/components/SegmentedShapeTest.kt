package com.example.tsuki.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class SegmentedShapeTest {
    @Test
    fun cornersFollowPosition() {
        assertEquals(RoundedCornerShape(24.dp), segmentedItemShape(0, 1))
        assertEquals(RoundedCornerShape(24.dp, 24.dp, 6.dp, 6.dp), segmentedItemShape(0, 3))
        assertEquals(RoundedCornerShape(6.dp), segmentedItemShape(1, 3))
        assertEquals(RoundedCornerShape(6.dp, 6.dp, 24.dp, 24.dp), segmentedItemShape(2, 3))
    }
}
