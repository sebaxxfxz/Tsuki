@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.tsuki.ui.screens.recognition

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.example.tsuki.R
import com.example.tsuki.ui.components.M3MotionTokens
import com.example.tsuki.ui.components.RecognizeMusicIcon
import com.example.tsuki.ui.player.rememberReducedMotion
import kotlinx.coroutines.flow.collectLatest

private val OrbSize = 168.dp

@Composable
internal fun RecognitionHero(
    phase: RecognitionPhase,
    levelState: State<Float>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val scheme = MaterialTheme.colorScheme
    val listening = phase == RecognitionPhase.LISTENING
    val processing = phase == RecognitionPhase.PROCESSING

    val orbColor by animateColorAsState(
        targetValue = when (phase) {
            RecognitionPhase.PROCESSING -> scheme.tertiaryContainer
            RecognitionPhase.NOMATCH -> scheme.secondaryContainer
            RecognitionPhase.ERROR -> scheme.errorContainer
            else -> scheme.primary
        },
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "orbColor"
    )
    val orbContentColor by animateColorAsState(
        targetValue = when (phase) {
            RecognitionPhase.PROCESSING -> scheme.onTertiaryContainer
            RecognitionPhase.NOMATCH -> scheme.onSecondaryContainer
            RecognitionPhase.ERROR -> scheme.onErrorContainer
            else -> scheme.onPrimary
        },
        animationSpec = M3MotionTokens.effectsDefault(),
        label = "orbContentColor"
    )
    val innerHalo = scheme.primaryContainer
    val outerHalo = scheme.surfaceContainerHigh

    val targetShape = when (phase) {
        RecognitionPhase.LISTENING -> MaterialShapes.Cookie12Sided
        RecognitionPhase.PROCESSING -> MaterialShapes.Circle
        RecognitionPhase.NOMATCH, RecognitionPhase.ERROR -> MaterialShapes.Cookie4Sided
        else -> MaterialShapes.Cookie9Sided
    }
    val lastShape = remember { arrayOf(targetShape) }
    val morph = remember(targetShape) {
        Morph(lastShape[0], targetShape).also { lastShape[0] = targetShape }
    }
    val morphProgress = remember(targetShape) { Animatable(0f) }
    LaunchedEffect(morphProgress) {
        morphProgress.animateTo(1f, M3MotionTokens.expressiveDefault())
    }

    val spin = remember { Animatable(0f) }
    LaunchedEffect(phase, reducedMotion) {
        if ((listening || processing) && !reducedMotion) {
            spin.snapTo(spin.value % 360f)
            spin.animateTo(
                targetValue = spin.value + 360f,
                animationSpec = infiniteRepeatable(
                    tween(if (processing) 6000 else 14000, easing = LinearEasing)
                )
            )
        }
    }

    val level = remember { Animatable(0f) }
    LaunchedEffect(listening, reducedMotion) {
        if (listening && !reducedMotion) {
            snapshotFlow { levelState.value.coerceIn(0f, 1f) }.collectLatest {
                level.animateTo(it, M3MotionTokens.spatialDefault())
            }
        } else {
            level.animateTo(0f, M3MotionTokens.spatialDefault())
        }
    }

    val haloState = animateFloatAsState(
        targetValue = when (phase) {
            RecognitionPhase.LISTENING -> 1f
            RecognitionPhase.IDLE -> 0.7f
            RecognitionPhase.PROCESSING -> 0.5f
            else -> 0f
        },
        animationSpec = M3MotionTokens.expressiveSlow(),
        label = "orbHalo"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = M3MotionTokens.expressiveFast(),
        label = "orbPress"
    )
    val actionDescription = stringResource(
        when (phase) {
            RecognitionPhase.IDLE -> R.string.rec_tap_listen
            RecognitionPhase.LISTENING -> R.string.rec_tap_stop
            RecognitionPhase.PROCESSING -> R.string.rec_identifying
            else -> R.string.common_retry
        }
    )
    val path = remember { Path() }

    Box(contentAlignment = Alignment.Center, modifier = modifier.size(296.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            path.rewind()
            morph.toPath(progress = morphProgress.value, path = path)
            val orb = OrbSize.toPx()
            val halo = haloState.value
            val live = level.value
            drawPolygon(path, orb * (1f + 0.44f * halo + 0.26f * live), spin.value, outerHalo)
            drawPolygon(path, orb * (1f + 0.22f * halo + 0.16f * live), -spin.value, innerHalo)
            drawPolygon(path, orb * pressScaleState.value * (1f + 0.05f * live), spin.value, orbColor)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(OrbSize)
                .graphicsLayer {
                    scaleX = pressScaleState.value
                    scaleY = pressScaleState.value
                }
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = orbContentColor),
                    enabled = !processing,
                    role = Role.Button,
                    onClick = onClick
                )
                .semantics { contentDescription = actionDescription }
        ) {
            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    (fadeIn(M3MotionTokens.effectsDefault()) + scaleIn(M3MotionTokens.expressiveBouncy(), initialScale = 0.6f))
                        .togetherWith(fadeOut(M3MotionTokens.effectsFast()) + scaleOut(M3MotionTokens.effectsFast(), targetScale = 0.6f))
                },
                label = "orbIcon"
            ) { current ->
                if (current == RecognitionPhase.PROCESSING && !reducedMotion) {
                    LoadingIndicator(color = orbContentColor, modifier = Modifier.size(96.dp))
                } else {
                    Icon(
                        imageVector = when (current) {
                            RecognitionPhase.LISTENING -> Icons.Rounded.Stop
                            RecognitionPhase.PROCESSING -> Icons.Rounded.GraphicEq
                            RecognitionPhase.NOMATCH, RecognitionPhase.ERROR -> Icons.Rounded.Refresh
                            else -> RecognizeMusicIcon
                        },
                        contentDescription = null,
                        tint = orbContentColor,
                        modifier = Modifier.size(64.dp)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawPolygon(path: Path, diameter: Float, degrees: Float, color: Color) {
    withTransform({
        rotate(degrees, center)
        translate(center.x - diameter / 2f, center.y - diameter / 2f)
        scale(diameter, diameter, Offset.Zero)
    }) {
        drawPath(path, color)
    }
}
