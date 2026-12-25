package com.example.tsuki.ui.player

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CoroutineStart
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.input.pointer.PointerInputScope
import coil3.DrawableImage
import coil3.BitmapImage
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.playback.CrossfadeVisualState
import com.example.tsuki.ui.components.M3MotionTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PlayerArtworkPresentation {
    SQUARE,
    IMMERSIVE,
    CANVAS_FULL
}

internal fun resolvePlayerArtworkPresentation(
    nowPlayingStyle: NowPlayingStyle,
    artworkStyle: PlayerArtworkStyle,
    useTwoPane: Boolean
): PlayerArtworkPresentation = when {
    nowPlayingStyle == NowPlayingStyle.CANVAS -> PlayerArtworkPresentation.CANVAS_FULL
    !useTwoPane && artworkStyle == PlayerArtworkStyle.IMMERSIVE -> PlayerArtworkPresentation.IMMERSIVE
    else -> PlayerArtworkPresentation.SQUARE
}

internal fun resolveArtworkHostTabAlpha(
    presentation: PlayerArtworkPresentation,
    selectedTab: Int
): Float = when {
    selectedTab == 0 -> 1f
    presentation == PlayerArtworkPresentation.SQUARE -> 0f
    else -> 0.14f
}

internal enum class SwipeCommitAction {
    NEXT,
    PREVIOUS,
    NONE
}

internal fun resolveSwipeCommit(
    offsetPx: Float,
    velocityPxPerSec: Float,
    thresholdPx: Float,
    velocityThresholdPxPerSec: Float = 110f
): SwipeCommitAction {
    val minVelocityOffset = thresholdPx * 0.25f
    return when {
        offsetPx < -thresholdPx || (velocityPxPerSec < -velocityThresholdPxPerSec && offsetPx <= -minVelocityOffset) ->
            SwipeCommitAction.NEXT
        offsetPx > thresholdPx || (velocityPxPerSec > velocityThresholdPxPerSec && offsetPx >= minVelocityOffset) ->
            SwipeCommitAction.PREVIOUS
        else -> SwipeCommitAction.NONE
    }
}

internal fun resolveArtworkDirection(
    explicitDirection: Int?,
    previousIndex: Int?,
    currentIndex: Int?
): Float {
    if (explicitDirection != null && explicitDirection != 0) {
        return if (explicitDirection > 0) 1f else -1f
    }
    if (previousIndex != null && currentIndex != null && previousIndex >= 0 && currentIndex >= 0 && previousIndex != currentIndex) {
        return if (currentIndex > previousIndex) 1f else -1f
    }
    return 1f
}

@Stable
class PlayerArtworkSwipeState {
    var rawDragOffset by mutableFloatStateOf(0f)
    var isDragging by mutableStateOf(false)
    val releaseAnim = Animatable(0f)
    var releaseJob: Job? = null
    var swipeDirection by mutableIntStateOf(0)
    var commitStartProgress by mutableFloatStateOf(0f)
    var activeCommitPreviewUrl by mutableStateOf<String?>(null)
    var containerWidthPx by mutableFloatStateOf(0f)
}

fun Modifier.playerArtworkGestures(
    swipeState: PlayerArtworkSwipeState,
    nextArtworkUrl: String?,
    previousArtworkUrl: String?,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekBackward: () -> Unit
): Modifier = this then PlayerArtworkGesturesElement(
    swipeState,
    nextArtworkUrl,
    previousArtworkUrl,
    onSwipeNext,
    onSwipePrevious,
    onSeekForward,
    onSeekBackward
)

private data class PlayerArtworkGesturesElement(
    val swipeState: PlayerArtworkSwipeState,
    val nextArtworkUrl: String?,
    val previousArtworkUrl: String?,
    val onSwipeNext: () -> Unit,
    val onSwipePrevious: () -> Unit,
    val onSeekForward: () -> Unit,
    val onSeekBackward: () -> Unit
) : ModifierNodeElement<PlayerArtworkGesturesNode>() {
    override fun create() = PlayerArtworkGesturesNode(this)

    override fun update(node: PlayerArtworkGesturesNode) = node.update(this)

    override fun InspectorInfo.inspectableProperties() {
        name = "playerArtworkGestures"
    }
}

