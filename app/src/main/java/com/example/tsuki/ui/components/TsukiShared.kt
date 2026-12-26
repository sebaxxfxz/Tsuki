@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.example.tsuki.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.example.tsuki.ui.player.rememberReducedMotion

val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

private val SharedBoundsTransform = BoundsTransform { _, _ ->
    spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
        visibilityThreshold = Rect(1f, 1f, 1f, 1f)
    )
}

@Composable
fun <T> TsukiSharedHost(
    target: T,
    contentKey: (T) -> String,
    modifier: Modifier = Modifier,
    depthOf: (T) -> Int = { 0 },
    content: @Composable (T) -> Unit
) {
    val stateHolder = rememberSaveableStateHolder()
    val reducedMotion = rememberReducedMotion()
    SharedTransitionLayout(modifier = modifier) {
        AnimatedContent(
            targetState = target,
            contentKey = contentKey,
            transitionSpec = {
                val from = depthOf(initialState)
                val to = depthOf(targetState)
                val transform = if (from != to) {
                    m3DepthTransition(isForward = to > from, reducedMotion = reducedMotion)
                } else {
                    fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                }
                transform.apply { targetContentZIndex = to.toFloat() }
            },
            label = "TsukiSharedHost"
        ) { current ->
            CompositionLocalProvider(
                LocalSharedTransitionScope provides this@SharedTransitionLayout,
                LocalAnimatedVisibilityScope provides this
            ) {
                val blockTouches = depthOf(current) > 0 && transition.currentState != transition.targetState
                Box(
                    modifier = if (blockTouches) Modifier.consumeAllTouches() else Modifier,
                    propagateMinConstraints = true
                ) {
                    stateHolder.SaveableStateProvider(contentKey(current)) { content(current) }
                }
            }
        }
    }
}

private fun Modifier.consumeAllTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

@Composable
fun Modifier.tsukiSharedArtwork(key: String?): Modifier {
    val sharedScope = LocalSharedTransitionScope.current
    val visibilityScope = LocalAnimatedVisibilityScope.current
    val reducedMotion = rememberReducedMotion()
    if (key == null || sharedScope == null || visibilityScope == null || reducedMotion) return this
    return with(sharedScope) {
        this@tsukiSharedArtwork.sharedElement(
            sharedContentState = rememberSharedContentState("artwork_$key"),
            animatedVisibilityScope = visibilityScope,
            boundsTransform = SharedBoundsTransform
        )
    }
}

@Composable
fun Modifier.tsukiSharedBounds(key: String, shape: Shape): Modifier {
    val sharedScope = LocalSharedTransitionScope.current
    val visibilityScope = LocalAnimatedVisibilityScope.current
    if (sharedScope == null || visibilityScope == null || rememberReducedMotion()) return this
    return with(sharedScope) {
        this@tsukiSharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = visibilityScope,
            boundsTransform = SharedBoundsTransform,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(shape)
        )
    }
}
