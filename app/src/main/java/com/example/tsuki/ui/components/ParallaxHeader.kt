package com.example.tsuki.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.tsuki.ui.player.rememberReducedMotion

data class ParallaxHeaderSpec(
    val imageTranslationY: Float,
    val imageScale: Float,
    val imageAlpha: Float,
    val topBarTitleAlpha: Float,
    val topBarScrimAlpha: Float
)

fun computeParallaxHeaderProgress(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    headerHeightPx: Float
): Float = when {
    firstVisibleItemIndex > 0 -> 1f
    headerHeightPx <= 0f -> 0f
    else -> (firstVisibleItemScrollOffset / headerHeightPx).coerceIn(0f, 1f)
}

fun computeParallaxHeaderSpec(progress: Float, headerHeightPx: Float) = ParallaxHeaderSpec(
    imageTranslationY = 0.45f * progress * headerHeightPx,
    imageScale = 1f - 0.06f * progress,
    imageAlpha = 1f - 0.8f * progress,
    topBarTitleAlpha = ((progress - 0.65f) / 0.3f).coerceIn(0f, 1f),
    topBarScrimAlpha = ((progress - 0.5f) / 0.3f).coerceIn(0f, 1f)
)

fun LazyListState.parallaxProgress(headerHeightPx: Float): Float =
    computeParallaxHeaderProgress(firstVisibleItemIndex, firstVisibleItemScrollOffset, headerHeightPx)

@Composable
fun Modifier.parallaxHeaderImage(listState: LazyListState?): Modifier {
    if (listState == null) return this
    val reducedMotion = rememberReducedMotion()
    return graphicsLayer {
        val spec = computeParallaxHeaderSpec(listState.parallaxProgress(size.height), size.height)
        alpha = spec.imageAlpha
        if (!reducedMotion) {
            translationY = spec.imageTranslationY
            scaleX = spec.imageScale
            scaleY = spec.imageScale
        }
    }
}

@Composable
fun Modifier.parallaxTopBarTitle(listState: LazyListState?, headerHeight: Dp): Modifier {
    if (listState == null) return this
    val reducedMotion = rememberReducedMotion()
    return graphicsLayer {
        val height = headerHeight.toPx()
        val titleAlpha = computeParallaxHeaderSpec(listState.parallaxProgress(height), height).topBarTitleAlpha
        alpha = titleAlpha
        if (!reducedMotion) translationY = (1f - titleAlpha) * 12.dp.toPx()
    }
}

fun Modifier.parallaxTopBarScrim(listState: LazyListState, headerHeight: Dp, color: Color): Modifier =
    drawBehind {
        val height = headerHeight.toPx()
        val scrim = computeParallaxHeaderSpec(listState.parallaxProgress(height), height).topBarScrimAlpha
        drawRect(color, alpha = scrim)
    }
