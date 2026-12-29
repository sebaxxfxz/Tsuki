/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Modificado por TSuki (2026-12-02): portado desde app/src/main/kotlin/moe/rukamori/archivetune/ui/component/BottomSheet.kt
 */

package com.example.tsuki.ui.player

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val BottomSheetAnimationSpec: AnimationSpec<Dp> = com.example.tsuki.ui.components.M3MotionTokens.BottomSheetSpring
private val BottomSheetExpandSpec: AnimationSpec<Dp> = com.example.tsuki.ui.components.M3MotionTokens.BottomSheetExpandSpring
private val BottomSheetCollapseSpec: AnimationSpec<Dp> = com.example.tsuki.ui.components.M3MotionTokens.BottomSheetCollapseSpring

private class SheetShape(private val cornerPx: Float, private val insetPx: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val corner = CornerRadius(cornerPx)
        return Outline.Rounded(
            RoundRect(
                left = insetPx,
                top = 0f,
                right = size.width - insetPx,
                bottom = size.height,
                topLeftCornerRadius = corner,
                topRightCornerRadius = corner
            )
        )
    }
}

internal fun resolveSheetOffsetYPx(
    containerHeightPx: Int,
    sheetValuePx: Int
): Int = (containerHeightPx - sheetValuePx).coerceIn(0, containerHeightPx.coerceAtLeast(0))

@Composable
fun PlayerBottomSheet(
    state: PlayerSheetState,
    modifier: Modifier = Modifier,
    scrimColor: Color = Color.Black.copy(alpha = 0.32f),
    backgroundColor: Color = MaterialTheme.colorScheme.surface,
    onDismiss: (() -> Unit)? = null,
    backHandlerEnabled: Boolean = true,
    collapsedContent: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val artworkHandoff = remember { PlayerArtworkHandoff() }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalPlayerArtworkHandoff provides artworkHandoff
    ) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val reducedMotion = rememberReducedMotion()
            SideEffect {
                artworkHandoff.reducedMotion = reducedMotion
                artworkHandoff.progressProvider = { state.progress }
                artworkHandoff.collapsedProvider = { state.isCollapsed }
            }
            val showScrim by remember(state) { derivedStateOf { state.progress > 0.02f } }
            val showContent by remember(state) {
                derivedStateOf { (state.progress > 0.02f && !state.isCollapsed) || state.targetAnchor == EXPANDED_ANCHOR }
            }
            if (showContent) {
                PredictiveBackHandler(enabled = state.isExpandedOrExpanding && backHandlerEnabled) { events ->
                    try {
                        events.collect { event -> state.updateInteractiveProgress(1f - event.progress * 0.45f) }
                        state.isDragging = false
                        state.collapse()
                    } catch (cancellation: CancellationException) {
                        state.isDragging = false
                        state.expand()
                        throw cancellation
                    }
                }
            }
            if (showScrim) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawRect(
                                color = scrimColor.copy(alpha = 1f),
                                alpha = backgroundRecessSpec(state.progress).scrimAlpha
                            )
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { state.collapseSoft() }
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset {
                        val containerHeightPx = constraints.maxHeight
                        val effectiveDp = if (state.isDragging || state.isAnimating) {
                            state.value
                        } else {
                            state.anchorValue(state.targetAnchor)
                        }
                        val y = resolveSheetOffsetYPx(containerHeightPx, effectiveDp.roundToPx())
                        IntOffset(x = 0, y = y)
                    }
                    .then(
                        if (!state.isCollapsed) {
                            Modifier.bottomSheetDraggable(state, onDismiss)
                        } else Modifier
                    )
                    .graphicsLayer {
                        val progress = state.progress
                        shape = SheetShape(
                            cornerPx = sheetCornerDp(progress).dp.toPx(),
                            insetPx = sheetHorizontalInsetDp(progress).dp.toPx()
                        )
                        clip = progress > 0.005f && progress < 0.999f
                    }
                    .onPlaced { artworkHandoff.sheetCoordinates = it }
                    .drawBehind {
                        drawRect(
                            color = backgroundColor,
                            alpha = sheetSurfaceAlpha(state.progress)
                        )
                    },
            ) {
                if (!state.isExpanded && (onDismiss == null || !state.isDismissed)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(state.collapsedBound)
                            .graphicsLayer {
                                val chrome = computeTransitionChromeAlphas(state.progress)
                                alpha = chrome.miniContentAlpha
                                if (!reducedMotion) translationY = chrome.miniContentOffsetDp.dp.toPx()
                            }
                            .onPlaced { artworkHandoff.sourceCoordinates = it },
                        content = collapsedContent
                    )
                }
                if (showContent) {
                    val surfaceColor = MaterialTheme.colorScheme.surface
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = if (artworkHandoff.isOverlayActive) 1f else playerFallbackContentAlpha(state.progress)
                            }
                            .drawBehind {
                                drawRect(
                                    color = surfaceColor,
                                    alpha = if (artworkHandoff.isOverlayActive) sheetSurfaceAlpha(state.progress) else 1f
                                )
                            },
                        content = content
                    )
                }
            }
        }
    }
}

