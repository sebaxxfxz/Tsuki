package com.example.tsuki.ui.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap

@Stable
class PlayerArtworkHandoff {
    var currentUrl by mutableStateOf<String?>(null)
        private set
    var imageBitmap by mutableStateOf<ImageBitmap?>(null)
        private set
    var sourceBoundsInWindow by mutableStateOf<Rect?>(null)
        private set
    var boundsGeneration by mutableIntStateOf(0)
        private set

    fun publish(url: String?, bitmap: ImageBitmap?) {
        if (url != null && bitmap != null) {
            currentUrl = url
            imageBitmap = bitmap
        }
    }

    fun publishBounds(bounds: Rect) {
        if (bounds.width > 1f && bounds.height > 1f) {
            sourceBoundsInWindow = bounds
            boundsGeneration++
        }
    }

    fun matches(url: String?): Boolean {
        if (url == null || currentUrl == null) return false
        if (url == currentUrl) return true
        val u1 = url.substringBefore('?').substringBefore('=')
        val u2 = currentUrl?.substringBefore('?')!!.substringBefore('=')
        return u1.isNotEmpty() && u1 == u2
    }

    fun clear() {
        currentUrl = null
        imageBitmap = null
        sourceBoundsInWindow = null
    }
}

internal data class HandoffTransform(
    val translationX: Float,
    val translationY: Float,
    val scale: Float
)

internal fun computeHandoffTransform(
    sourceCenterX: Float,
    sourceCenterY: Float,
    sourceWidth: Float,
    targetCenterX: Float,
    targetCenterY: Float,
    targetWidth: Float,
    progress: Float
): HandoffTransform {
    val p = progress.coerceIn(0f, 1f)
    val inv = 1f - p
    val startScale = if (targetWidth > 1f) (sourceWidth / targetWidth).coerceIn(0.12f, 1f) else 1f
    val scale = startScale + (1f - startScale) * p
    return HandoffTransform(
        translationX = (sourceCenterX - targetCenterX) * inv,
        translationY = (sourceCenterY - targetCenterY) * inv,
        scale = scale
    )
}

val LocalPlayerArtworkHandoff = compositionLocalOf<PlayerArtworkHandoff?> { null }
