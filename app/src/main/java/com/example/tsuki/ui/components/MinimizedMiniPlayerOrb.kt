package com.example.tsuki.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.ui.theme.PlayerColors
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MinimizedMiniPlayerOrb(
    track: MediaTrack?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    progressProvider: () -> Float,
    liveColors: PlayerColors,
    onRestore: () -> Unit,
    onPlayPause: () -> Unit,
    size: Dp = 44.dp,
    elevated: Boolean = false,
    modifier: Modifier = Modifier,
    hideForDockFlight: Boolean = false,
    onBoundsChanged: (Rect) -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val latestOnRestore by rememberUpdatedState(onRestore)
    val latestOnPlayPause by rememberUpdatedState(onPlayPause)
    val latestOnBoundsChanged by rememberUpdatedState(onBoundsChanged)
    val coordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val dragOffsetY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val dockModifier = modifier
        .graphicsLayer {
            translationY = dragOffsetY.value
            alpha = if (hideForDockFlight) 0f else 1f
        }
        .onGloballyPositioned { coords ->
            coordsHolder[0] = coords
            latestOnBoundsChanged(coords.unclippedBoundsInRoot())
        }
    val restoreDesc = stringResource(R.string.mini_player_restore)

    val rawAccent = liveColors.accent
    val accentTarget = if (rawAccent == Color.Unspecified || rawAccent.alpha < 0.1f) {
        MaterialTheme.colorScheme.primary
    } else {
        rawAccent
    }
    val accent by animateColorAsState(
        targetValue = accentTarget,
        animationSpec = M3MotionTokens.effectsSlow(),
        label = "orbAccent"
    )
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val glowBrush = remember(accent) {
        Brush.radialGradient(colors = listOf(accent, Color.Transparent))
    }
    val trackStroke = remember(density) {
        Stroke(width = with(density) { 2.2.dp.toPx() })
    }
    val progressStroke = remember(density) {
        Stroke(width = with(density) { 2.8.dp.toPx() }, cap = StrokeCap.Round)
    }

    val staticZero = remember { mutableFloatStateOf(0f) }
    val wavePhaseState: State<Float>
    val pulseState: State<Float>
    if (isPlaying) {
        val infiniteTransition = rememberInfiniteTransition(label = "orbWave")
        wavePhaseState = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing)),
            label = "orbWavePhase"
        )
        pulseState = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
            label = "orbPulse"
        )
    } else {
        wavePhaseState = staticZero
        pulseState = staticZero
    }
    val baseAmpState = animateFloatAsState(
        targetValue = if (isPlaying) 1.6f else 0.45f,
        animationSpec = M3MotionTokens.expressiveDefault(),
        label = "orbWaveAmp"
    )

    val trackPath = remember { Path() }
    val progressPath = remember { Path() }

    val coreContent: @Composable () -> Unit = {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    role = Role.Button
                    contentDescription = restoreDesc
                    onClick(label = restoreDesc) {
                        latestOnRestore()
                        true
                    }
                }
                .pointerInput(Unit) {
                    var totalDragY = 0f
                    var restored = false
                    val release = {
                        scope.launch { dragOffsetY.animateTo(0f, M3MotionTokens.MiniPlayerSwipeSpring) }
                        Unit
                    }
                    detectVerticalDragGestures(
                        onDragStart = {
                            totalDragY = 0f
                            restored = false
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            totalDragY += dragAmount
                            if (!restored) {
                                val offset = totalDragY.coerceIn(-42.dp.toPx(), 0f)
                                scope.launch { dragOffsetY.snapTo(offset) }
                                if (totalDragY < -24.dp.toPx()) {
                                    restored = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    coordsHolder[0]?.takeIf { it.isAttached }?.let {
                                        latestOnBoundsChanged(it.unclippedBoundsInRoot())
                                    }
                                    latestOnRestore()
                                    release()
                                }
                            }
                        },
                        onDragEnd = { release() },
                        onDragCancel = { release() }
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnRestore()
                        },
                        onLongPress = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestOnPlayPause()
                        }
                    )
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val baseRadius = this.size.minDimension / 2f - 2.6.dp.toPx()
                val wavePhase = wavePhaseState.value
                val pulse = pulseState.value
                val ampPx = (baseAmpState.value + if (isPlaying) pulse * 0.7f else 0f).dp.toPx()

                if (isPlaying) {
                    drawCircle(
                        brush = glowBrush,
                        alpha = 0.16f + pulse * 0.12f,
                        radius = this.size.minDimension / 2f,
                        center = center
                    )
                }

                trackPath.reset()
                val steps = 96
                val twoPi = (2.0 * PI).toFloat()
                for (i in 0..steps) {
                    val angle = -PI.toFloat() / 2f + (i.toFloat() / steps) * twoPi
                    val r = baseRadius + ampPx * sin(10f * angle + wavePhase) * 0.35f
                    val x = center.x + r * cos(angle)
                    val y = center.y + r * sin(angle)
                    if (i == 0) trackPath.moveTo(x, y) else trackPath.lineTo(x, y)
                }
                trackPath.close()
                drawPath(trackPath, color = trackColor, style = trackStroke)

                val progress = progressProvider().coerceIn(0f, 1f)
                if (progress > 0.005f) {
                    progressPath.reset()
                    val sweepRad = twoPi * progress
                    val progSteps = (progress * 110f).toInt().coerceAtLeast(8)
                    for (i in 0..progSteps) {
                        val angle = -PI.toFloat() / 2f + (i.toFloat() / progSteps) * sweepRad
                        val r = baseRadius + ampPx * sin(10f * angle + wavePhase)
                        val x = center.x + r * cos(angle)
                        val y = center.y + r * sin(angle)
                        if (i == 0) progressPath.moveTo(x, y) else progressPath.lineTo(x, y)
                    }
                    drawPath(
                        progressPath,
                        color = accent,
                        style = progressStroke
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size((size - 10.dp).coerceAtLeast(24.dp))
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                AsyncImage(
                    model = rememberListImageModel(track?.artworkUrl),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (isBuffering) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = accent,
                            modifier = Modifier.size((size - 18.dp).coerceAtLeast(16.dp))
                        )
                    }
                } else if (!isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(size * 0.40f)
                        )
                    }
                }
            }
        }
    }

    if (elevated) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 4.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            modifier = dockModifier.size(size)
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                coreContent()
            }
        }
    } else {
        Box(modifier = dockModifier.size(size)) {
            coreContent()
        }
    }
}