private class PlayerArtworkGesturesNode(private var element: PlayerArtworkGesturesElement) : DelegatingNode() {
    private val pointerInput = delegate(
        SuspendingPointerInputModifierNode {
            coroutineScope {
                launch(start = CoroutineStart.UNDISPATCHED) { detectSwipes() }
                launch(start = CoroutineStart.UNDISPATCHED) { detectSeekTaps() }
            }
        }
    )

    fun update(newElement: PlayerArtworkGesturesElement) {
        val stateChanged = newElement.swipeState !== element.swipeState
        element = newElement
        if (stateChanged) pointerInput.resetPointerInputHandler()
    }

    private suspend fun PointerInputScope.detectSeekTaps() {
        detectTapGestures(
            onDoubleTap = { offset ->
                if (offset.x < size.width / 2) element.onSeekBackward() else element.onSeekForward()
            }
        )
    }

    private suspend fun PointerInputScope.detectSwipes() {
        val swipeState = element.swipeState
        fun effectiveWidthPx() = swipeState.containerWidthPx.let { if (it > 1f) it else 360.dp.toPx() }
        val velocityTracker = VelocityTracker()
        detectHorizontalDragGestures(
            onDragStart = {
                swipeState.releaseJob?.cancel()
                swipeState.releaseJob = null
                swipeState.activeCommitPreviewUrl = null
                swipeState.rawDragOffset = swipeState.releaseAnim.value
                swipeState.isDragging = true
                velocityTracker.resetTracking()
            },
            onDragCancel = {
                val startX = swipeState.rawDragOffset
                swipeState.isDragging = false
                swipeState.releaseJob?.cancel()
                swipeState.releaseJob = coroutineScope.launch {
                    swipeState.releaseAnim.snapTo(startX)
                    swipeState.releaseAnim.animateTo(0f, M3MotionTokens.CoverSwipeSpring)
                    swipeState.activeCommitPreviewUrl = null
                }
            },
            onDragEnd = {
                val startX = swipeState.rawDragOffset
                val velocityX = velocityTracker.calculateVelocity().x
                swipeState.isDragging = false
                val effectiveWidthPx = effectiveWidthPx()
                val action = resolveSwipeCommit(startX, velocityX, 56.dp.toPx().coerceAtMost(effectiveWidthPx * 0.35f))
                swipeState.releaseJob?.cancel()
                when (action) {
                    SwipeCommitAction.NEXT -> {
                        swipeState.swipeDirection = 1
                        val preview = element.nextArtworkUrl
                        swipeState.commitStartProgress = if (!preview.isNullOrBlank()) {
                            (abs(startX) / effectiveWidthPx).coerceIn(0f, 0.92f)
                        } else 0f
                        swipeState.activeCommitPreviewUrl = preview
                        element.onSwipeNext()
                        swipeState.releaseJob = coroutineScope.launch {
                            swipeState.releaseAnim.snapTo(startX)
                            if (!preview.isNullOrBlank()) {
                                swipeState.releaseAnim.animateTo(
                                    targetValue = -effectiveWidthPx,
                                    animationSpec = M3MotionTokens.CoverReleaseSpring,
                                    initialVelocity = velocityX.coerceAtMost(0f)
                                )
                            }
                            swipeState.commitStartProgress = 0f
                            swipeState.activeCommitPreviewUrl = null
                            swipeState.releaseAnim.animateTo(0f, M3MotionTokens.CoverSwipeSpring)
                        }
                    }
                    SwipeCommitAction.PREVIOUS -> {
                        swipeState.swipeDirection = -1
                        val preview = element.previousArtworkUrl
                        swipeState.commitStartProgress = if (!preview.isNullOrBlank()) {
                            (abs(startX) / effectiveWidthPx).coerceIn(0f, 0.92f)
                        } else 0f
                        swipeState.activeCommitPreviewUrl = preview
                        element.onSwipePrevious()
                        swipeState.releaseJob = coroutineScope.launch {
                            swipeState.releaseAnim.snapTo(startX)
                            if (!preview.isNullOrBlank()) {
                                swipeState.releaseAnim.animateTo(
                                    targetValue = effectiveWidthPx,
                                    animationSpec = M3MotionTokens.CoverReleaseSpring,
                                    initialVelocity = velocityX.coerceAtLeast(0f)
                                )
                            }
                            swipeState.commitStartProgress = 0f
                            swipeState.activeCommitPreviewUrl = null
                            swipeState.releaseAnim.animateTo(0f, M3MotionTokens.CoverSwipeSpring)
                        }
                    }
                    SwipeCommitAction.NONE -> {
                        swipeState.releaseJob = coroutineScope.launch {
                            swipeState.releaseAnim.snapTo(startX)
                            swipeState.releaseAnim.animateTo(0f, M3MotionTokens.CoverSwipeSpring)
                            swipeState.activeCommitPreviewUrl = null
                        }
                    }
                }
            },
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                val effectiveWidthPx = effectiveWidthPx()
                swipeState.rawDragOffset = (swipeState.rawDragOffset + dragAmount * 0.92f).coerceIn(-effectiveWidthPx, effectiveWidthPx)
            }
        )
    }
}

