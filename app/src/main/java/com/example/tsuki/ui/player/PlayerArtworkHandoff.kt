package com.example.tsuki.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.LayoutCoordinates

private const val SQUARE_SOURCE_SHADOW_DP = 2f
private const val SQUARE_TARGET_SHADOW_DP = 18f

internal data class TransitionArtworkSpec(
    val rect: Rect,
    val cornerDp: Float,
    val shadowDp: Float,
    val bottomScrimAlpha: Float,
    val canvasVideoAlpha: Float
)

internal data class TransitionChromeAlphas(
    val miniContentAlpha: Float,
    val miniContentOffsetDp: Float,
    val fullChromeAlpha: Float,
    val fullChromeOffsetDp: Float
)

internal data class BackgroundRecessSpec(
    val scale: Float,
    val cornerDp: Float,
    val scrimAlpha: Float
)

private fun lerp(start: Float, end: Float, fraction: Float): Float = start + (end - start) * fraction

private fun segment(progress: Float, from: Float, to: Float): Float =
    ((progress - from) / (to - from)).coerceIn(0f, 1f)

internal fun lerpRect(source: Rect, target: Rect, progress: Float): Rect {
    val p = progress.coerceIn(0f, 1f)
    return Rect(
        left = lerp(source.left, target.left, p),
        top = lerp(source.top, target.top, p),
        right = lerp(source.right, target.right, p),
        bottom = lerp(source.bottom, target.bottom, p)
    )
}

internal fun computeTransitionArtworkSpec(
    source: Rect,
    target: Rect,
    sourceCornerDp: Float,
    targetCornerDp: Float,
    presentation: PlayerArtworkPresentation,
    progress: Float
): TransitionArtworkSpec {
    val p = progress.coerceIn(0f, 1f)
    val isSquare = presentation == PlayerArtworkPresentation.SQUARE
    return TransitionArtworkSpec(
        rect = lerpRect(source, target, p),
        cornerDp = lerp(sourceCornerDp, if (isSquare) targetCornerDp else 0f, p),
        shadowDp = lerp(SQUARE_SOURCE_SHADOW_DP, if (isSquare) SQUARE_TARGET_SHADOW_DP else 0f, p),
        bottomScrimAlpha = if (presentation == PlayerArtworkPresentation.IMMERSIVE) segment(p, 0.55f, 1f) else 0f,
        canvasVideoAlpha = if (presentation == PlayerArtworkPresentation.CANVAS_FULL) segment(p, 0.85f, 1f) else 0f
    )
}

internal fun computeTransitionChromeAlphas(progress: Float): TransitionChromeAlphas {
    val mini = segment(progress, 0f, 0.24f)
    val full = segment(progress, 0.45f, 0.92f)
    return TransitionChromeAlphas(
        miniContentAlpha = 1f - mini,
        miniContentOffsetDp = -8f * mini,
        fullChromeAlpha = full,
        fullChromeOffsetDp = 24f * (1f - full)
    )
}

internal fun sheetCornerDp(progress: Float, collapsedCornerDp: Float = 28f): Float =
    collapsedCornerDp * (1f - progress.coerceIn(0f, 1f))

internal fun sheetHorizontalInsetDp(progress: Float, collapsedInsetDp: Float = 12f): Float =
    collapsedInsetDp * (1f - segment(progress, 0f, 0.35f))

internal fun backgroundRecessSpec(progress: Float): BackgroundRecessSpec {
    val p = progress.coerceIn(0f, 1f)
    return BackgroundRecessSpec(scale = 1f - 0.06f * p, cornerDp = 24f * p, scrimAlpha = 0.45f * p)
}

internal fun playerContentFadeAlpha(progress: Float): Float = segment(progress, 0.15f, 1f)

internal fun playerFallbackContentAlpha(progress: Float): Float = segment(progress, 0.15f, 0.48f)

internal fun sheetSurfaceAlpha(progress: Float): Float = segment(progress, 0f, 0.18f)

internal fun backdropFadeAlpha(progress: Float, overlayActive: Boolean): Float =
    if (overlayActive) segment(progress, 0.55f, 1f) else 1f