@Stable
class PlayerSheetState(
    draggableState: DraggableState,
    private val coroutineScope: CoroutineScope,
    private val animatable: Animatable<Dp, AnimationVector1D>,
    private val onAnchorChanged: (Int) -> Unit,
    private val density: Density,
    initialCollapsedBound: Dp,
    initialDismissedBound: Dp,
    initialExpandedBound: Dp,
    initialAnchor: Int = COLLAPSED_ANCHOR,
) : DraggableState by draggableState {
    var collapsedBound by mutableStateOf(initialCollapsedBound)
        private set
    var dismissedBound by mutableStateOf(initialDismissedBound)
        private set
    var expandedBound by mutableStateOf(initialExpandedBound)
        private set
    var isDragging by mutableStateOf(false)
        internal set
    val isAnimating: Boolean get() = animatable.isRunning
    val value by animatable.asState()
    var targetAnchor by mutableIntStateOf(initialAnchor)
        private set
    val isDismissed by derivedStateOf { abs(value.value - dismissedBound.value) < 1f }
    val isCollapsed by derivedStateOf { abs(value.value - collapsedBound.value) < 1f || progress <= 0.03f }
    val isExpanded by derivedStateOf { abs(value.value - expandedBound.value) < 1f || progress >= 0.98f }
    val isDismissedOrDismissing: Boolean get() = targetAnchor == DISMISSED_ANCHOR
    val isExpandedOrExpanding: Boolean get() = targetAnchor == EXPANDED_ANCHOR
    val progress by derivedStateOf {
        val total = expandedBound - collapsedBound
        if (total.value <= 1f) {
            if (targetAnchor == EXPANDED_ANCHOR) 1f else 0f
        } else {
            (1f - (expandedBound - animatable.value) / total).coerceIn(0f, 1f)
        }
    }
    fun anchorValue(anchor: Int): Dp = when (anchor) {
        EXPANDED_ANCHOR -> expandedBound
        COLLAPSED_ANCHOR -> collapsedBound.coerceAtMost(expandedBound)
        DISMISSED_ANCHOR -> dismissedBound.coerceAtMost(expandedBound)
        else -> collapsedBound.coerceAtMost(expandedBound)
    }
    internal fun updateBoundsSync(dismissed: Dp, collapsed: Dp, expanded: Dp) {
        val clampedCollapsed = collapsed.coerceAtMost(expanded)
        val clampedDismissed = dismissed.coerceAtMost(expanded)
        dismissedBound = clampedDismissed
        collapsedBound = clampedCollapsed
        expandedBound = expanded
        animatable.updateBounds(clampedDismissed, expanded)
    }
    internal suspend fun snapToActiveAnchor() {
        if (!isDragging) {
            animatable.snapTo(anchorValue(targetAnchor))
        }
    }
    private fun updateAnchor(anchor: Int) {
        targetAnchor = anchor
        onAnchorChanged(anchor)
    }
    fun collapse(animationSpec: AnimationSpec<Dp> = BottomSheetCollapseSpec, initialVelocityDpPerSec: Dp = 0.dp) {
        updateAnchor(COLLAPSED_ANCHOR)
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            animatable.animateTo(collapsedBound, animationSpec, initialVelocityDpPerSec)
            animatable.snapTo(collapsedBound)
        }
    }
    fun expand(animationSpec: AnimationSpec<Dp> = BottomSheetExpandSpec, initialVelocityDpPerSec: Dp = 0.dp) {
        updateAnchor(EXPANDED_ANCHOR)
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            animatable.animateTo(expandedBound, animationSpec, initialVelocityDpPerSec)
            animatable.snapTo(expandedBound)
        }
    }
    fun updateInteractiveProgress(fraction: Float) {
        isDragging = true
        val value = collapsedBound + (expandedBound - collapsedBound) * fraction.coerceIn(0f, 1f)
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) { animatable.snapTo(value) }
    }
    fun collapseSoft() { collapse() }
    fun expandSoft() { expand() }
    fun collapseImmediate() { collapse(snap()) }
    fun expandImmediate() { expand(snap()) }
    fun dismiss() {
        updateAnchor(DISMISSED_ANCHOR)
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) { animatable.animateTo(dismissedBound, BottomSheetAnimationSpec) }
    }
    fun snapTo(value: Dp) {
        updateAnchor(
            when (value) {
                expandedBound -> EXPANDED_ANCHOR
                collapsedBound -> COLLAPSED_ANCHOR
                dismissedBound -> DISMISSED_ANCHOR
                else -> COLLAPSED_ANCHOR
            }
        )
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) { animatable.snapTo(value) }
    }
    fun performFling(velocity: Float, onDismiss: (() -> Unit)?) {
        val initialVelocity = with(density) { velocity.toDp() }
        if (velocity > 250) expand(initialVelocityDpPerSec = initialVelocity)
        else if (velocity < -250) {
            if (value < collapsedBound && onDismiss != null) { dismiss(); onDismiss.invoke() } else collapse(initialVelocityDpPerSec = initialVelocity)
        } else {
            val l0 = dismissedBound
            val l1 = dismissedBound + (collapsedBound - dismissedBound) / 2
            val l2 = collapsedBound + (expandedBound - collapsedBound) / 2
            val l3 = expandedBound
            when (value) {
                in l0..l1 -> { if (onDismiss != null) { dismiss(); onDismiss.invoke() } else collapse(initialVelocityDpPerSec = initialVelocity) }
                in l1..l2 -> collapse(initialVelocityDpPerSec = initialVelocity)
                in l2..l3 -> expand(initialVelocityDpPerSec = initialVelocity)
                else -> Unit
            }
        }
    }
    val preUpPostDownNestedScrollConnection get() = object : NestedScrollConnection {
        var isTopReached = false
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (isExpanded && available.y < 0) isTopReached = false
            return if (isTopReached && available.y < 0 && source == NestedScrollSource.UserInput) {
                dispatchRawDelta(available.y); available
            } else Offset.Zero
        }
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (!isTopReached) isTopReached = consumed.y == 0f && available.y > 0
            return if (isTopReached && source == NestedScrollSource.UserInput) {
                dispatchRawDelta(available.y); available
            } else Offset.Zero
        }
        override suspend fun onPreFling(available: Velocity): Velocity = if (isTopReached) {
            performFling(-available.y, null); available
        } else Velocity.Zero
        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            isTopReached = false; return Velocity.Zero
        }
    }
}

