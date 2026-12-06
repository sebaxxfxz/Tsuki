package com.example.tsuki.ui.player

import android.graphics.Bitmap
import android.util.LruCache
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class AdaptiveCanvasFraming(
    val zoom: Float = 1f,
    val pivotXFraction: Float = 0.5f,
    val pivotYFraction: Float = 0f,
    val effectiveBottomFraction: Float = 1f
)

object CanvasFramingAnalyzer {

    private val cache = LruCache<String, AdaptiveCanvasFraming>(64)

    fun getCached(url: String?): AdaptiveCanvasFraming? {
        if (url.isNullOrBlank()) return null
        return cache.get(url)
    }

    fun putCached(url: String?, framing: AdaptiveCanvasFraming) {
        if (url.isNullOrBlank()) return
        cache.put(url, framing)
    }

    fun analyzeBitmap(bitmap: Bitmap, videoRatio: Float): AdaptiveCanvasFraming {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 4 || h <= 4) return AdaptiveCanvasFraming()
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return analyzeArgbPixels(pixels, w, h, videoRatio)
    }

    fun analyzeArgbPixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        videoRatio: Float
    ): AdaptiveCanvasFraming {
        if (width <= 4 || height <= 4 || pixels.size < width * height) {
            return AdaptiveCanvasFraming()
        }
        if (videoRatio <= 0.62f) {
            return AdaptiveCanvasFraming(1f, 0.5f, 0.5f, 1f)
        }

        val perimeterCount = 2 * width + 2 * max(0, height - 2)
        val rVals = IntArray(perimeterCount)
        val gVals = IntArray(perimeterCount)
        val bVals = IntArray(perimeterCount)
        var pIdx = 0

        fun addPerimeter(x: Int, y: Int) {
            val c = pixels[y * width + x]
            rVals[pIdx] = (c shr 16) and 0xFF
            gVals[pIdx] = (c shr 8) and 0xFF
            bVals[pIdx] = c and 0xFF
            pIdx++
        }

        for (x in 0 until width) addPerimeter(x, 0)
        for (x in 0 until width) addPerimeter(x, height - 1)
        for (y in 1 until height - 1) addPerimeter(0, y)
        for (y in 1 until height - 1) addPerimeter(width - 1, y)

        rVals.sort(0, pIdx)
        gVals.sort(0, pIdx)
        bVals.sort(0, pIdx)
        val mid = pIdx / 2
        val bgR = rVals[mid]
        val bgG = gVals[mid]
        val bgB = bVals[mid]

        var uniformCount = 0
        for (i in 0 until pIdx) {
            val dist = abs(rVals[i] - bgR) + abs(gVals[i] - bgG) + abs(bVals[i] - bgB)
            if (dist <= 42) uniformCount++
        }
        val borderUniformity = uniformCount.toFloat() / max(1, pIdx).toFloat()

        if (borderUniformity < 0.72f) {
            return if (videoRatio >= 0.90f) {
                AdaptiveCanvasFraming(zoom = 1.12f, pivotXFraction = 0.5f, pivotYFraction = 0.08f, effectiveBottomFraction = 1f)
            } else {
                AdaptiveCanvasFraming(zoom = 1f, pivotXFraction = 0.5f, pivotYFraction = 0f, effectiveBottomFraction = 1f)
            }
        }

        val colCounts = IntArray(width)
        val rowCounts = IntArray(height)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val c = pixels[rowOffset + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                if (abs(r - bgR) + abs(g - bgG) + abs(b - bgB) > 38) {
                    colCounts[x]++
                    rowCounts[y]++
                }
            }
        }

        val colThresh = max(2, height / 28)
        val rowThresh = max(2, width / 28)
        var minX = width
        var maxX = -1
        for (x in 0 until width) {
            if (colCounts[x] >= colThresh) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
            }
        }
        var minY = height
        var maxY = -1
        for (y in 0 until height) {
            if (rowCounts[y] >= rowThresh) {
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }

        if (maxX < minX || maxY < minY) {
            return AdaptiveCanvasFraming()
        }

        val minXf = minX.toFloat() / (width - 1).toFloat()
        val maxXf = maxX.toFloat() / (width - 1).toFloat()
        val minYf = minY.toFloat() / (height - 1).toFloat()
        val maxYf = maxY.toFloat() / (height - 1).toFloat()

        val contentW = (maxXf - minXf).coerceIn(0.25f, 1f)
        val contentH = (maxYf - minYf).coerceIn(0.25f, 1f)
        val bottomMargin = (1f - maxYf).coerceIn(0f, 1f)

        if (bottomMargin < 0.16f && contentW > 0.72f) {
            return AdaptiveCanvasFraming(
                zoom = if (videoRatio >= 0.90f) 1.12f else 1f,
                pivotXFraction = 0.5f,
                pivotYFraction = 0f,
                effectiveBottomFraction = 1f
            )
        }

        if (bottomMargin >= 0.18f || contentW <= 0.80f) {
            var desiredZoom = min(0.92f / contentW, 0.86f / contentH).coerceIn(1.08f, 1.32f)
            if (videoRatio >= 0.90f) {
                desiredZoom = max(desiredZoom, 1.14f)
            }
            val contentCenterX = (minXf + maxXf) * 0.5f
            val pivotX = contentCenterX.coerceIn(0.25f, 0.75f)
            val pivotY = (minYf * 0.65f).coerceIn(0.04f, 0.22f)
            val effectiveBottom = (maxYf + 0.18f).coerceIn(0.72f, 1f)
            return AdaptiveCanvasFraming(
                zoom = desiredZoom,
                pivotXFraction = pivotX,
                pivotYFraction = pivotY,
                effectiveBottomFraction = effectiveBottom
            )
        }

        return AdaptiveCanvasFraming(
            zoom = if (videoRatio >= 0.90f) 1.12f else 1f,
            pivotXFraction = 0.5f,
            pivotYFraction = 0f,
            effectiveBottomFraction = 1f
        )
    }
}