internal fun shouldShowTransitionOverlay(
    progress: Float,
    reducedMotion: Boolean,
    ready: Boolean,
    presentation: PlayerArtworkPresentation
): Boolean =
    ready && !reducedMotion && presentation == PlayerArtworkPresentation.SQUARE && progress in 0.02f..0.98f

@Stable
class PlayerArtworkHandoff {
    var currentUrl by mutableStateOf<String?>(null)
        private set
    var imageBitmap by mutableStateOf<ImageBitmap?>(null)
        private set
    var sourceBounds by mutableStateOf<Rect?>(null)
        private set
    var sourceCornerDp by mutableFloatStateOf(12f)
        private set
    private var heroBounds by mutableStateOf<Rect?>(null)
    var heroCornerDp by mutableFloatStateOf(0f)
        private set
    private var heroPresentation by mutableStateOf(PlayerArtworkPresentation.SQUARE)
    private var miniBounds by mutableStateOf<Rect?>(null)

    var targetUrl by mutableStateOf<String?>(null)
    var targetIsMini by mutableStateOf(false)
    var reducedMotion by mutableStateOf(false)
    var progressProvider by mutableStateOf<() -> Float>({ 0f })
    var collapsedProvider by mutableStateOf<() -> Boolean>({ false })
    var externalFlight by mutableStateOf(false)
    var sheetCoordinates: LayoutCoordinates? = null
    var sourceCoordinates: LayoutCoordinates? = null

    val coverFlight = Animatable(0f)
    val heroTarget: Rect? get() = heroBounds
    val miniTarget: Rect? get() = miniBounds
    val isCoverFlying: Boolean by derivedStateOf { coverFlight.value > 0.001f && coverFlight.value < 0.999f }

    val targetBounds: Rect? get() = if (targetIsMini) miniBounds else heroBounds
    val targetCornerDp: Float get() = if (targetIsMini) 10f else heroCornerDp
    val targetPresentation: PlayerArtworkPresentation
        get() = if (targetIsMini) PlayerArtworkPresentation.SQUARE else heroPresentation

    val isOverlayActive: Boolean by derivedStateOf {
        externalFlight || (!collapsedProvider() && shouldShowOverlay(progressProvider(), reducedMotion))
    }

    fun shouldShowOverlay(progress: Float, reducedMotion: Boolean): Boolean = shouldShowTransitionOverlay(
        progress = progress,
        reducedMotion = reducedMotion,
        ready = imageBitmap != null && sourceBounds != null && targetBounds != null && matches(targetUrl),
        presentation = targetPresentation
    )

    fun publish(url: String?, bitmap: ImageBitmap?) {
        if (url != null && bitmap != null) {
            currentUrl = url
            imageBitmap = bitmap
        }
    }

    fun publishBounds(coordinates: LayoutCoordinates, cornerDp: Float) {
        val bounds = boundsIn(sourceCoordinates, coordinates) ?: return
        sourceBounds = bounds
        sourceCornerDp = cornerDp
    }

    fun boundsInSheet(coordinates: LayoutCoordinates): Rect? = boundsIn(sheetCoordinates, coordinates)

    private fun boundsIn(root: LayoutCoordinates?, coordinates: LayoutCoordinates): Rect? {
        if (root == null || !root.isAttached || !coordinates.isAttached) return null
        return root.localBoundingBoxOf(coordinates, clipBounds = false)
            .takeIf { it.width > 1f && it.height > 1f }
    }

    fun publishTarget(bounds: Rect, cornerDp: Float, presentation: PlayerArtworkPresentation) {
        heroBounds = bounds
        heroCornerDp = cornerDp
        heroPresentation = presentation
    }

    fun publishMiniTarget(bounds: Rect) {
        miniBounds = bounds
    }

    fun clearTarget() {
        heroBounds = null
    }

    fun clearMiniTarget(published: Rect?) {
        if (miniBounds == published) miniBounds = null
    }

    fun matches(url: String?): Boolean {
        val current = currentUrl ?: return false
        if (url == null) return false
        if (url == current) return true
        val u1 = url.substringBefore('?').substringBefore('=')
        return u1.isNotEmpty() && u1 == current.substringBefore('?').substringBefore('=')
    }
}

val LocalPlayerArtworkHandoff = compositionLocalOf<PlayerArtworkHandoff?> { null }