const val EXPANDED_ANCHOR = 2
const val COLLAPSED_ANCHOR = 1
const val DISMISSED_ANCHOR = 0

@Composable
fun rememberPlayerSheetState(
    dismissedBound: Dp,
    expandedBound: Dp,
    collapsedBound: Dp = dismissedBound,
    initialAnchor: Int = COLLAPSED_ANCHOR,
): PlayerSheetState {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    var previousAnchor by rememberSaveable { mutableIntStateOf(initialAnchor) }
    val clampedCollapsed = collapsedBound.coerceAtMost(expandedBound)
    val clampedDismissed = dismissedBound.coerceAtMost(expandedBound)
    val animatable = remember {
        val initialValue = when (previousAnchor) {
            EXPANDED_ANCHOR -> expandedBound
            COLLAPSED_ANCHOR -> clampedCollapsed
            DISMISSED_ANCHOR -> clampedDismissed
            else -> clampedCollapsed
        }
        Animatable(initialValue, Dp.VectorConverter)
    }
    val sheetState = remember(coroutineScope) {
        PlayerSheetState(
            draggableState = DraggableState { delta ->
                coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                    animatable.snapTo(animatable.value - with(density) { delta.toDp() })
                }
            },
            onAnchorChanged = { previousAnchor = it },
            density = density,
            coroutineScope = coroutineScope,
            animatable = animatable,
            initialCollapsedBound = clampedCollapsed,
            initialDismissedBound = clampedDismissed,
            initialExpandedBound = expandedBound,
            initialAnchor = previousAnchor
        )
    }
    SideEffect {
        sheetState.updateBoundsSync(dismissedBound, collapsedBound, expandedBound)
    }
    LaunchedEffect(sheetState, dismissedBound, collapsedBound, expandedBound) {
        sheetState.snapToActiveAnchor()
    }
    return sheetState
}

@Composable
fun Modifier.bottomSheetDraggable(
    state: PlayerSheetState,
    onDismiss: (() -> Unit)? = null,
): Modifier = this.pointerInput(state) {
    val velocityTracker = VelocityTracker()
    detectVerticalDragGestures(
        onDragStart = {
            state.isDragging = true
        },
        onVerticalDrag = { change, dragAmount ->
            velocityTracker.addPointerInputChange(change)
            state.dispatchRawDelta(dragAmount)
        },
        onDragCancel = {
            state.isDragging = false
            val velocity = -velocityTracker.calculateVelocity().y
            velocityTracker.resetTracking()
            state.performFling(velocity, onDismiss)
        },
        onDragEnd = {
            state.isDragging = false
            val velocity = -velocityTracker.calculateVelocity().y
            velocityTracker.resetTracking()
            state.performFling(velocity, onDismiss)
        }
    )
}
