package com.example.tsuki.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ParallaxHeaderMathTest {
    private val height = 1000f

    private fun assertSpec(offset: Int, progress: Float, translation: Float, scale: Float, alpha: Float, title: Float, scrim: Float) {
        val actual = computeParallaxHeaderProgress(0, offset, height)
        assertEquals(progress, actual, 0.001f)
        val spec = computeParallaxHeaderSpec(actual, height)
        assertEquals(translation, spec.imageTranslationY, 0.01f)
        assertEquals(scale, spec.imageScale, 0.001f)
        assertEquals(alpha, spec.imageAlpha, 0.001f)
        assertEquals(title, spec.topBarTitleAlpha, 0.001f)
        assertEquals(scrim, spec.topBarScrimAlpha, 0.001f)
    }

    @Test
    fun atRest() = assertSpec(0, 0f, 0f, 1f, 1f, 0f, 0f)

    @Test
    fun halfway() = assertSpec(500, 0.5f, 225f, 0.97f, 0.6f, 0f, 0f)

    @Test
    fun titleEntering() = assertSpec(800, 0.8f, 360f, 0.952f, 0.36f, 0.5f, 1f)

    @Test
    fun collapsedAndClamped() {
        assertSpec(1000, 1f, 450f, 0.94f, 0.2f, 1f, 1f)
        assertSpec(5000, 1f, 450f, 0.94f, 0.2f, 1f, 1f)
    }

    @Test
    fun scrolledPastHeader() = assertEquals(1f, computeParallaxHeaderProgress(1, 0, height), 0f)
}
