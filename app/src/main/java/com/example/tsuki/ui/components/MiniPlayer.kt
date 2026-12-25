package com.example.tsuki.ui.components

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.BitmapImage
import coil3.DrawableImage
import com.example.tsuki.R
import com.example.tsuki.ui.player.LocalPlayerArtworkHandoff
import com.example.tsuki.ui.player.MiniPlayerStyle
import com.example.tsuki.ui.player.SilkArtworkState
import com.example.tsuki.ui.player.SilkArtworkTransition
import com.example.tsuki.ui.player.rememberReducedMotion
import com.example.tsuki.ui.player.rememberSilkArtworkState
import com.example.tsuki.ui.theme.PlayerColors
import com.example.tsuki.ui.theme.ensureContrastAgainst
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal const val MiniPlayerArtworkCornerDp = 21f

private enum class MiniPlayerDragHint {
    NONE,
    NEXT,
    PREVIOUS,
    MINIMIZE,
    DISMISS
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MiniPlayer(
    state: MiniPlayerUiState,
    actions: MiniPlayerActions,
    progressProvider: () -> Float,
    liveColors: PlayerColors,
    modifier: Modifier = Modifier,
    silkArtworkState: SilkArtworkState = rememberSilkArtworkState(state.track?.artworkUrl),
    onMinimizeDragProgress: (Float) -> Unit = {},
    hideArtworkForDockFlight: Boolean = false,
    onArtworkBounds: (Rect) -> Unit = {},
    onArtworkReleased: (Rect) -> Unit = {},
    minimized: Boolean = false
) {
    AnimatedVisibility(
        visible = state.track != null,
        enter = slideInVertically(
            animationSpec = M3MotionTokens.spatialDefault()
        ) { it },
        exit = slideOutVertically(
            animationSpec = M3MotionTokens.spatialDefault()
        ) { it },
        modifier = modifier
    ) {
        val track = state.track
        if (track != null) {
            val expandDescription = stringResource(R.string.mini_player_expand)
            var isPressed by remember { mutableStateOf(false) }
            val haptic = LocalHapticFeedback.current
            fun triggerHaptic() {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            val scale by animateFloatAsState(
                targetValue = if (isPressed) 0.98f else 1f,
                animationSpec = M3MotionTokens.CardPressSpring,
                label = "MiniPlayerScale"
            )
            var isDragging by remember { mutableStateOf(false) }
            var rawOffsetX by remember { mutableFloatStateOf(0f) }
            var rawOffsetY by remember { mutableFloatStateOf(0f) }
            var rawAlpha by remember { mutableFloatStateOf(1f) }
            val settleOffsetX = remember { Animatable(0f) }
            val settleOffsetY = remember { Animatable(0f) }
            val settleAlpha = remember { Animatable(1f) }
            val coroutineScope = rememberCoroutineScope()
            val settleJobHolder = remember { arrayOfNulls<Job>(1) }
            val latestActions by rememberUpdatedState(actions)
            val latestOnDragProgress by rememberUpdatedState(onMinimizeDragProgress)
            val latestOnArtworkReleased by rememberUpdatedState(onArtworkReleased)
            val artworkCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }

            fun currentOffsetX(): Float = if (isDragging) rawOffsetX else settleOffsetX.value
            fun currentOffsetY(): Float = if (isDragging) rawOffsetY else settleOffsetY.value
            fun currentAlpha(): Float = if (isDragging) rawAlpha else settleAlpha.value

            LaunchedEffect(track.id, minimized) {
                if (minimized) return@LaunchedEffect
                settleJobHolder[0]?.cancel()
                isDragging = false
                rawOffsetX = 0f
                rawOffsetY = 0f
                rawAlpha = 1f
                settleOffsetX.snapTo(0f)
                settleOffsetY.snapTo(0f)
                settleAlpha.snapTo(1f)
            }
            DisposableEffect(Unit) {
                onDispose {
                    latestOnDragProgress(0f)
                    settleJobHolder[0]?.cancel()
                    isDragging = false
                    rawOffsetX = 0f
                    rawOffsetY = 0f
                    rawAlpha = 1f
                }
            }

            fun settleDrag() {
                val startX = rawOffsetX
                val startY = rawOffsetY
                val startAlpha = rawAlpha
                settleJobHolder[0]?.cancel()
                settleJobHolder[0] = coroutineScope.launch {
                    settleOffsetX.snapTo(startX)
                    settleOffsetY.snapTo(startY)
                    settleAlpha.snapTo(startAlpha)
                    isDragging = false
                    rawOffsetX = 0f
                    rawOffsetY = 0f
                    rawAlpha = 1f
                    launch { settleOffsetX.animateTo(0f, M3MotionTokens.MiniPlayerSwipeSpring) }
                    launch { settleOffsetY.animateTo(0f, M3MotionTokens.MiniPlayerSwipeSpring) }
                    launch { settleAlpha.animateTo(1f, M3MotionTokens.MiniPlayerSwipeSpring) }
                }
            }

            val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val targetSurfaceColor = when (state.style) {
                MiniPlayerStyle.ARTWORK_TINT -> lerp(
                    MaterialTheme.colorScheme.surfaceContainerHigh,
                    liveColors.accent,
                    if (isDark) 0.2f else 0.16f
                )
                MiniPlayerStyle.COMPACT_DOCK -> MaterialTheme.colorScheme.surfaceContainerHighest
                MiniPlayerStyle.FLOATING_PILL -> MaterialTheme.colorScheme.surfaceContainerHigh
            }
            val animatedSurfaceColor by animateColorAsState(
                targetValue = targetSurfaceColor,
                animationSpec = M3MotionTokens.effectsSlow(),
                label = "miniSurfaceColor"
            )
            val targetAccent = if (state.style == MiniPlayerStyle.ARTWORK_TINT) {
                ensureContrastAgainst(liveColors.accent, targetSurfaceColor, minRatio = 3.0f)
            } else {
                MaterialTheme.colorScheme.primary
            }
            val animatedAccent by animateColorAsState(
                targetValue = targetAccent,
                animationSpec = M3MotionTokens.effectsSlow(),
                label = "miniAccentColor"
            )
            val titleColor = ensureContrastAgainst(
                foreground = MaterialTheme.colorScheme.onSurface,
                background = targetSurfaceColor,
                minRatio = 4.5f,
                saturationFloor = 0f
            )
            val supportColor = ensureContrastAgainst(
                foreground = MaterialTheme.colorScheme.onSurfaceVariant,
                background = targetSurfaceColor,
                minRatio = 4.5f,
                saturationFloor = 0f
            )
            val isCompactDock = state.style == MiniPlayerStyle.COMPACT_DOCK
            val containerShape = RoundedCornerShape(if (isCompactDock) 18.dp else 26.dp)
            val containerHeight = if (isCompactDock) 64.dp else 68.dp
            val containerBorder = if (state.style == MiniPlayerStyle.ARTWORK_TINT) {
                BorderStroke(1.dp, animatedAccent.copy(alpha = 0.25f))
            } else null

            val density = LocalDensity.current
            val dismissWithMinimizePx = with(density) { 135.dp.toPx() }
            val morphStartPx = with(density) { 8.dp.toPx() }
            val morphTargetPx = with(density) { 84.dp.toPx() }
            fun minimizeProgress(offsetY: Float): Float = if (latestActions.onMinimize == null) {
                0f
            } else {
                computeMinimizeDragProgress(offsetY, morphStartPx, morphTargetPx, dismissWithMinimizePx)
            }
            fun currentMorph(): DockMorphSpec = computeMiniPlayerMorphSpec(minimizeProgress(currentOffsetY()))
            val contentFade = Modifier.graphicsLayer { alpha = currentMorph().contentAlpha }
            val artworkDock = Modifier
                .graphicsLayer { alpha = if (hideArtworkForDockFlight) 0f else 1f }
                .onGloballyPositioned { coords ->
                    artworkCoords[0] = coords
                    if (currentOffsetX() == 0f && currentOffsetY() == 0f) {
                        onArtworkBounds(coords.unclippedBoundsInRoot())
                    }
                }
            val dragHint by remember(dismissWithMinimizePx) {
                derivedStateOf {
                    val ox = currentOffsetX()
                    val oy = currentOffsetY()
                    when {
                        ox < -12f -> MiniPlayerDragHint.NEXT
                        ox > 12f -> MiniPlayerDragHint.PREVIOUS
                        oy > 16f -> if (latestActions.onMinimize == null || oy > dismissWithMinimizePx) {
                            MiniPlayerDragHint.DISMISS
                        } else {
                            MiniPlayerDragHint.MINIMIZE
                        }
                        else -> MiniPlayerDragHint.NONE
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(containerHeight)
            ) {
                when (dragHint) {
                    MiniPlayerDragHint.NEXT -> {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 18.dp)
                                .size(26.dp)
                                .graphicsLayer {
                                    alpha = ((-currentOffsetX()) / 80f).coerceIn(0.2f, 1f)
                                }
                        )
                    }
                    MiniPlayerDragHint.PREVIOUS -> {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 18.dp)
                                .size(26.dp)
                                .graphicsLayer {
                                    alpha = (currentOffsetX() / 80f).coerceIn(0.2f, 1f)
                                }
                        )
                    }
                    MiniPlayerDragHint.DISMISS -> {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 6.dp)
                                .size(22.dp)
                                .graphicsLayer {
                                    alpha = (currentOffsetY() / 100f).coerceIn(0.2f, 1f)
                                }
                        )
                    }
                    MiniPlayerDragHint.MINIMIZE -> {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 6.dp)
                                .size(22.dp)
                                .graphicsLayer {
                                    alpha = (currentOffsetY() / 80f).coerceIn(0.2f, 1f)
                                }
                        )
                    }
                    MiniPlayerDragHint.NONE -> Unit
                }

                Surface(
                    shape = containerShape,
                    color = animatedSurfaceColor,
                    border = containerBorder,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val morph = currentMorph()
                            scaleX = scale * morph.scaleX
                            scaleY = scale * morph.scaleY
                            translationX = currentOffsetX()
                            translationY = currentOffsetY()
                            alpha = currentAlpha()
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = expandDescription
                            onClick(label = expandDescription) {
                                latestActions.onExpand()
                                true
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    isPressed = true
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        isPressed = false
                                    }
                                },
                                onTap = { latestActions.onExpand() }
                            )
                        }
                        .pointerInput(Unit) {
                            var totalX = 0f
                            var totalY = 0f
                            var isHorizontal: Boolean? = null
                            detectDragGestures(
                                onDragStart = {
                                    settleJobHolder[0]?.cancel()
                                    isPressed = false
                                    isDragging = true
                                    totalX = 0f
                                    totalY = 0f
                                    rawOffsetX = 0f
                                    rawOffsetY = 0f
                                    rawAlpha = 1f
                                    isHorizontal = null
                                },
                                onDragEnd = {
                                    val currentActions = latestActions
                                    val outcome = resolveMiniPlayerDrag(
                                        isHorizontal = isHorizontal,
                                        totalX = totalX,
                                        totalY = totalY,
                                        canMinimize = currentActions.onMinimize != null,
                                        horizontalThresholdPx = 70.dp.toPx(),
                                        expandThresholdPx = 60.dp.toPx(),
                                        minimizeThresholdPx = 48.dp.toPx(),
                                        dismissWithMinimizeThresholdPx = 135.dp.toPx(),
                                        dismissWithoutMinimizeThresholdPx = 80.dp.toPx()
                                    )
                                    when (outcome) {
                                        MiniPlayerDragOutcome.NEXT -> {
                                            settleDrag()
                                            triggerHaptic()
                                            currentActions.onNext()
                                        }
                                        MiniPlayerDragOutcome.PREVIOUS -> {
                                            settleDrag()
                                            triggerHaptic()
                                            currentActions.onPrevious()
                                        }
                                        MiniPlayerDragOutcome.EXPAND -> {
                                            settleDrag()
                                            triggerHaptic()
                                            currentActions.onExpand()
                                        }
                                        MiniPlayerDragOutcome.MINIMIZE -> {
                                            triggerHaptic()
                                            artworkCoords[0]?.takeIf { it.isAttached }?.let {
                                                latestOnArtworkReleased(it.unclippedBoundsInRoot())
                                            }
                                            currentActions.onMinimize?.invoke()
                                        }
                                        MiniPlayerDragOutcome.DISMISS -> {
                                            triggerHaptic()
                                            currentActions.onDismiss()
                                        }
                                        MiniPlayerDragOutcome.NONE -> settleDrag()
                                    }
                                    latestOnDragProgress(0f)
                                    totalX = 0f
                                    totalY = 0f
                                    isHorizontal = null
                                },
                                onDragCancel = {
                                    settleDrag()
                                    latestOnDragProgress(0f)
                                    totalX = 0f
                                    totalY = 0f
                                    isHorizontal = null
                                },
                                onDrag = { change, dragAmount ->
                                    totalX += dragAmount.x
                                    totalY += dragAmount.y
                                    if (isHorizontal == null) {
                                        val absX = abs(totalX)
                                        val absY = abs(totalY)
                                        if (absX > 16f || absY > 16f) {
                                            isHorizontal = absX > absY
                                        }
                                    }
                                    change.consume()
                                    if (isHorizontal == true) {
                                        rawOffsetX = totalX * 0.55f
                                        rawOffsetY = 0f
                                        rawAlpha = (1f - (abs(totalX) / 400.dp.toPx()).coerceIn(0f, 0.7f))
                                    } else if (isHorizontal == false) {
                                        rawOffsetX = 0f
                                        rawOffsetY = if (totalY < 0f) totalY * 0.4f else totalY
                                        rawAlpha = (1f - (totalY / 320.dp.toPx()).coerceIn(0f, 0.85f))
                                        latestOnDragProgress(minimizeProgress(rawOffsetY))
                                    }
                                }
                            )
                        }
                ) {
                    val trackBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                if (isCompactDock) {
                                    val barH = 2.5.dp.toPx()
                                    val y = size.height - barH
                                    drawRect(
                                        color = trackBg,
                                        topLeft = Offset(0f, y),
                                        size = Size(size.width, barH)
                                    )
                                    val frac = progressProvider().coerceIn(0f, 1f)
                                    drawRect(
                                        color = animatedAccent,
                                        topLeft = Offset(0f, y),
                                        size = Size(size.width * frac, barH)
                                    )
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = if (isCompactDock) 10.dp else 7.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isCompactDock) {
                                MiniPlayerArtwork(
                                    artworkUrl = track.artworkUrl,
                                    enabled = state.artworkTransitionEnabled,
                                    silkArtworkState = silkArtworkState,
                                    modifier = artworkDock
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    cornerDp = 12f
                                )
                            } else {
                                Box(
                                    modifier = Modifier.size(54.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    WavyCircularProgressIndicator(
                                        progressProvider = progressProvider,
                                        isPlaying = state.isPlaying,
                                        activeColor = animatedAccent,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    MiniPlayerArtwork(
                                        artworkUrl = track.artworkUrl,
                                        enabled = state.artworkTransitionEnabled,
                                        silkArtworkState = silkArtworkState,
                                        modifier = artworkDock
                                            .size(42.dp)
                                            .clip(CircleShape),
                                        cornerDp = MiniPlayerArtworkCornerDp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(
                                modifier = Modifier.weight(1f).then(contentFade),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    maxLines = 1,
                                    color = titleColor,
                                    modifier = Modifier
                                        .fadingEnd()
                                        .basicMarquee(iterations = 3)
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = supportColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            AnimatedVisibility(
                                visible = state.showVideoToggle && (state.isVideoMode || track.isVideoItem == true),
                                enter = expandHorizontally(animationSpec = M3MotionTokens.spatialDefault()) + fadeIn(),
                                exit = shrinkHorizontally(animationSpec = M3MotionTokens.spatialDefault()) + fadeOut()
                            ) {
                                IconButton(
                                    onClick = actions.onVideoToggle,
                                    modifier = contentFade.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Movie,
                                        contentDescription = stringResource(R.string.player_switch_video),
                                        modifier = Modifier.size(22.dp),
                                        tint = supportColor
                                    )
                                }
                            }

                            if (isCompactDock) {
                                IconButton(
                                    onClick = actions.onPrevious,
                                    modifier = contentFade.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipPrevious,
                                        contentDescription = stringResource(R.string.player_previous),
                                        modifier = Modifier.size(22.dp),
                                        tint = titleColor
                                    )
                                }
                            }

                            val playCorner by animateDpAsState(
                                targetValue = if (state.isPlaying) 15.dp else 23.dp,
                                animationSpec = M3MotionTokens.spatialDefault(),
                                label = "miniPlayCorner"
                            )

                            val playContainer = if (state.style == MiniPlayerStyle.ARTWORK_TINT) {
                                animatedAccent
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                            val playContent = if (state.style == MiniPlayerStyle.ARTWORK_TINT) {
                                ensureContrastAgainst(
                                    foreground = MaterialTheme.colorScheme.surface,
                                    background = targetAccent,
                                    minRatio = 4.5f,
                                    saturationFloor = 0f
                                )
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }

                            FilledIconButton(
                                onClick = actions.onPlayPause,
                                shape = RoundedCornerShape(playCorner),
                                modifier = contentFade.size(46.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = playContainer,
                                    contentColor = playContent
                                )
                            ) {
                                val playSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
                                val playEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                                AnimatedContent(
                                    targetState = state.isBuffering to state.isPlaying,
                                    transitionSpec = {
                                        (scaleIn(playSpatial, initialScale = 0.65f) + fadeIn(playEffects))
                                            .togetherWith(scaleOut(playSpatial, targetScale = 0.65f) + fadeOut(playEffects))
                                    },
                                    contentKey = { (buffering, playing) -> if (buffering) null else playing },
                                    label = "MiniPlayPauseAnim"
                                ) { (buffering, playing) ->
                                    if (buffering) {
                                        LoadingIndicator(
                                            modifier = Modifier.size(24.dp),
                                            color = playContent
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (playing) stringResource(R.string.player_pause) else stringResource(R.string.common_play),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = actions.onNext,
                                modifier = contentFade.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.common_next),
                                    modifier = Modifier.size(24.dp),
                                    tint = titleColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.fadingEnd(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val brush = Brush.horizontalGradient(
            colors = listOf(Color.Black, Color.Transparent),
            startX = size.width - 16.dp.toPx(),
            endX = size.width
        )
        onDrawWithContent {
            drawContent()
            drawRect(brush = brush, blendMode = BlendMode.DstIn)
        }
    }

@Composable
private fun MiniPlayerArtwork(
    artworkUrl: String?,
    enabled: Boolean,
    silkArtworkState: SilkArtworkState,
    cornerDp: Float,
    modifier: Modifier = Modifier
) {
    val handoff = LocalPlayerArtworkHandoff.current
    Box(
        modifier = Modifier
            .graphicsLayer { alpha = if (handoff?.isOverlayActive == true) 0f else 1f }
            .then(modifier)
            .onGloballyPositioned { coords -> handoff?.publishBounds(coords, cornerDp) },
        contentAlignment = Alignment.Center
    ) {
        SilkArtworkTransition(
            artworkUrl = artworkUrl,
            enabled = enabled,
            compact = true,
            state = silkArtworkState,
            onSuccess = { resultState ->
                val img = resultState.result.image
                val bmp = when (img) {
                    is BitmapImage -> img.bitmap.asImageBitmap()
                    is DrawableImage -> (img.drawable as? BitmapDrawable)?.bitmap?.asImageBitmap()
                    else -> null
                }
                if (bmp != null) {
                    handoff?.publish(artworkUrl, bmp)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun WavyCircularProgressIndicator(
    progressProvider: () -> Float,
    isPlaying: Boolean,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val staticPhase = remember { mutableFloatStateOf(0f) }
    val reducedMotion = rememberReducedMotion()
    val phaseState: State<Float> = if (isPlaying && !reducedMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "MiniWavePhase")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "MiniWaveAngle"
        )
    } else {
        staticPhase
    }

    val amplitudeState = animateFloatAsState(
        targetValue = if (isPlaying) with(density) { 2.dp.toPx() } else with(density) { 0.7.dp.toPx() },
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 300f),
        label = "MiniWaveAmplitude"
    )

    val wavePath = remember { Path() }
    val strokeWidthPx = remember(density) { with(density) { 2.8.dp.toPx() } }
    val trackStroke = remember(strokeWidthPx) {
        Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
    }
    val waveStroke = remember(strokeWidthPx) {
        Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }

    Canvas(modifier = modifier) {
        val effectiveProgress = progressProvider().coerceIn(0f, 1f)
        val phase = phaseState.value
        val amplitude = amplitudeState.value
        val ringRadius = (size.minDimension - strokeWidthPx) / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        val startAngle = -PI.toFloat() / 2f
        val sweep = effectiveProgress * 2f * PI.toFloat()
        val waveCount = 22f

        drawCircle(
            color = activeColor.copy(alpha = 0.22f),
            radius = ringRadius,
            center = center,
            style = trackStroke
        )

        if (sweep > 0.05f) {
            wavePath.reset()
            val steps = 72
            var i = 0
            while (i <= steps) {
                val t = i.toFloat() / steps
                val angle = startAngle + sweep * t
                val offset = amplitude * sin(waveCount * (angle - startAngle) - phase)
                val r = ringRadius + offset
                val x = center.x + r * cos(angle)
                val y = center.y + r * sin(angle)
                if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                i++
            }
            drawPath(
                path = wavePath,
                color = activeColor,
                style = waveStroke
            )
        }
    }
}
