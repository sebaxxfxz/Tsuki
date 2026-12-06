package com.example.tsuki.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasFramingAnalyzerTest {

    @Test
    fun `full bleed detailed portrait stays at 1x`() {
        val w = 32
        val h = 42
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            val r = (x * 7) and 0xFF
            val g = (y * 5) and 0xFF
            val b = ((x + y) * 3) and 0xFF
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val res = CanvasFramingAnalyzer.analyzeArgbPixels(pixels, w, h, videoRatio = 0.75f)
        assertEquals(1f, res.zoom, 0.001f)
        assertEquals(0f, res.pivotYFraction, 0.001f)
    }

    @Test
    fun `studio portrait touching bottom stays at 1x without cropping chest`() {
        val w = 32
        val h = 42
        val bg = 0xFFE8D0DC.toInt()
        val fg = 0xFF552233.toInt()
        val pixels = IntArray(w * h) { bg }
        for (y in 4 until h) {
            for (x in 3 until w - 3) {
                pixels[y * w + x] = fg
            }
        }
        val res = CanvasFramingAnalyzer.analyzeArgbPixels(pixels, w, h, videoRatio = 0.75f)
        assertEquals(1f, res.zoom, 0.001f)
        assertEquals(0f, res.pivotYFraction, 0.001f)
    }

    @Test
    fun `padded minimalist cover zooms in and pulls bottom dissolve closer`() {
        val w = 32
        val h = 42
        val bg = 0xFFD9D5CC.toInt()
        val fg = 0xFF442211.toInt()
        val pixels = IntArray(w * h) { bg }
        for (y in 8..22) {
            for (x in 6..25) {
                pixels[y * w + x] = fg
            }
        }
        val res = CanvasFramingAnalyzer.analyzeArgbPixels(pixels, w, h, videoRatio = 0.75f)
        assertTrue("Expected zoom in 1.15..1.32, got ${res.zoom}", res.zoom in 1.15f..1.32f)
        assertTrue("Expected tighter bottom fade < 0.95, got ${res.effectiveBottomFraction}", res.effectiveBottomFraction < 0.95f)
    }

    @Test
    fun `square fallback in immersive gets gentle zoom`() {
        val w = 32
        val h = 32
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            (0xFF shl 24) or ((x * 8) shl 16) or ((y * 8) shl 8) or 0x40
        }
        val res = CanvasFramingAnalyzer.analyzeArgbPixels(pixels, w, h, videoRatio = 1.0f)
        assertTrue("Expected gentle zoom >= 1.10, got ${res.zoom}", res.zoom >= 1.10f)
    }
}
