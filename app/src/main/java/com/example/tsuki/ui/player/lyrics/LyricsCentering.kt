package com.example.tsuki.ui.player.lyrics

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.snapshotFlow
import kotlin.math.abs

private const val MAX_ANIMATED_JUMP = 12

private fun LazyListState.distanceToCenter(index: Int): Float? =
    layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.let { centerDistance(it.offset, it.size) }

internal fun centerDistance(offset: Int, size: Int): Float = offset + size / 2f

internal suspend fun LazyListState.keepCentered(index: Int, animate: Boolean = true) {
    if (distanceToCenter(index) == null) {
        if (animate && abs(firstVisibleItemIndex - index) <= MAX_ANIMATED_JUMP) {
            animateScrollToItem(index)
        } else {
            scrollToItem(index)
        }
    }
    if (animate) {
        distanceToCenter(index)?.let { distance ->
            animateScrollBy(distance, spring(stiffness = Spring.StiffnessVeryLow, visibilityThreshold = 1f))
        }
    }
    snapshotFlow { distanceToCenter(index) }.collect { distance ->
        if (distance != null && abs(distance) >= 1f) scrollBy(distance)
    }
}