@Composable
fun UnifiedPlayerArtworkHost(
    artworkUrl: String?,
    isPlaying: Boolean,
    accentColor: Color,
    presentation: PlayerArtworkPresentation,
    selectedTab: Int,
    trackId: String? = null,
    trackTitle: String? = null,
    trackArtist: String? = null,
    trackAlbum: String? = null,
    trackDurationMs: Long? = null,
    cornerDp: Float = PlayerCustomizationConfig.DEFAULT_ARTWORK_CORNER_DP,
    immersiveHeroFraction: Float = 0.62f,
    animatedArtworkEnabled: Boolean = true,
    artworkTransitionEnabled: Boolean = true,
    queueIndex: Int = -1,
    nextArtworkUrl: String? = null,
    previousArtworkUrl: String? = null,
    swipeState: PlayerArtworkSwipeState = remember { PlayerArtworkSwipeState() },
    silkState: SilkArtworkState = rememberSilkArtworkState(artworkUrl),
    crossfadeVisualState: CrossfadeVisualState = CrossfadeVisualState.Idle,
    squareSlotRect: Rect? = null,
    onCanvasActiveChanged: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val dataSaverActive by com.example.tsuki.network.AudioQualityPolicy.dataSaverActiveFlow.collectAsStateWithLifecycle()
    val effectiveAnimated = animatedArtworkEnabled && !dataSaverActive
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    var previousQueueIndex by remember { mutableIntStateOf(queueIndex) }
    val resolvedDirection = resolveArtworkDirection(
        explicitDirection = swipeState.swipeDirection.takeIf { it != 0 },
        previousIndex = previousQueueIndex,
        currentIndex = queueIndex
    )
    LaunchedEffect(trackId) {
        swipeState.releaseJob?.cancel()
        swipeState.releaseJob = null
        swipeState.isDragging = false
        swipeState.rawDragOffset = 0f
        swipeState.activeCommitPreviewUrl = null
        swipeState.releaseAnim.snapTo(0f)
        yield()
        previousQueueIndex = queueIndex
        swipeState.swipeDirection = 0
        swipeState.commitStartProgress = 0f
    }

    val isSquare = presentation == PlayerArtworkPresentation.SQUARE
    val isImmersive = presentation == PlayerArtworkPresentation.IMMERSIVE
    val isCanvasFull = presentation == PlayerArtworkPresentation.CANVAS_FULL

    val scale by animateFloatAsState(
        targetValue = if (isSquare && !isPlaying) 0.96f else 1f,
        animationSpec = M3MotionTokens.ArtworkScaleSpring,
        label = "unifiedArtworkScale"
    )
    val baseCorner = PlayerCustomizationConfig.sanitizeCornerDp(cornerDp)
    val corner by animateDpAsState(
        targetValue = if (!isSquare) 0.dp else if (isPlaying) baseCorner.dp else (baseCorner + 4f).coerceAtMost(40f).dp,
        animationSpec = M3MotionTokens.ArtworkCornerSpring,
        label = "unifiedArtworkCorner"
    )
    val tabSpec: FiniteAnimationSpec<Float> =
        if (reducedMotion) snap() else spring(dampingRatio = 0.86f, stiffness = 460f)
    val tabAlpha by animateFloatAsState(
        targetValue = resolveArtworkHostTabAlpha(presentation, selectedTab),
        animationSpec = tabSpec,
        label = "unifiedArtworkTabAlpha"
    )
    val stageProgress by animateFloatAsState(
        targetValue = if (selectedTab == 0) 0f else 1f,
        animationSpec = tabSpec,
        label = "unifiedArtworkStageProgress"
    )

    val handoff = LocalPlayerArtworkHandoff.current
    var hostBounds by remember { mutableStateOf<Rect?>(null) }
    val awaitingSquareRect = isSquare && squareSlotRect == null && modifier == Modifier
    SideEffect {
        val bounds = hostBounds ?: return@SideEffect
        if (awaitingSquareRect) return@SideEffect
        val pausedInset = if (isSquare && !isPlaying) bounds.width * 0.02f else 0f
        handoff?.publishTarget(
            bounds = bounds.deflate(pausedInset),
            cornerDp = if (!isSquare) 0f else if (isPlaying) baseCorner else (baseCorner + 4f).coerceAtMost(40f),
            presentation = presentation
        )
    }
    DisposableEffect(handoff) {
        onDispose { handoff?.clearTarget() }
    }
    val hideForMorph by remember(handoff) {
        derivedStateOf { handoff != null && handoff.isOverlayActive && handoff.progressProvider() <= 0.85f }
    }
    fun morphVideoAlpha(): Float =
        if (handoff?.isOverlayActive == true) ((handoff.progressProvider() - 0.85f) / 0.15f).coerceIn(0f, 1f) else 1f

    val density = LocalDensity.current
    val fallbackWidthPx = with(density) { (if (isSquare) 320.dp else 360.dp).toPx() }
    val effectiveWidthPx = swipeState.containerWidthPx.let { if (it > 1f) it else fallbackWidthPx }
    val liveOffsetX = if (swipeState.isDragging) swipeState.rawDragOffset else swipeState.releaseAnim.value
    val liveProgress = (abs(liveOffsetX) / effectiveWidthPx).coerceIn(0f, 1f)
    val liveDragDir = if (liveOffsetX <= 0f) 1f else -1f
    val livePreviewUrl = swipeState.activeCommitPreviewUrl ?: when {
        liveOffsetX < -1f -> nextArtworkUrl
        liveOffsetX > 1f -> previousArtworkUrl
        else -> null
    }
    val useUnifiedWipe = artworkTransitionEnabled && !reducedMotion && !livePreviewUrl.isNullOrBlank() && liveProgress > 0.002f

    var canvasVideoReady by remember(trackId, effectiveAnimated, presentation) { mutableStateOf(false) }
    var transitionFinishedForUrl by remember(silkState) {
        mutableStateOf(if (silkState.isTransitioning) null else silkState.currentUrl)
    }
    val crossfadeMixing = crossfadeVisualState as? CrossfadeVisualState.Mixing
    val isCrossfadeMixing = crossfadeMixing != null &&
        !crossfadeMixing.incomingTrack.artworkUrl.isNullOrBlank() &&
        crossfadeMixing.incomingTrack.artworkUrl != silkState.currentUrl
    val silkTransitionPending = artworkTransitionEnabled &&
        !artworkUrl.isNullOrBlank() &&
        (isCrossfadeMixing ||
            isSilkTransitionActive(silkState, artworkUrl, artworkTransitionEnabled) ||
            transitionFinishedForUrl != artworkUrl)

    val canvasUrls = if (effectiveAnimated) {
        com.example.tsuki.ui.player.canvas.rememberCanvasUrls(
            trackId = trackId,
            title = trackTitle,
            artist = trackArtist,
            album = trackAlbum,
            preferVertical = !isSquare,
            durationMs = trackDurationMs
        )
    } else null
    val hasCanvasUrl = canvasUrls != null && (canvasUrls.first != null || canvasUrls.second != null)
    var canvasReleasedGeneration by remember { mutableStateOf(-1L) }
    LaunchedEffect(crossfadeMixing?.generation) {
        val active = crossfadeMixing ?: return@LaunchedEffect
        val (leadMs, _) = resolveCrossfadeRevealWindow(active.durationMs)
        kotlinx.coroutines.delay(
            (active.mixStartedElapsedMs + leadMs - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        )
        canvasReleasedGeneration = active.generation
    }
    val mixFadesCanvas = artworkTransitionEnabled && isCrossfadeMixing
    val canvasFadingForMix = mixFadesCanvas && !reducedMotion && effectiveAnimated && hasCanvasUrl &&
        canvasVideoReady && !useUnifiedWipe && canvasReleasedGeneration != crossfadeMixing?.generation
    val mixCanvasAlpha by animateFloatAsState(
        targetValue = if (mixFadesCanvas) 0f else 1f,
        animationSpec = if (mixFadesCanvas) tween(480) else snap(),
        label = "mixCanvasAlpha"
    )
    val shouldComposeCanvas = canvasFadingForMix || shouldComposeCanvasArtwork(
        effectiveAnimated = effectiveAnimated,
        hasCanvasUrl = hasCanvasUrl,
        silkTransitionActive = silkTransitionPending,
        isInteractiveWipe = useUnifiedWipe
    )
    val canRevealCanvas = shouldRevealCanvasArtwork(
        effectiveAnimated = effectiveAnimated,
        canvasVideoReady = canvasVideoReady,
        silkTransitionActive = silkTransitionPending,
        isInteractiveWipe = useUnifiedWipe
    )

    val currentOnCanvasActiveChanged by rememberUpdatedState(onCanvasActiveChanged)
    LaunchedEffect(canRevealCanvas && hasCanvasUrl) {
        currentOnCanvasActiveChanged?.invoke(canRevealCanvas && hasCanvasUrl)
    }

    val staticHideAlpha by animateFloatAsState(
        targetValue = if (!isSquare && canRevealCanvas) 0f else 1f,
        animationSpec = if (!isSquare && canRevealCanvas) tween(260) else snap(),
        label = "unifiedStaticHide"
    )
    val staticArtworkAlpha = if (!isSquare && canRevealCanvas) staticHideAlpha else 1f

    val placementModifier = when {
        isCanvasFull -> modifier.fillMaxSize()
        isImmersive -> modifier
            .fillMaxWidth()
            .fillMaxHeight(immersiveHeroFraction)
        squareSlotRect != null -> modifier.layout { measurable, constraints ->
            val w = squareSlotRect.width.roundToInt().coerceAtLeast(1)
            val h = squareSlotRect.height.roundToInt().coerceAtLeast(1)
            val placeable = measurable.measure(Constraints.fixed(w, h))
            val layoutW = if (constraints.hasBoundedWidth) constraints.maxWidth else w
            val layoutH = if (constraints.hasBoundedHeight) constraints.maxHeight else h
            layout(layoutW, layoutH) {
                placeable.placeRelative(
                    squareSlotRect.left.roundToInt(),
                    squareSlotRect.top.roundToInt()
                )
            }
        }
        else -> modifier
            .fillMaxWidth()
            .aspectRatio(1f, matchHeightConstraintsFirst = true)
    }

    Box(
        modifier = placementModifier
            .onSizeChanged { size ->
                val w = size.width.toFloat()
                if (w > 1f) swipeState.containerWidthPx = w
            }
            .onGloballyPositioned { coords ->
                handoff?.boundsInSheet(coords)?.let { hostBounds = it }
            }
            .graphicsLayer {
                val containerAlpha = if (awaitingSquareRect) 0f else tabAlpha.coerceIn(0f, 1f)
                if (isSquare) {
                    val currentX = if (swipeState.isDragging) swipeState.rawDragOffset else swipeState.releaseAnim.value
                    val progress = (currentX / effectiveWidthPx).coerceIn(-1f, 1f)
                    val absProgress = abs(progress)
                    val cardOffsetFactor = if (useUnifiedWipe) 0.14f else 0.30f
                    val cardTiltFactor = if (useUnifiedWipe) 3.2f else 5.5f
                    translationX = currentX * cardOffsetFactor
                    rotationZ = if (reducedMotion) 0f else progress * cardTiltFactor
                    translationY = -18.dp.toPx() * stageProgress
                    val dynamicScale = scale * (1f - 0.10f * stageProgress) * (1f - absProgress * (if (useUnifiedWipe) 0.04f else 0.07f)).coerceIn(0.88f, 1f)
                    scaleX = dynamicScale
                    scaleY = dynamicScale
                    val dynamicCornerDp = (corner.value + absProgress * (if (useUnifiedWipe) 6f else 10f)).coerceAtMost(48f).dp
                    shape = RoundedCornerShape(dynamicCornerDp)
                    clip = true
                    shadowElevation = (8.dp.toPx() * (1f - absProgress * 0.35f) + absProgress * 3.dp.toPx()).coerceAtLeast(0f)
                    alpha = containerAlpha * (if (useUnifiedWipe) 1f else (1f - absProgress * 0.22f).coerceIn(0.75f, 1f))
                } else {
                    alpha = containerAlpha
                }
                if (isImmersive && !reducedMotion && handoff != null) {
                    val settle = 1.06f - 0.06f * handoff.progressProvider()
                    scaleX = settle
                    scaleY = settle
                }
                if (!isCanvasFull && handoff?.isOverlayActive == true) alpha = 0f
                if (!isCanvasFull && handoff?.isCoverFlying == true) {
                    alpha = resolveArtworkHostTabAlpha(presentation, 1) * handoff.coverFlight.value.coerceIn(0f, 1f)
                }
            }
            .then(
                if (isSquare) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f))
                else Modifier
            ),
        contentAlignment = if (isSquare) Alignment.Center else Alignment.TopCenter
    ) {
        val staticLayerModifier = if (isImmersive) {
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    alpha = staticArtworkAlpha
                }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Black,
                            0.56f to Color.Black,
                            0.82f to Color.Black.copy(alpha = 0.30f),
                            1.0f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        } else {
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = if (isCanvasFull && handoff?.isOverlayActive == true) 0f else staticArtworkAlpha
                }
        }

        Box(
            modifier = staticLayerModifier,
            contentAlignment = if (isSquare) Alignment.Center else Alignment.TopCenter
        ) {
            if (artworkUrl != null) {
                SilkArtworkTransition(
                    artworkUrl = artworkUrl,
                    enabled = artworkTransitionEnabled,
                    contentAlignment = if (isSquare) Alignment.Center else Alignment.TopCenter,
                    transitionDirection = resolvedDirection,
                    initialStartProgress = swipeState.commitStartProgress,
                    interactiveProgress = if (useUnifiedWipe) liveProgress else null,
                    interactiveDirection = liveDragDir,
                    interactiveTargetUrl = if (useUnifiedWipe) livePreviewUrl else null,
                    crossfadeMixing = crossfadeMixing,
                    state = silkState,
                    onTransitionFinished = { transitionFinishedForUrl = artworkUrl },
                    onSuccess = { resultState ->
                        val bmp = when (val img = resultState.result.image) {
                            is BitmapImage -> img.bitmap.asImageBitmap()
                            is DrawableImage -> (img.drawable as? BitmapDrawable)?.bitmap?.asImageBitmap()
                            else -> null
                        }
                        handoff?.publish(artworkUrl, bmp)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.fillMaxSize(if (isSquare) 0.5f else 0.45f)
                )
            }
        }

        if (shouldComposeCanvas && canvasUrls != null) {
            CanvasArtworkPlayer(
                primaryUrl = canvasUrls.first,
                fallbackUrl = canvasUrls.second,
                isPlaying = isPlaying && selectedTab == 0,
                contentMode = if (isSquare) CanvasContentMode.CROP else CanvasContentMode.FIT_PORTRAIT,
                alignPortraitTop = !isSquare,
                bottomFadeFraction = if (isSquare) 0f else 0.5f,
                visible = (canRevealCanvas || canvasFadingForMix) && !hideForMorph,
                onVideoReadyChanged = { canvasVideoReady = it },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = morphVideoAlpha() * mixCanvasAlpha }
            )
        }

        if (isImmersive) {
            val scrimColor = MaterialTheme.colorScheme.scrim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to scrimColor.copy(alpha = 0.44f),
                            0.24f to Color.Transparent
                        )
                    )
            )
        } else if (isCanvasFull) {
            CanvasVideoScrim(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = morphVideoAlpha() }
            )
        }
    }
}
