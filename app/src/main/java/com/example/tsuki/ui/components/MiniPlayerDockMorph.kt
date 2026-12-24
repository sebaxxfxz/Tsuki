package com.example.tsuki.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import com.example.tsuki.domain.model.MediaTrack
import kotlin.math.PI
import kotlin.math.sin

data class DockMorphSpec(
    val scaleX: Float,
    val scaleY: Float,
    val contentAlpha: Float,
    val navGapFraction: Float
)

private fun smoothStep(value: Float): Float {
    val v = value.coerceIn(0f, 1f)
    return v * v * (3f - 2f * v)
}

fun computeMinimizeDragProgress(offsetY: Float, startPx: Float, targetPx: Float, dismissPx: Float): Float {
    if (offsetY <= startPx || offsetY >= dismissPx) return 0f
    if (offsetY < targetPx) return smoothStep((offsetY - startPx) / (targetPx - startPx))
    val fadeStartPx = maxOf(dismissPx * 0.85f, targetPx)
    if (offsetY <= fadeStartPx) return 1f
    return 1f - smoothStep((offsetY - fadeStartPx) / (dismissPx - fadeStartPx))
}

fun computeMiniPlayerMorphSpec(dragProgress: Float): DockMorphSpec {
    val p = dragProgress.coerceIn(0f, 1f)
    return DockMorphSpec(
        scaleX = lerp(1f, 0.78f, p),
        scaleY = lerp(1f, 0.88f, p),
        contentAlpha = (1f - p * 1.35f).coerceIn(0f, 1f),
        navGapFraction = p
    )
}

fun interpolateDockRect(from: Rect, to: Rect, progress: Float): Rect {
    val arc = -sin(progress.coerceIn(0f, 1f) * PI.toFloat()) * 10f
    return Rect(
        left = lerp(from.left, to.left, progress),
        top = lerp(from.top, to.top, progress) + arc,
        right = lerp(from.right, to.right, progress),
        bottom = lerp(from.bottom, to.bottom, progress) + arc
    )
}

internal fun LayoutCoordinates.unclippedBoundsInRoot(): Rect =
    findRootCoordinates().localBoundingBoxOf(this, clipBounds = false)

@Composable
fun MiniPlayerDockOverlay(
    track: MediaTrack?,
    fromRect: Rect?,
    toRect: () -> Rect?,
    fromCornerDp: Float,
    toCornerDp: Float,
    toSizeDp: Float,
    progressProvider: () -> Float,
    visible: Boolean
) {
    if (!visible || fromRect == null || fromRect.width <= 0f) return
    val density = LocalDensity.current
    AsyncImage(
        model = rememberListImageModel(track?.artworkUrl),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(with(density) { fromRect.width.toDp() }, with(density) { fromRect.height.toDp() })
            .graphicsLayer {
                val target = toRect()
                if (target == null) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val progress = progressProvider()
                val end = Rect(target.center, toSizeDp.dp.toPx() / 2f)
                val rect = interpolateDockRect(fromRect, end, progress)
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = rect.left
                translationY = rect.top
                scaleX = rect.width / fromRect.width
                scaleY = rect.height / fromRect.height
                val corner = lerp(
                    fromCornerDp.dp.toPx() / fromRect.width,
                    toCornerDp / toSizeDp,
                    progress.coerceIn(0f, 1f)
                )
                shape = RoundedCornerShape(size.width * corner)
                clip = true
            }
    )
}
