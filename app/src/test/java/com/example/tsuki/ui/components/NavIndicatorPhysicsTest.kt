package com.example.tsuki.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavIndicatorPhysicsTest {

    @Test
    fun movingRightMakesRightEdgeLead() {
        val specs = resolveIndicatorEdgeSpecs(movingRight = true, isDragging = false)
        assertTrue(specs.right.stiffness > specs.left.stiffness)
    }

    @Test
    fun movingLeftMakesLeftEdgeLead() {
        val specs = resolveIndicatorEdgeSpecs(movingRight = false, isDragging = false)
        assertTrue(specs.left.stiffness > specs.right.stiffness)
    }

    @Test
    fun draggingUsesSameStiffSpringOnBothEdges() {
        val specs = resolveIndicatorEdgeSpecs(movingRight = true, isDragging = true)
        assertEquals(specs.left.stiffness, specs.right.stiffness, 0f)
        assertEquals(1600f, specs.left.stiffness, 0f)
    }
}
